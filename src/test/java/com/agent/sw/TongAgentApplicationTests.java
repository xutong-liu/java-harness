package com.agent.sw;

import cn.hutool.json.JSONUtil;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.tool.ToolScanner;
import com.agent.sw.properties.AgentTextProperties;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.*;

@SpringBootTest
@Slf4j
class TongAgentApplicationTests {
    @Autowired
    private AgentTextProperties    agentTextProperties;
    @Test
    void contextLoads() {
        log.info("{},{}",agentTextProperties.getModel(),agentTextProperties.getBaseUrl());
    }
}
