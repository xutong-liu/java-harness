package com.agent.sw.config;

import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
import java.nio.file.Path;

@Configuration
@Slf4j
@ConditionalOnProperty(name = "agent.vector-store.type", havingValue = "simple", matchIfMissing = true)
public class SimpleVectorStoreConfig {
    @Value("${agent.vector-store.path:${user.home}/.java-harness/data/vector.json}")
    private String vectorStorePath;

    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel) {
        SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
        File file = Path.of(vectorStorePath).toFile();
        if (file.exists() && file.length() > 0) {
            store.load(file);
            log.info("[向量库] 已加载本地向量文件: {}", vectorStorePath);
        } else {
            log.info("[向量库] 无本地向量文件，使用空向量库: {}", vectorStorePath);
        }
        return store;
    }
}
