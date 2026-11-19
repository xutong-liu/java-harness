package com.agent.sw.tools.terminal;
import java.util.Map;
/**
 *
 * 封装需要前端确认的终端命令或本机文件写入。
 * @author 刘旭彤
 * @since 2026-10-22
 */
public record ApprovalRequest(
        String approvalId,
        String kind,
        String command,
        String workingDirectory,
        String targetPath,
        boolean overwrite,
        String contentPreview,
        int contentLength,
        long expiresAt
) {
    public Map<String, Object> toPayload() {
        return Map.of("approvalId", approvalId, "kind", kind,
                "command", command, "workingDirectory", workingDirectory,
                "targetPath", targetPath, "overwrite", overwrite,
                "contentPreview", contentPreview, "contentLength", contentLength,
                "expiresAt", expiresAt);
    }
}
