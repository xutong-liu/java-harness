package com.agent.sw.core.agent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
@Slf4j
@Component
public abstract class AbstractAgentService {
    @Autowired
    private AgentRunCoordinator coordinator;

    // 历史压缩的触发阈值。
    @Value("${agent.memory.compress-threshold:120000}")
    private int defaultCompressThreshold;

    // 压缩时保留的近期消息 Token 数。
    @Value("${agent.memory.retain-tokens:2000}")
    private int defaultRetainTokens;

    // ===== 子类必须实现（业务数据） =====
//    业务的名称
    protected  abstract String serviceName ();
    //    业务的系统提示词
    protected abstract String systemPrompt();
    //    业务要求的返回schema
    protected abstract Map<String,Object> outputSchema();
    //    对业务返回schema的解析方式
    protected abstract String parseResult(String raw);
    //    业务的压缩提示词(主要针对于不同业务的关键点不一样)
    protected abstract String compressExtraPrompt();
    //    是否需要上下文记忆
    protected abstract boolean enableMemory();

    //    是否需要Rag知识库
    protected abstract boolean enableRag();

    //    存储用户追加消息使用key前缀
    protected abstract String keyUserMessagesPrefix();

    //    对话记忆使用key前缀
    protected abstract String keyMemoryPrefix();
    
    //当前 Agent 允许使用的本地工具，默认没有
    protected List<String> allowedTools() {
    return List.of();
}
    //当前这个agent允许使用的mcp服务
    protected List<String> allowedMcpServers() {
    return List.of();
    }
    //    最大承受的token数量
    protected int compressThreshold() {
        return defaultCompressThreshold;
    }
    //    压缩的时候保留最后多少token的消息
    protected int retainTokens() {
        return defaultRetainTokens;
    }


    /**
     * 简单任务，不使用会话记忆。
     */
    public final String run(String question) {
        return coordinator.execute(
                this,
                question,
                new AgentRunContext(null, null)
        );
    }

    /**
     * 按需提供会话信息和事件出口。
     */
    public final String run(
            String question,
            AgentRunContext context
    ) {
        return coordinator.execute(this, question, context);
    }

    /**
     * 将运行异常转换为错误说明，子类可以重写。
     */
    protected String errorMessage(RuntimeException exception) {
        String message = exception.getMessage();

        return message == null || message.isBlank()
                ? "Agent 执行失败"
                : message;
    }
}
