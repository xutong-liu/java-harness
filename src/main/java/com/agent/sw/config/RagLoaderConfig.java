package com.agent.sw.config;

import com.agent.sw.service.RagKnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Path;

@Configuration
@Slf4j
public class RagLoaderConfig {
    @Bean
    CommandLineRunner loadRag(RagKnowledgeService ragService,
                              @Value("${rag.load:false}") boolean load) {
        return args -> {
            if (!load) {
                log.info("[RAG] rag.load=false，跳过加载");
                return;
            }
            try {
                Path path = Path.of("D:/desktop/实践报告_洛阳抗战遗址保护与红色文化传承调研.docx");
                int n = ragService.ingest(new FileSystemResource(path), path.getFileName().toString());
                log.info("[RAG] 加载完成，共 {} 块", n);
            } catch (Exception e) {
                log.error("[RAG] 加载失败，不影响应用启动", e);
            }
        };
    }

}
