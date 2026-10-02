package com.agent.sw.tools;

import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.ToolParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Component;
import java.util.List;


@Component
@Slf4j
public class KnowledgeTool {
           private final VectorStore vectorStore;

           public KnowledgeTool(VectorStore vectorStore) {
            this.vectorStore = vectorStore;
           }

           @AgentTool(
                   toolName = "searchKnowledge",
                   description = "检索本地知识库，获取与用户问题相关的背景资料或事实信息。"
                           + "当用户询问需要具体资料支撑的问题时使用。"
                           + "不要用于天气查询、简单闲聊等不需要查资料的场景。",
                   biz = "default",
                   model = ExecutionMode.PARALLEL
           )
           public String searchKnowledge(
                   @ToolParam(name = "query", value = "检索关键词或问题", required = true) String query)
           {
            List<Document> documents = vectorStore.similaritySearch(
                    SearchRequest.builder()
                            .query(query)
                            .topK(3)
                            .similarityThreshold(0.0)
                            .build()
            );
            if (documents == null || documents.isEmpty()) {
             log.info("[RAG-检索] query={} 无命中", query);
             return "知识库中未找到与「" + query + "」相关的内容";
            }
               for (Document doc : documents) {
                   log.info("metadata={}", doc.getMetadata());
                   Object value = doc.getMetadata().get("similarity");   // ★ 数值在这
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
