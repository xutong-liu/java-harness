package com.agent.tongagent.controller;

import com.agent.tongagent.Service.TravelAgentService;
import com.agent.tongagent.core.hook.events.AgentEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.function.Consumer;

@RestController
public class ChatController {

    @Autowired
    private TravelAgentService travelAgentService;

    @GetMapping(value = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestParam String sessionId,
                             @RequestParam String question) {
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
            try {
                travelAgentService.chat(sessionId,sink);
                emitter.complete();
            } catch (Exception e) {
                emitter.completeWithError(e);
            }
        }).start();

        return emitter;
    }
}
