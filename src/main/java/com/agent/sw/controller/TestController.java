package com.agent.sw.controller;


import com.agent.sw.service.TravelAgentService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;


import java.util.concurrent.atomic.AtomicReference;


@Slf4j
@RestController
public class TestController {
    @Autowired
    private TravelAgentService  travelAgentService;
    @Autowired
    private EmbeddingModel embeddingModel;

    @GetMapping("/api/test/agent")
    public String agent(@RequestParam String sessionId,
                        @RequestParam(defaultValue = "洛阳天气如何") String question) {
        travelAgentService.submit(sessionId, question);

        // 用一个容器接住答案
        AtomicReference<String> answer = new AtomicReference<>("");

        travelAgentService.chat(sessionId, event -> {
            log.info("[事件] type={} session={} payload={}",
                    event.type(), event.sessionId(), event.payload());

            // 收到 agent_end 就把答案存下来
            if ("agent_end".equals(event.type())) {
                answer.set((String) event.get("answer"));
            }
        });

        return answer.get();
    }
    @GetMapping("/test-embed")
    public String testEmbed(String text) {
        float[] vec = embeddingModel.embed(text);
        return "维度=" + vec.length;
    }


}
