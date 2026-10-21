package com.agent.sw.controller;

import com.agent.sw.core.agent.AgentRunContext;
import com.agent.sw.core.agent.AgentRunCoordinator;
import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
import com.agent.sw.service.ChatAssistantService;
import com.agent.sw.tools.TerminalSessionContext;
import com.agent.sw.util.BizContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 联调台接口：提交问题后直接调用业务 run，并在同一响应中推送事件。 */
@RestController
@Slf4j
public class ChatController {
    private final ChatAssistantService chatAssistantService;
    private final AgentRunCoordinator coordinator;
    private final Map<String, Object> running = new ConcurrentHashMap<>();

    public ChatController(ChatAssistantService chatAssistantService, AgentRunCoordinator coordinator) {
        this.chatAssistantService = chatAssistantService;
        this.coordinator = coordinator;
    }

    public record ChatRequest(String sessionId, String question, List<String> messages) { }
    public record InterjectRequest(String sessionId, List<String> messages) { }

    @PostMapping(value = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestBody ChatRequest request) throws IOException {
        if (request == null || blank(request.sessionId()) || blank(request.question())
                || (request.messages() != null && request.messages().stream().anyMatch(this::blank))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "sessionId 和 question 不能为空");
        }

        String sessionId = request.sessionId();
        Object lock = new Object();
        if (running.putIfAbsent(sessionId, lock) != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "此会话已有正在运行的请求");
        }

        SseEmitter emitter = new SseEmitter(0L);
        try {
            if (request.messages() != null) {
                for (String message : request.messages()) {
                    coordinator.enqueuePending(chatAssistantService, sessionId, message);
                }
            }
            // 立即确认 SSE 响应，前端随后可继续提交插话。
            emitter.send(SseEmitter.event().name("ready")
                    .data(AgentEvent.of("ready", Map.of()).withSessionId(sessionId)));
            Thread.startVirtualThread(() -> run(sessionId, request.question(), lock, emitter));
        } catch (IOException | RuntimeException e) {
            running.remove(sessionId, lock);
            throw e;
        }
        return emitter;
    }

    @PostMapping("/api/agent/interject")
    public ResponseEntity<Map<String, Object>> interject(@RequestBody InterjectRequest request) {
        if (request == null || blank(request.sessionId()) || request.messages() == null
                || request.messages().isEmpty() || request.messages().stream().anyMatch(this::blank)) {
            return ResponseEntity.badRequest().body(Map.of("error", "sessionId 和 messages 不能为空"));
        }

        Object lock = running.get(request.sessionId());
        if (lock == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "当前会话没有运行中的任务"));
        }
        synchronized (lock) {
            if (running.get(request.sessionId()) != lock) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "当前会话已经结束"));
            }
            for (String message : request.messages()) {
                coordinator.enqueuePending(chatAssistantService, request.sessionId(), message);
            }
        }
        return ResponseEntity.accepted()
                .body(Map.of("accepted", true, "sessionId", request.sessionId()));
    }

    private void run(String sessionId, String firstQuestion, Object lock, SseEmitter emitter) {
        AtomicBoolean open = new AtomicBoolean(true);
        String question = firstQuestion;
        try {
            while (true) {
                BizContext.set("对话助手");
                try (var ignored = TerminalSessionContext.bind("chat:" + sessionId)) {
                    chatAssistantService.run(question, new AgentRunContext(sessionId, event -> {
                        if (!open.get()) return;
                        try {
                            emitter.send(SseEmitter.event().name(event.type()).data(event));
                        } catch (IOException | IllegalStateException e) {
                            open.set(false);
                            log.debug("会话 {} 的 SSE 已断开", sessionId, e);
                        }
                    }));
                } catch (RuntimeException e) {
                    // AgentRunCoordinator 已发送 error、agent_end。
                    log.error("会话 {} 执行失败", sessionId, e);
                } finally {
                    BizContext.clear();
                }

                synchronized (lock) {
                    // 最后一轮读取之后收到的插话，接着作为下一次问题运行。
                    List<String> pending = coordinator.drainPending(chatAssistantService, sessionId);
                    if (pending.isEmpty()) {
                        running.remove(sessionId, lock);
                        break;
                    }
                    question = pending.get(0);
                    for (int i = 1; i < pending.size(); i++) {
                        coordinator.enqueuePending(chatAssistantService, sessionId, pending.get(i));
                    }
                }
            }
        } catch (RuntimeException e) {
            log.error("会话 {} 读取待处理消息失败", sessionId, e);
            if (open.get()) {
                try {
                    emitter.send(SseEmitter.event().name("error")
                            .data(AgentEvents.agentError("读取待处理消息失败").withSessionId(sessionId)));
                } catch (IOException | IllegalStateException ignored) {
                    // 浏览器已经断开时无法再推送。
                }
            }
        } finally {
            running.remove(sessionId, lock);
            emitter.complete();
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
