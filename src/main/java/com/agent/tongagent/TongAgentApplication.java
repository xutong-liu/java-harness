package com.agent.tongagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@EnableAsync
@SpringBootApplication
public class TongAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(TongAgentApplication.class, args);
    }

}
