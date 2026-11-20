package com.agent.sw.rag.retrieval;

import org.springframework.ai.document.Document;

import java.util.List;

public interface Reranker {
    List<Document> rerank(String query, List<Document> candidates, int topN);
}
