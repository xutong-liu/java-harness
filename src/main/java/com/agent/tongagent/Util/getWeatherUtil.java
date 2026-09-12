package com.agent.tongagent.Util;

import cn.hutool.http.HttpUtil;
import com.agent.tongagent.common.WeatherProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;

@Component
public class getWeatherUtil {
    @Autowired
    private WeatherProperties weatherProperties;
    public String getWeatherInfo(String cityName){
        LinkedHashMap<String,Object> map = new LinkedHashMap<>();
        map.put("key",weatherProperties.getApiKey());
        map.put("location",cityName);
        map.put("language","zh-Hans");
        map.put("unit","c");
        map.put("start",1);
        map.put("days",5);
        HttpUtil httpUtil = new HttpUtil();
        String res = httpUtil.get("https://api.seniverse.com/v3/weather/daily.json",map);
        return res;
    }
}
