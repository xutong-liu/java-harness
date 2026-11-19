package com.agent.sw;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;


@EnableAsync
@SpringBootApplication
public class JavaHarnessApplication {
    public static void main(String[] args) {
        SpringApplication.run(JavaHarnessApplication.class, args);
    }

}
