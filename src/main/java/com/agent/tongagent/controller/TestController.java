package com.agent.tongagent.controller;

import com.agent.tongagent.core.llm.LlmClient;
import com.agent.tongagent.core.model.AgentMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
public class TestController {
    @Autowired
    private LlmClient llmClient;
    @GetMapping("/api/test/ping")
    public String ping(@RequestParam String message) {
        List<AgentMessage> messages=new ArrayList<>();
        messages.add(AgentMessage.user(message));
        return llmClient.chat( messages);
    }
    @GetMapping("/api/test/tools")
    public String tools(@RequestParam String message) {
        List<AgentMessage> messages=new ArrayList<>();
        messages.add(AgentMessage.user(message));
        Map<String, Object> map = Map.of(
                "type", "function",
                "function", Map.of(
                        "name", "get_weather",
                        "description", "查询指定城市的当前天气",
                        "parameters", Map.of(
                                "type", "object",
                                "properties", Map.of("city", Map.of("type", "string", "description", "城市名称")),
                                "required", List.of("city")
                        )
                )
        );
        return llmClient.chatWithTool( messages,List.of(map));
    }
}
