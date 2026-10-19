package com.agent.sw.config;

import com.agent.sw.constant.GlobalConstant;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
public class AsyncConfig {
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
        // 常驻 4 个线程
        executor.setCorePoolSize(GlobalConstant.TOOL_CORE_POOL_SIZE);
        // 峰值最多 16 个
        executor.setMaxPoolSize(GlobalConstant.TOOL_MAX_POOL_SIZE);
        // 队列缓冲 100 个任务
        executor.setQueueCapacity(GlobalConstant.TOOL_QUEUE_CAPACITY);
        // 空闲 60 秒回收
        executor.setKeepAliveSeconds(GlobalConstant.TOOL_KEEP_ALIVE_SECONDS);
        // 线程名，日志里能区分
        executor.setThreadNamePrefix("tool-");
        //队列满了由调用线程自己跑（不丢弃）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        // 初始化
        executor.initialize();
        return executor;
    }
}
