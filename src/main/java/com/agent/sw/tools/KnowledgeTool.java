package com.agent.sw.tools;

import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.ToolParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.List;


@Component
@Slf4j
public class KnowledgeTool {
           private final VectorStore vectorStore;

           @Value("${rag.retrieval.top-k:10}")
           private int topK;
           @Value("${rag.retrieval.similarity-threshold:0.0}")
           private double similarityThreshold;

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
                   biz = "default",
                   model = ExecutionMode.PARALLEL
           )
           public String searchKnowledge(
                   @ToolParam(name = "query", value = "检索关键词或问题", required = true) String query)
           {
            List<Document> documents = vectorStore.similaritySearch(
                    SearchRequest.builder()
                            .query(query)
                           .topK(topK)
                            .similarityThreshold(similarityThreshold)
                            .build()
            );
            if (documents == null || documents.isEmpty()) {
             log.info("[RAG-检索] query={} 无命中", query);
             return "知识库中未找到与「" + query + "」相关的内容";
            }
               for (Document doc : documents) {
                   log.info("metadata={}", doc.getMetadata());
                   Object value = doc.getMetadata().get("similarity");
                   log.info("value={}", value);
               }
            log.info("[RAG-检索] query={} 命中 {} 条", query, documents.size());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < documents.size(); i++) {
             Document doc = documents.get(i);
             String source = String.valueOf(doc.getMetadata().getOrDefault("source", "未知来源"));
             sb.append("【资料").append(i + 1).append("】来源：").append(source).append("\n")
                     .append(doc.getText()).append("\n\n");
            }
            return sb.toString();
           }
}
