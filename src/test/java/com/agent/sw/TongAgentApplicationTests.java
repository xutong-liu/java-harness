package com.agent.sw;

import cn.hutool.json.JSONUtil;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.tool.ToolScanner;
import com.agent.sw.properties.AgentTextProperties;
import com.agent.sw.tools.KnowledgeTool;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.*;

@SpringBootTest
@Slf4j
class TongAgentApplicationTests {
    @Autowired
    private KnowledgeTool knowledgeTool;
    @Test
    void contextLoads() {
        knowledgeTool.searchKnowledge("洛阳遗址");
    }
}
