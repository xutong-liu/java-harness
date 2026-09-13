package com.agent.tongagent;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.tongagent.Util.getWeatherUtil;
import com.agent.tongagent.core.tool.ToolScanner;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

@SpringBootTest
@Slf4j
class TongAgentApplicationTests {
    @Autowired
    private ToolScanner  toolScanner;
    @Test
    void contextLoads() {
        toolScanner.scan();
    }

}
