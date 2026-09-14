package com.agent.tongagent.controller;

import com.agent.tongagent.Service.TravelAgentService;
import com.agent.tongagent.core.agent.AgentExecutor;
import com.agent.tongagent.core.llm.LlmClient;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.core.tool.ToolScanner;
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
    @Autowired
    private AgentExecutor agentExecutor;
    @Autowired
    private TravelAgentService  travelAgentService;
    @Autowired
    private ToolScanner   toolScanner;
    @GetMapping("/api/test/agent")
    public String agent() {
        String string = agentExecutor.run(travelAgentService.travelAgentSystemPrompt("北京"), "北京未来两天天气怎么样?", toolScanner.getToolDefinitions(), travelAgentService.buildOutputSchema());
        return travelAgentService.parseWeatherSchema(string);
    }
}
