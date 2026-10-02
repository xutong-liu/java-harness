package com.agent.sw.controller;

import com.agent.sw.service.ChatAssistantService;
import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.util.BizContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;

@RestController
public class ChatController {

    @Autowired
    ChatAssistantService chatAssistantService;

    @GetMapping(value = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String sessionId,@RequestParam(defaultValue = "对话助手") String biz){
        // 0 = 不超时（默认 30s 会自动断开）
        SseEmitter emitter = new SseEmitter(0L);

        // ★ sink：把事件写进这条 SSE 连接
        Consumer<AgentEvent> sink = event -> {
            try {
                emitter.send(SseEmitter.event()
                        .name(event.type())      // SSE 事件名
                        .data(event));           // 数据（Spring 自动转 JSON）
            } catch (IOException e) {
                emitter.completeWithError(e);
            }
        };

        // ★ 必须异步跑，否则会阻塞 Tomcat 线程，数据发不出去
        new Thread(() -> {
            BizContext.set(biz);
            try {
                chatAssistantService.chat(sessionId,sink);
                emitter.complete();
            } catch (Exception e) {
                emitter.completeWithError(e);
            }finally {
                BizContext.clear();
            }
        }).start();

        return emitter;
    }
    @PostMapping("/api/agent/submit")
    public String submit(@RequestBody Map<String, String> body) {
        chatAssistantService.submit(body.get("sessionId"), body.get("question"));
        return "ok";
    }
}
