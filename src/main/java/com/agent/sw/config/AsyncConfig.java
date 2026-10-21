package com.agent.sw.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {
    @Value("${agent.tool-executor.core-size:4}")
    private int toolCorePoolSize;
    @Value("${agent.tool-executor.max-size:16}")
    private int toolMaxPoolSize;
    @Value("${agent.tool-executor.queue-capacity:100}")
    private int toolQueueCapacity;
    @Value("${agent.tool-executor.keep-alive-seconds:60}")
    private int toolKeepAliveSeconds;

    /*
        * 压缩线程池
        * @param 
        * @return
        * */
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
    /*
        * 并发执行工具线程池
        * @param 
        * @return
        * */
    @Bean("toolExecutor")
    public Executor toolExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 常驻线程数
        executor.setCorePoolSize(toolCorePoolSize);
        // 最大线程数
        executor.setMaxPoolSize(toolMaxPoolSize);
        // 等待队列容量
        executor.setQueueCapacity(toolQueueCapacity);
        // 非核心线程空闲回收时间（秒）
        executor.setKeepAliveSeconds(toolKeepAliveSeconds);
        // 线程名，日志里能区分
        executor.setThreadNamePrefix("tool-");
        //队列满了由调用线程自己跑（不丢弃）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 初始化
        executor.initialize();
        return executor;
    }
}
