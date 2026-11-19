package com.agent.sw.controller;


import com.agent.sw.core.agent.AgentRunContext;
import com.agent.sw.service.TravelAgentService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;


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
        return travelAgentService.run(question, new AgentRunContext(sessionId, event -> {
            log.info("[事件] type={} session={} payload={}",
                    event.type(), event.sessionId(), event.payload());
        }));
    }
    @GetMapping("/test-embed")
    public String testEmbed(String text) {
        float[] vec = embeddingModel.embed(text);
        return "维度=" + vec.length;
    }


}
