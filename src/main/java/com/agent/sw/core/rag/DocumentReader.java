package com.agent.sw.core.rag;

import lombok.extern.slf4j.Slf4j;

import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class DocumentReader {

    /**
     * 读文件 → 合并多页 → 组装成 1 个 Document
     * 支持 pdf / docx / txt / md 等
     */
    public Document read(Resource resource, String sourceName) {

        List<Document> docs = new TikaDocumentReader(resource).get();

        // 合并多页,用 \n\n 连接
        StringBuilder sb = new StringBuilder();
        for (Document d : docs) {
            String t = d.getText();
            if (t == null || t.isBlank()) continue;
            sb.append(t).append("\n\n");
        }
        // 继承第一页的元数据
        Map<String, Object> meta = new HashMap<>();
        if (!docs.isEmpty()) {
            meta.putAll(docs.get(0).getMetadata());
        }
        meta.put("source", sourceName);
        // 提取好整个文件的文本
        String fullText = sb.toString();
        log.info("[RAG-解析] source={} 页数={} 合并后字符数={}", sourceName, docs.size(), fullText.length());
        if (fullText.length() < 50) {
            log.warn("[RAG-解析] 文本量过少（{} 字符），请检查文件内容", fullText.length());
        }

        return new Document(fullText, meta);
    }
}
