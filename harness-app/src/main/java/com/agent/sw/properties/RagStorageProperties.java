package com.agent.sw.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

@ConfigurationProperties(prefix = "rag.storage")
public record RagStorageProperties(String vectorDir, String keywordIndexDir) {
    public RagStorageProperties {
        Assert.hasText(vectorDir, "rag.storage.vector-dir 必须配置");
        Assert.hasText(keywordIndexDir, "rag.storage.keyword-index-dir 必须配置");
    }
}
