package com.agent.tongagent.controller;

import com.agent.tongagent.Service.DemoService;
import com.agent.tongagent.Service.TravelAgentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


@Slf4j
@RestController
public class TestController {
    @Autowired
    private TravelAgentService  travelAgentService;
    @Autowired
    private DemoService demoService;

    @GetMapping("/api/test/agent")
    public String agent(@RequestParam String sessionId,
                        @RequestParam(defaultValue = "洛阳天气如何") String question) {
        String answer = demoService.chat(sessionId, question);
        return answer;
    }
}
