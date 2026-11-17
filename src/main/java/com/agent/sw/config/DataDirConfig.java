package com.agent.sw.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Configuration
@Slf4j
public class DataDirConfig {

    // 和 yaml 里的 datasource url 保持一致
    private static final Path DATA_DIR =
            Path.of(System.getProperty("user.home"), ".java-harness", "data");

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(DATA_DIR);
            log.info("[启动] 数据目录就绪: {}", DATA_DIR);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建数据目录: " + DATA_DIR, e);
        }
    }
}
