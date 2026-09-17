package com.agent.tongagent.Service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.tongagent.core.hook.impl.CompressAlert;
import com.agent.tongagent.core.memory.LlmCompressor;
import com.agent.tongagent.tools.getSpotUtil;
import com.agent.tongagent.tools.getWeatherUtil;
import com.agent.tongagent.core.agent.AgentExecutor;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.core.tool.ToolInvoker;
import com.agent.tongagent.core.tool.ToolScanner;
import com.agent.tongagent.core.memory.MemoryStore;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;


@Service
@Slf4j
/*
    * 用户能够自己diy的层
    * @param
    * @return
    * */
public class TravelAgentService {
    @Autowired
    private ToolInvoker  toolInvoker;
    @Autowired
    private getWeatherUtil getWeatherUtil;
    @Autowired
    private MemoryStore memoryStore;
    @Autowired
    private AgentExecutor  agentExecutor;
    @Autowired
    private ToolScanner   toolScanner;
    @Autowired
    private LlmCompressor   llmCompressor;
    @Autowired
    private getSpotUtil  spotUtil;

    /** 累计 token 超过此值时，把超出的前缀部分压缩掉 */
    private static final int MAX_TOKEN_NUMBER=12000;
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
        toolInvoker.register("getSpots",
                args -> spotUtil.getSpots(args.getStr("city")));
    }
    /*
        * Schema 格式化响应，让模型严格按照 Schema 格式返回响应
        * @param
        * @return
        * */
    private static final String WEATHER_RESULT_SCHEMA = """
    {
      "type": "object",
      "properties": {
        "city": { "type": "string", "description": "城市名称，如洛阳" },
        "days": {
          "type": "array",
          "items": {
            "type": "object",
            "properties": {
              "date":    { "type": "string", "description": "日期，如2023-12-12" },
              "text_day_weather": { "type": "string", "description": "天气，如晴天" },
              "text_night_weather": { "type": "string", "description": "天气，如阴天" },
              "high":    { "type": "integer", "description": "最高温度，如25" },
              "low":     { "type": "integer", "description": "最低温度，如15" }
            },
            "required": ["date","text_day_weather","text_night_weather","high","low"]
          }
        }
      },
      "required": ["city","days"]
    }
    """;
    public Map<String,Object>buildOutputSchema(){
        Map<String,Object> wrapper  = new LinkedHashMap<>();
        wrapper.put("type", "json_schema");
        wrapper.put("json_schema", Map.of("name", "weather_result", "schema", JSONUtil.parseObj(WEATHER_RESULT_SCHEMA)));
        return wrapper;
    }
    /*
        * 解析模型返回的schema天气信息
        * @param
        * @return
        * */
    public String parseWeatherSchema(String weatherJson){
        if (weatherJson == null || !weatherJson.trim().startsWith("{")) {
            return weatherJson;
        }
        //        解析模型返回的天气信息,先转换为Json对象，方便处理每个字段
        JSONObject entries = JSONUtil.parseObj(weatherJson);
        //        从Json对象中提取city和days字段
        String city = entries.getStr("city");
        JSONArray days = entries.getJSONArray("days");
        if (days == null) {
            return "天气数据格式异常：" + weatherJson;
        }
        //    遍历days数组，提取每个日期的天气信息
        StringBuilder resultStr = new StringBuilder();
        for (int i = 0; i < days.size(); i++) {
            JSONObject day = days.getJSONObject(i);
            String date = day.getStr("date");
            String dayWeather = day.getStr("text_day_weather");
            String nightWeather = day.getStr("text_night_weather");
            int high = day.getInt("high");
            int low = day.getInt("low");
            resultStr.append(date).append("城市："+city+",天气状况：白天：" + dayWeather + " ，夜间：" + nightWeather + " ，最高温度：" + high + "℃ ，最低温度：" + low + "℃\n");
        }
        return resultStr.toString();
    }
    /*
        * 设置专属于这个业务的Redis字段，以便于做记忆短期记忆功能
        * @param
        * @return
        * */
    private static final String KEY_PREFIX = "agent:travel:session:";

    public static final String TRAVEL_COMPRESS_EXTRA = """
    【本业务特别要求】
    - 必须逐字保留：城市名、日期（如 2026-09-16）、天气现象、温度数值
    - 已推荐过的景点必须列出，避免后续重复推荐
    - 天气数据要与日期对应，不能把具体日期改写成"明天""后天"
    - 记录用户偏好：喜欢或不喜欢哪类景点
    """;
    /*
     * 执行该业务
     * @param 任务sessionId，用户的问题,补充专属于该业务的压缩提示词(针对于保留业务的重要信息)
     * @return
     * */
    public String chat(String sessionId, String question) {
        String key=KEY_PREFIX+sessionId;
        // 读历史
        List<AgentMessage> history = memoryStore.getMemory(key);
        //创建钩子对象
        CompressAlert compressAlert=new CompressAlert();
        //先进行压缩
        List<AgentMessage> compressedHistory = llmCompressor.compressMessages(history,compressAlert,TRAVEL_COMPRESS_EXTRA,MAX_TOKEN_NUMBER);
        // 判断是否成功压小了,替换Redis之前的消息
        if (compressedHistory.size() < history.size()) {
            memoryStore.replaceMemory(key, compressedHistory);
            log.info("【压缩】写回 Redis: {} 条 → {} 条",
                    history.size(), compressedHistory.size());
        }
        //调内核
        String answerOnSchema = agentExecutor.run(
                travelAgentSystemPrompt("洛阳"),
                question,
                toolScanner.getToolDefinitions("旅游业务"),
               null,
                compressedHistory
        );
//        将最后一次的模型响应转化为对应的schema格式
        String answer = this.parseWeatherSchema(answerOnSchema);
        memoryStore.appendMemory(key, AgentMessage.user(question));
        memoryStore.appendMemory(key, AgentMessage.assistant(answer));
        return answer;
    }
}
