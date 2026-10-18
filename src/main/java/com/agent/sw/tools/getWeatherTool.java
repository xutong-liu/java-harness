package com.agent.sw.tools;

import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import com.agent.sw.core.permission.PermissionPolicy;
import com.agent.sw.properties.WeatherProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

@Component
@Slf4j
public class getWeatherTool {
    @Autowired
    private WeatherProperties weatherProperties;

    @AgentTool(toolName = "getWeatherInfo",description = "用来查询城市的未来的天气,不要在城市后面加市,例如:洛阳,不要写成洛阳市,目前这个工具只能查询未来2天的天气信息",biz = "对话助手",model = ExecutionMode.PARALLEL,
            permission = PermissionDecision.DENY)

    public String getWeatherInfo(
            @ToolParam(name = "city", value = "城市名称，如洛阳",required = true ) String cityName
    ){
//        组装请求参数
        LinkedHashMap<String,Object> map = new LinkedHashMap<>();
        map.put("key",weatherProperties.getApiKey());
        map.put("location",cityName);
        map.put("language","zh-Hans");
        map.put("unit","c");
        map.put("start",1);
        map.put("days",2);
//        发送请求;
        String res = HttpUtil.get("https://api.seniverse.com/v3/weather/daily.json",map);
        log.info("心知天气原始响应: {}", res);
        //        转换为Json对象，并解析第三方api返回的天气信息
        JSONObject entries = JSONUtil.parseObj(res);
        if (!entries.containsKey("results")) {
            String status = entries.getStr("status");
            return "错误：查询天气失败：" + status;
        }
        JSONArray result = entries.getJSONArray("results").getJSONObject(0).getJSONArray("daily");
        List<String> weaTherInfoList = new ArrayList<>();
        for (Integer i = 0; i < result.size(); i++) {
            JSONObject item = result.getJSONObject(i);
            String sb = "";
            JSONObject entries1 = JSONUtil.parseObj(item);
            String textDay = entries1.getStr("text_day");
            String textNight = entries1.getStr("text_night");
            String high = entries1.getStr("high");
            String low = entries1.getStr("low");
            sb=cityName+"第"+ (i+1) +"天"+"白天"+textDay+"，晚上"+textNight;
            sb+="，温度"+low+"℃~"+high+"℃";
            weaTherInfoList.add(sb.toString());
        }
//        返回天气信息
        return weaTherInfoList.toString();
    }

}
