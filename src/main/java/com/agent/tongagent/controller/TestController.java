package com.agent.tongagent.controller;

import com.agent.tongagent.Service.TravelAgentService;
import com.agent.tongagent.core.agent.AgentExecutor;
import com.agent.tongagent.core.llm.LlmClient;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.core.tool.ToolScanner;
import com.agent.tongagent.memory.MemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.annotations.Param;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;


@Slf4j
@RestController
public class TestController {
    @Autowired
    private LlmClient llmClient;
    @Autowired
    private AgentExecutor agentExecutor;
    @Autowired
    private TravelAgentService  travelAgentService;
    @Autowired
    private ToolScanner   toolScanner;
    @Autowired
    MemoryStore memoryStore;
    @GetMapping("/api/test/agent")
    public String agent(@RequestParam String sessionId,
                        @RequestParam(defaultValue = "洛阳天气如何") String question) {
        String answer = travelAgentService.chat(sessionId, question);
        return travelAgentService.parseWeatherSchema(answer);
    }

}
