package com.agent.sw.service;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.core.agent.AbstractAgentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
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
public class TravelAgentService extends AbstractAgentService {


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

    private static final String KEY_MEMORY_PREFIX = "agent:travel:session:";

    public static final String TRAVEL_COMPRESS_EXTRA = """
    【本业务特别要求】
    - 必须逐字保留：城市名、日期（如 2026-09-16）、天气现象、温度数值
    - 已推荐过的景点必须列出，避免后续重复推荐
    - 天气数据要与日期对应，不能把具体日期改写成"明天""后天"
    - 记录用户偏好：喜欢或不喜欢哪类景点
    """;

    @Override
    protected String serviceName() {
        return "旅游业务";
    }

    @Override
    protected String systemPrompt() {
        String date = LocalDate.now().toString();
        String week = LocalDate.now().getDayOfWeek()
                .getDisplayName(TextStyle.FULL, Locale.CHINA);
        String time = LocalTime.now().withNano(0).toString();
        String systemPromptResult =
                "你是一名旅游助手，负责回答用户关于旅游的问题。\n" +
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

    @Override
    protected Map<String, Object> outputSchema() {
//        Map<String,Object> wrapper  = new LinkedHashMap<>();
//        wrapper.put("type", "json_schema");
//        wrapper.put("json_schema", Map.of("name", "weather_result", "schema", JSONUtil.parseObj(WEATHER_RESULT_SCHEMA)));
        return null;
    }
    @Override
    protected String parseResult(String raw) {
        if (raw == null || !raw.trim().startsWith("{")) {
            return raw;
        }
        //        解析模型返回的天气信息,先转换为Json对象，方便处理每个字段
        JSONObject entries = JSONUtil.parseObj(raw);
        //        从Json对象中提取city和days字段
        String city = entries.getStr("city");
        JSONArray days = entries.getJSONArray("days");
        if (days == null) {
            return "天气数据格式异常：" + raw;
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

    @Override
    protected String compressExtraPrompt() {
        return TRAVEL_COMPRESS_EXTRA;
    }

    @Override
    protected boolean enableMemory() {
        return true;
    }

    @Override
    protected boolean enableRag() {
        return false;
    }

    @Override
    protected List<String> allowedTools() {
        return List.of("getWeatherTool");
    }

    @Override
    public String keyUserMessagesPrefix() {
        return "agent:UserMessages:session:";
    }

    @Override
    protected String keyMemoryPrefix() {
        return KEY_MEMORY_PREFIX;
    }

}
