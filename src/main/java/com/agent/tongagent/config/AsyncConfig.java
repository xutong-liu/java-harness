package com.agent.tongagent.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {
    @Bean("compressExecutor")
    public Executor createExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 核心线程数：常驻
        executor.setCorePoolSize(2);
        // 最大线程数：峰值
        executor.setMaxPoolSize(4);
        // 队列容量：缓冲
        executor.setQueueCapacity(20);
        // 空闲线程存活时间（秒）
        executor.setKeepAliveSeconds(60);
        // 线程名前缀（日志里能区分）
        executor.setThreadNamePrefix("compress-");
        // 队列满了直接丢弃（压缩不是必须的）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        // 初始化
        executor.initialize();
        return executor;
    }
}
