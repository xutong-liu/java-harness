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

import java.util.*;

@SpringBootTest
@Slf4j
class TongAgentApplicationTests {
    @Autowired
    private ToolScanner  toolScanner;
    @Test
    void contextLoads() {
        Map<String,Object> requestBody = new LinkedHashMap<>();
        String fmtJson = """
    {
      "type": "json_schema",
      "json_schema": {
        "name": "test",
        "schema": {
          "type": "object",
          "properties": { "answer": { "type": "string" } },
          "required": ["answer"]
        }
      }
    }
    """;
        requestBody.put("response_format", JSONUtil.parseObj(fmtJson));
        Object object = requestBody.get("response_format");
        String fmtJsonStr = JSONUtil.formatJsonStr(JSONUtil.toJsonStr(object));
        log.info(fmtJsonStr);
    }

}
