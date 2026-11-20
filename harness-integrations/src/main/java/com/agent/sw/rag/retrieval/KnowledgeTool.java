package com.agent.sw.rag.retrieval;

import com.agent.sw.core.annotation.ExecutionMode;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ToolParam;
import com.agent.sw.rag.keyword.LuceneKeywordIndex;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.util.*;


@Component
@Slf4j
public class KnowledgeTool {

    /**
     * 一块内容的去重标识。
     * source 和 chunkIndex 都相同，才认为是同一块。
     */
    private record ChunkKey(String source, int chunkIndex) {
    }

    @Autowired
    private LuceneKeywordIndex luceneKeywordIndex;

           private final VectorStore vectorStore;

           @Value("${rag.retrieval.top-k:10}")
           private int topK;
           @Value("${rag.retrieval.similarity-threshold:0.0}")
           private double similarityThreshold;
           @Value("${agent.models.rerank.base-url}")
           String rerankUrl;
           @Value("${agent.models.rerank.api-key}")
           String rerankApiKey;
           @Value("${agent.models.rerank.model}")
           String rerankModel;

           public KnowledgeTool(VectorStore vectorStore) {
            this.vectorStore = vectorStore;
           }

           @AgentTool(
                   toolName = "searchKnowledge",
                  description = """
                  检索当前智能体已接入的知识库，返回与 query 相关的资料片段。
                  用户询问文件、文档、知识库中的事实或数据，或要求总结、比较、查找资料时调用。
                  不确定某份资料是否存在时，也先检索，不要根据知识库用途猜测。
                  query 应写成完整的问题，并包含重要实体、文件名和要查找的信息。
                  普通闲聊或不依赖接入资料的问题无需调用。
                  """,
                   model = ExecutionMode.PARALLEL
           )
           public String searchKnowledge(
                   @ToolParam(name = "query", value = "用户提出的完整问题", required = true) String query,
                   @ToolParam(name = "keywords", value = "从用户问题中提取的关键词", required = true) String keywords)
           {

               //用于放置所有的documents
               List<Document>sumDocuments=new ArrayList<>();

               // 保存已经加入 sumDocuments 的 chunk 标识
               Set<ChunkKey> existingKeys = new HashSet<>();

           //----------------------------关键词索引匹配的相关chunk----------------------------------

               List<Document> keywordIndexDocuments = luceneKeywordIndex.searchChunk(query, 15);

               if (keywordIndexDocuments == null || keywordIndexDocuments.isEmpty()) {
                   log.info("[关键词-检索] query={} 无命中", query);
               }else {
                   log.info("[关键词-检索] query={} 命中 {} 条",
                           query, keywordIndexDocuments.size());

                   for (Document document : keywordIndexDocuments) {

                       Object sourceValue = document.getMetadata().get("source");
                       Object indexValue = document.getMetadata().get("chunkIndex");

                       if (!(sourceValue instanceof String sourceName)
                               || !(indexValue instanceof Number number)) {
                           throw new IllegalStateException(
                                   "关键词结果缺少 source 或 chunkIndex"
                           );
                       }

                       // 文件来源 + 当前文件中的块序号
                       ChunkKey key = new ChunkKey(sourceName, number.intValue());

                       // 之前没有加入过，才加入
                       if (!existingKeys.contains(key)) {
                           existingKeys.add(key);
                           sumDocuments.add(document);
                       }
                   }
               }

           //----------------------------向量索引匹配的相关chunk----------------------------------
            List<Document> vectorDocuments = vectorStore.similaritySearch(
                    SearchRequest.builder()
                            .query(keywords)
                           .topK(topK)
                            .similarityThreshold(similarityThreshold)
                            .build()
            );

               if (vectorDocuments == null || vectorDocuments.isEmpty()) {
                   log.info("[向量-检索] query={} 无命中", keywords);

                   // 统一为空列表，后面的 for 循环可以正常执行
                   vectorDocuments = List.of();
               } else {
                   log.info("[向量-检索] query={} 命中 {} 条",
                           keywords, vectorDocuments.size());
               }

            log.info("[向量-检索] query={} 命中 {} 条", keywords, vectorDocuments.size());

            for (Document document : vectorDocuments) {

                Object source = document.getMetadata().get("source");
                Object index = document.getMetadata().get("chunkIndex");

                if (!(source instanceof String sourceName)
                        || !(index instanceof Number number)) {
                    throw new IllegalStateException("chunk 缺少 source 或 chunkIndex");
                }
                ChunkKey key = new ChunkKey(sourceName, number.intValue());

                // 已经被关键词检索或前面的向量结果加入过，就跳过
                if (existingKeys.contains(key)) {
                    continue;
                }

                existingKeys.add(key);
                sumDocuments.add(document);
            }

               // 在这里判断两路合并后是否为空
               if (sumDocuments.isEmpty()) {
                   log.info("[混合检索] 两路均未命中，query={}", query);
                   return "知识库中未找到与「" + query + "」相关的内容";
               }


           //----------------------------将总的documents来进行重排模型的排序----------------------------------

           //1. 从每个 Document 中取出 chunk 的文本
               List<String> texts = sumDocuments.stream()
                       .map(document -> document.getText())
                       .toList();

               // input：用户问题和候选文本
               Map<String, Object> input = new LinkedHashMap<>();
               input.put("query", query);
               input.put("documents", texts);

                // parameters：控制返回结果
               Map<String, Object> parameters = new LinkedHashMap<>();
               parameters.put("top_n",10);
               parameters.put("return_documents", true);

                // 整个请求体
               Map<String, Object> requestBody = new LinkedHashMap<>();
               requestBody.put("model", rerankModel);
               requestBody.put("input", input);
               requestBody.put("parameters", parameters);

               // 3. 将 Map 转成 JSON 字符串
               String requestJson = JSONUtil.toJsonStr(requestBody);
               // 4. 发送给重排服务
               try (HttpResponse response = HttpRequest.post(rerankUrl)
                       .header("Content-Type", "application/json")
                       .header("Authorization", "Bearer " + rerankApiKey)
                       .charset(StandardCharsets.UTF_8)
                       .body(requestJson)
                       .timeout(120_000)
                       .execute()) {

                   if (!response.isOk()) {
                       throw new IllegalStateException(
                               "重排服务请求失败，HTTP 状态码：" + response.getStatus()
                       );
                   }

                   // 5. 获取服务返回的 JSON 字符串
                   String responseJson = response.body();

                   //解析返回的数据，然后拼接返回给模型
                   JSONObject responseObject = JSONUtil.parseObj(responseJson);

                   JSONObject output = responseObject.getJSONObject("output");

                   if (output == null) {
                       throw new IllegalStateException("重排响应缺少 output");
                   }

                   JSONArray results = output.getJSONArray("results");

                   if (results == null) {
                       throw new IllegalStateException("重排响应缺少 results");
                   }

                   StringBuilder sb = new StringBuilder();

                   for (int i = 0; i < results.size(); i++) {

                       JSONObject item = results.getJSONObject(i);

                       if (item == null) {
                           throw new IllegalStateException("重排结果第 " + i + " 条为空");
                       }

                       // 重排接口返回的是原始候选列表中的位置
                       Integer index = item.getInt("index");

                       if (index == null || index < 0 || index >= sumDocuments.size()) {
                           throw new IllegalStateException("重排结果 index 无效：" + index);
                       }

                       // 用位置取回原始 chunk
                       Document doc = sumDocuments.get(index);

                       String source = String.valueOf(
                               doc.getMetadata().getOrDefault("source", "未知来源")
                       );

                       // 按重排接口返回的顺序拼接
                       sb.append("【资料")
                               .append(i + 1)
                               .append("】来源：")
                               .append(source)
                               .append("\n")
                               .append(doc.getText())
                               .append("\n\n");
                   }
                   return sb.toString();
               }
           }
}