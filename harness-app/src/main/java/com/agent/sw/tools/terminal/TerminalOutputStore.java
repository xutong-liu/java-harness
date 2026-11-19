package com.agent.sw.tools.terminal;

import cn.hutool.json.JSONUtil;
import com.agent.sw.constant.GlobalConstant;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 暂存命令完成后的输出快照；不存数据库，应用重启后失效。
 * 所有缓存访问在同一监视器下执行，避免读取和清理互相竞争。
 */
@Component
public class TerminalOutputStore {
    @Value("${agent.terminal.page-chars:4000}")
    private int pageChars;

    @Value("${agent.terminal.output-ttl-seconds:600}")
    private int ttlSeconds;

    @Value("${agent.terminal.completed-retention-seconds:30}")
    private int completedRetentionSeconds;

    @Value("${agent.terminal.max-cached-runs:32}")
    private int maxCachedRuns;

    private final Map<String, CachedOutput> outputs = new HashMap<>();
    private ScheduledExecutorService cleaner;

    @PostConstruct
    public void initialize() {
        if (pageChars < 2 || ttlSeconds <= 0
                || completedRetentionSeconds < 0 || maxCachedRuns <= 0) {
            throw new IllegalStateException("终端分页配置无效");
        }

        cleaner = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform()
                        .daemon(true)
                        .name("terminal-output-cleaner")
                        .factory()
        );
        cleaner.scheduleWithFixedDelay(
                this::cleanupExpired, 30, 30, TimeUnit.SECONDS
        );
    }

    /** 短输出直接返回；只有存在下一页时才生成 runId 并暂存。 */
    public synchronized String firstPage(
            String owner,
            String text,
            Map<String, Object> metadata
    ) {
        cleanupExpired();
        Page page = slice(text, 0);
        String runId = null;

        if (page.hasMore()) {
            if (outputs.size() >= maxCachedRuns) {
                throw new IllegalStateException(
                        "命令已经执行，但输出缓存已满，未能保存分页结果；"
                                + "不要为了读取输出而重新执行命令"
                );
            }

            runId = UUID.randomUUID().toString();
            outputs.put(runId, new CachedOutput(
                    owner,
                    text,
                    new LinkedHashMap<>(metadata),
                    System.currentTimeMillis()
                            + TimeUnit.SECONDS.toMillis(ttlSeconds)
            ));
        }

        return encode(metadata, page, runId);
    }

    /** cursor 是字符位置，应原样使用上一页返回的 nextCursor。 */
    public synchronized String readPage(
            String owner,
            String runId,
            Integer cursor
    ) {
        cleanupExpired();

        if (runId == null || runId.isBlank() || cursor == null) {
            throw new IllegalArgumentException("runId 和 cursor 不能为空");
        }

        CachedOutput cached = outputs.get(runId);
        if (cached == null || !cached.owner.equals(owner)) {
            throw new IllegalArgumentException(
                    "输出不存在、已过期或不属于当前会话"
            );
        }

        Page page = slice(cached.text, cursor);
        String result = encode(cached.metadata, page, runId);

        if (!page.hasMore()) {
            // 重复读取最后一页不会不断延长保留时间。
            cached.expiresAt = Math.min(
                    cached.expiresAt,
                    System.currentTimeMillis()
                            + TimeUnit.SECONDS.toMillis(completedRetentionSeconds)
            );
            if (completedRetentionSeconds == 0) {
                outputs.remove(runId);
            }
        }

        return result;
    }

    private Page slice(String text, int cursor) {
        if (cursor < 0 || cursor > text.length()) {
            throw new IllegalArgumentException("cursor 超出输出范围");
        }
        if (cursor > 0 && cursor < text.length()
                && Character.isHighSurrogate(text.charAt(cursor - 1))
                && Character.isLowSurrogate(text.charAt(cursor))) {
            throw new IllegalArgumentException("请使用后端返回的 nextCursor");
        }

        int end = cursor + Math.min(pageChars, text.length() - cursor);
        // 避免将一个 emoji 等辅助字符的 UTF-16 代理对拆到两页。
        if (end > cursor && end < text.length()
                && Character.isHighSurrogate(text.charAt(end - 1))
                && Character.isLowSurrogate(text.charAt(end))) {
            end--;
        }

        return new Page(text.substring(cursor, end), end, end < text.length());
    }

    private String encode(
            Map<String, Object> metadata,
            Page page,
            String runId
    ) {
        Map<String, Object> result = new LinkedHashMap<>(metadata);
        result.put("output", page.output());
        result.put("nextCursor", page.nextCursor());
        result.put("hasMore", page.hasMore());
        if (page.hasMore()) {
            result.put("runId", runId);
        }

        String json = JSONUtil.toJsonStr(result);
        // 每页保留原命令的失败状态，避免后续读页掩盖命令失败。
        return Boolean.TRUE.equals(metadata.get("commandSucceeded"))
                ? json
                : GlobalConstant.TOOL_ERROR_PREFIX + json;
    }

    private synchronized void cleanupExpired() {
        long now = System.currentTimeMillis();
        outputs.values().removeIf(output -> now >= output.expiresAt);
    }

    @PreDestroy
    public synchronized void close() {
        if (cleaner != null) {
            cleaner.shutdownNow();
        }
        outputs.clear();
    }

    private record Page(String output, int nextCursor, boolean hasMore) {
    }

    private static final class CachedOutput {
        private final String owner;
        private final String text;
        private final Map<String, Object> metadata;
        private long expiresAt;

        private CachedOutput(
                String owner, String text,
                Map<String, Object> metadata, long expiresAt
        ) {
            this.owner = owner;
            this.text = text;
            this.metadata = metadata;
            this.expiresAt = expiresAt;
        }
    }
}
