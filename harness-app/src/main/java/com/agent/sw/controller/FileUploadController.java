package com.agent.sw.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@RestController
@Slf4j
public class FileUploadController {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".txt", ".md", ".html", ".htm", ".csv", ".tsv", ".log",
            ".toml", ".ini", ".conf", ".py", ".js", ".ts", ".kt", ".sh",
            ".sql", ".java", ".xml", ".yml", ".yaml", ".json", ".properties",
            ".docx", ".pdf"
    );


    @Value("${agent.workspace:${user.dir}}")
    private String workspace;

    /**
     * Save the uploaded file under the configured workspace and return the
     * relative path for the agent's readFile tool. This endpoint does not
     * parse or add the file to the vector store.
     */
    @PostMapping(value = "/api/files/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> upload(
            @RequestParam("file") MultipartFile file) {

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "请选择一个非空文件"));
        }

        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "文件名不能为空"));
        }

        String safeOriginalName = StringUtils.cleanPath(originalName)
                .replace('\\', '/');
        safeOriginalName = safeOriginalName.substring(
                safeOriginalName.lastIndexOf('/') + 1);
        String lowerName = safeOriginalName.toLowerCase(Locale.ROOT);
        String extension = ALLOWED_EXTENSIONS.stream()
                .filter(lowerName::endsWith)
                .findFirst()
                .orElse(null);

        if (extension == null) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "不支持此文件类型"
            ));
        }

        String storedName = UUID.randomUUID() + extension;
        try {
            Path configuredWorkspace = Path.of(workspace).toAbsolutePath().normalize();
            Files.createDirectories(configuredWorkspace);
            Path workspacePath = configuredWorkspace.toRealPath();
            Path uploadDirectory = workspacePath.resolve("uploads");
            Files.createDirectories(uploadDirectory);
            Path realUploadDirectory = uploadDirectory.toRealPath();

            if (!realUploadDirectory.startsWith(workspacePath)) {
                return ResponseEntity.badRequest()
                        .body(Map.of("error", "上传目录不能位于工作区之外"));
            }

            Path destination = realUploadDirectory.resolve(storedName);
            try (InputStream input = file.getInputStream()) {
                Files.copy(input, destination);
            }

            String relativePath = "uploads/" + storedName;
            log.info("[文件上传] name={} path={} bytes={}",
                    safeOriginalName, relativePath, file.getSize());

            return ResponseEntity.ok(Map.of(
                    "fileName", safeOriginalName,
                    "path", relativePath,
                    "message", "文件上传完成；智能体可用 readFile 工具读取"
            ));
        } catch (IOException e) {
            log.error("[文件上传] 保存失败: {}", safeOriginalName, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "文件保存失败"));
        }
    }
}
