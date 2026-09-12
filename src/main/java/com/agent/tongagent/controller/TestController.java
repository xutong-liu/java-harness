package com.agent.tongagent.controller;

import com.agent.tongagent.core.agent.AgentExecutor;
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
    @Autowired
    private AgentExecutor agentExecutor;
    @GetMapping("/api/test/ping")
    public String ping(@RequestParam String message) {
        List<AgentMessage> messages=new ArrayList<>();
        messages.add(AgentMessage.user(message));
        return llmClient.chat( messages);
    }
    @GetMapping("/api/test/tools")
    public String tools() {
        List<AgentMessage> messages=new ArrayList<>();
        messages.add(AgentMessage.user("洛阳天气怎么样"));
        List<Map<String, Object>> tools = buildTools();
        AgentMessage response01 = llmClient.chatWithTool(messages,tools);
        if(response01.getToolCalls()==null){
            return response01.getContent();
        }
        AgentMessage.ToolCall call = response01.getToolCalls().get(0);
        String toolResult = "洛阳今天晴，气温22℃";
        messages.add(response01);
        messages.add(AgentMessage.tool(toolResult, call.getId()));
        return llmClient.chatWithTool(messages,tools).getContent();
    }
    @GetMapping("/api/test/agent")
    public String agent() {
        List<AgentMessage> messages=new ArrayList<>();
        messages.add(AgentMessage.user("洛阳天气怎么样"));;
        return agentExecutor.run(messages,buildTools());
    }
    public List<Map<String, Object>> buildTools() {
        Map<String,Object> tool= Map.of(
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
        return List.of(tool);
    }
}
