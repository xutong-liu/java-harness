package com.agent.sw.tools.terminal;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Consumer;

@Component
public class PendingCommandRegistry {

    private static final class Pending {
        final String owner;
        final long expiresAt;
        final CompletableFuture<Boolean> decision = new CompletableFuture<>();

        Pending(String owner, long expiresAt) {
            this.owner = owner;
            this.expiresAt = expiresAt;
        }
    }


    @FunctionalInterface
    public interface Subscription extends AutoCloseable {
        @Override
        void close();
    }

    private final Map<String, Pending> pending = new ConcurrentHashMap<>();
    private final Map<String, CopyOnWriteArrayList<Consumer<ApprovalRequest>>> listeners =
            new ConcurrentHashMap<>();

    // Controller 建立 SSE 时登记；连接结束时注销。
    public Subscription subscribe(
            String owner,
            Consumer<ApprovalRequest> listener
    ) {
        var sessionListeners = listeners.computeIfAbsent(
                owner, ignored -> new CopyOnWriteArrayList<>()
        );
        sessionListeners.add(listener);

        return () -> {
            sessionListeners.remove(listener);
            if (sessionListeners.isEmpty()) {
                listeners.remove(owner, sessionListeners);
            }
        };
    }

    // TerminalTool 调用：登记命令并等待批准或拒绝。
    public boolean awaitApproval(
            String owner,
            String command,
            String directory,
            Duration timeout
    ) {
        ApprovalRequest request = new ApprovalRequest(UUID.randomUUID().toString(),
                "terminal", command, directory, "", false, "", 0,
                System.currentTimeMillis() + timeout.toMillis());
        return waitForDecision(owner, request, timeout);
    }

    /** 每次文件写入独立确认，正文仍由工具持有，前端只接收预览。 */
    public boolean awaitFileWriteApproval(String owner, String targetPath, boolean overwrite,
                                          String content, Duration timeout) {
        int length = content.codePointCount(0, content.length());
        String preview = content.substring(0, content.offsetByCodePoints(0, Math.min(2000, length)));
        ApprovalRequest request = new ApprovalRequest(UUID.randomUUID().toString(),
                "file_write", "", "", targetPath, overwrite, preview, length,
                System.currentTimeMillis() + timeout.toMillis());
        return waitForDecision(owner, request, timeout);
    }

    private boolean waitForDecision(String owner, ApprovalRequest request, Duration timeout) {
        String approvalId = request.approvalId();
        Pending item = new Pending(owner, request.expiresAt());
        pending.put(approvalId, item);

        var sessionListeners = listeners.get(owner);
        if (sessionListeners == null || sessionListeners.isEmpty()) {
            pending.remove(approvalId, item);
            return false; // 当前没有前端监听，按未批准处理
        }

        try {
            sessionListeners.forEach(listener -> listener.accept(request));
            return Boolean.TRUE.equals(
                    item.decision.get(timeout.toMillis(), TimeUnit.MILLISECONDS)
            );
        } catch (TimeoutException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (ExecutionException e) {
            return false;
        } catch (RuntimeException e) {
            return false;
        } finally {
            pending.remove(approvalId, item);
        }
    }

    // Controller 收到前端 POST 后调用。
    public boolean decide(String owner, String approvalId, boolean approved) {
        Pending item = pending.get(approvalId);

        if (item == null || !item.owner.equals(owner)) {
            return false;
        }
        if (item.expiresAt <= System.currentTimeMillis()) {
            item.decision.complete(false);
            return false;
        }

        return item.decision.complete(approved);
    }
}
