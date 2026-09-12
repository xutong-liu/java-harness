package com.agent.tongagent;

import com.agent.tongagent.Util.getWeatherUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TongAgentApplicationTests {
    @Autowired
    private getWeatherUtil getWeatherUtil;
    @Test
    void contextLoads() {
        System.out.println(getWeatherUtil.getWeatherInfo("北京"));
    }

}
