package com.agent.sw.config;

import com.agent.sw.core.agent.AgentRegistry;
import com.agent.sw.service.TravelAgentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 用于项目启动时的子agent的注册
 *
 * @author 刘旭彤
 * @since 2026-11-12
 */
@Configuration
@Slf4j
public class AgentRegistrationConfig {

    @Bean
    public ApplicationRunner registerSubAgents(
            AgentRegistry agentRegistry,
            TravelAgentService travelAgentService
    ){
        //返回一个任务，Spring Boot 项目启动时执行一次
        return args -> {
            agentRegistry.register(
                    "travelAgent",
                    "负责处理旅游相关任务，例如查询城市天气和推荐景点",
                    travelAgentService
            );
            log.info(
                    "[多Agent] 子 Agent 注册完成：{}",
                    agentRegistry.getAll().keySet()
            );
        };
    }
}
