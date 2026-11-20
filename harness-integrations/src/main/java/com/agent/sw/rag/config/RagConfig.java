package com.agent.sw.rag.config;

import com.agent.sw.rag.ingest.ChunkComposer;
import com.agent.sw.rag.ingest.ParagraphSplitter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RagStorageProperties.class)
public class RagConfig {

    @Value("${rag.splitter.max-chunk-size:500}")
    private int maxChunkSize;
    @Value("${rag.splitter.overlap:50}")
    private int overlap;
    @Value("${rag.splitter.min-chunk-size:30}")
    private int minChunkSize;

    @Bean
    public ParagraphSplitter paragraphSplitter() {
        return new ParagraphSplitter(overlap,maxChunkSize);
    }

    @Bean
    public ChunkComposer chunkComposer() {
        return new ChunkComposer(maxChunkSize, overlap, minChunkSize);
    }
}
