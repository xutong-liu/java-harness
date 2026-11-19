package com.agent.sw.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "rag")
public record RagImportProperties(boolean load, List<String> sourceFiles) {
    public RagImportProperties {
        sourceFiles = sourceFiles == null ? List.of() : List.copyOf(sourceFiles);
    }
}
