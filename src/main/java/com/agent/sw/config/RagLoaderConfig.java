package com.agent.sw.config;

import com.agent.sw.service.RagKnowledgeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Path;
import java.util.List;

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
            // ★ 要灌的文件列表（两个文档测试）
            List<String> files = List.of(
                    "D:/desktop/实践报告_洛阳抗战遗址保护与红色文化传承调研.docx",
                    "D:/desktop/市场分析(1)(2).docx"        // ← 换成你的第二个文件
            );

            for (String f : files) {
                try {
                    Path path = Path.of(f);
                    int n = ragService.ingest("对话助手",
                            new FileSystemResource(path),
                            path.getFileName().toString());
                    log.info("[RAG] {} 加载完成，共 {} 块", path.getFileName(), n);
                } catch (Exception e) {
                    log.error("[RAG] {} 加载失败，不影响启动", f, e);
                }
            }
        };
    }

}
