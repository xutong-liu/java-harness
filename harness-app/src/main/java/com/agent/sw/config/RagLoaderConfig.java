package com.agent.sw.config;

import com.agent.sw.properties.RagImportProperties;
import com.agent.sw.service.RagKnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import java.nio.file.Path;

@Configuration
@EnableConfigurationProperties(RagImportProperties.class)
@Slf4j
public class RagLoaderConfig {
    @Bean
    CommandLineRunner loadRag(RagKnowledgeService ragService, RagImportProperties properties) {
        return args -> {
            if (!properties.load()) {
                log.info("[RAG] rag.load=false，跳过加载");
                return;
            }
            if (properties.sourceFiles().isEmpty()) {
                log.warn("[RAG] rag.source-files 为空，跳过加载");
                return;
            }

            for (String sourceFile : properties.sourceFiles()) {
                try {
                    Path path = Path.of(sourceFile);
                    int n = ragService.ingest(
                            new FileSystemResource(path),
                            path.getFileName().toString()
                    );
                    log.info("[RAG] {} 加载完成，共 {} 块", path.getFileName(), n);
                } catch (Exception e) {
                    log.error("[RAG] {} 加载失败，不影响启动", sourceFile, e);
                }
            }
        };
    }

}
