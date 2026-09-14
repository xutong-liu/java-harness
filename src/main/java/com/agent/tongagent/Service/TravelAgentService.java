package com.agent.tongagent.Service;

import cn.hutool.json.JSONUtil;
import com.agent.tongagent.Util.getWeatherUtil;
import com.agent.tongagent.core.tool.ToolInvoker;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;


@Service
public class TravelAgentService {
    @Autowired
    private ToolInvoker  toolInvoker;
    @Autowired
    private getWeatherUtil getWeatherUtil;
    /*
        * 拿到cityName的旅游提示词
        * @param  String cityName
        * @return systemPromptResult
        * */
    public String travelAgentSystemPrompt(String cityName) {
        String date = LocalDate.now().toString();
        String week = LocalDate.now().getDayOfWeek()
                .getDisplayName(TextStyle.FULL, Locale.CHINA);
        String time = LocalTime.now().withNano(0).toString();
        String systemPromptResult =
                "你是一名"+cityName+"旅游助手，负责回答用户关于"
                +cityName+"旅游的问题。\n" + 
                        "当前时间：" + date + " " + week + " " + time+
                "\n" +
                "你可以调用工具获取实时信息。调用工具时：\n" +
                "- 参数名必须与工具定义完全一致\n" +
                "- 参数值不要自行添加额外字符\n" +
                "- 用户提到\"今天\"\"明天\"\"后天\"时，请基于上面的当前时间推算\n" +
                "\n" +
                "回答要简洁、准确，用中文回答。\n";
        return systemPromptResult;
    }
    /*
        *构建工具
        * @param 
        * @return
        * */
    @PostConstruct
    public void registerTools(){
        toolInvoker.register("getWeatherInfo", args -> getWeatherUtil.getWeatherInfo(args.getStr("city")));
    }
    /*
        * Schema 格式化响应，让模型严格按照 Schema 格式返回响应
        * @param
        * @return
        * */
    public Map<String,Object> getResponseFormat(){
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
        return (Map<String, Object>) requestBody.get("response_format");

    }

}
