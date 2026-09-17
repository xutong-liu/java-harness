package com.agent.tongagent.core.agent;

import com.agent.tongagent.core.hook.impl.CompressAlert;
import com.agent.tongagent.core.memory.LlmCompressor;
import com.agent.tongagent.core.memory.MemoryStore;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.core.tool.ToolInvoker;
import com.agent.tongagent.core.tool.ToolScanner;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
@Component
public abstract class AbstractAgentService {
    @Autowired
    protected AgentExecutor agentExecutor;
    @Autowired protected MemoryStore memoryStore;
    @Autowired protected ToolScanner toolScanner;
    @Autowired protected LlmCompressor llmCompressor;
    @Autowired protected ToolInvoker toolInvoker;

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

    // ===== 子类可选覆盖 =====
    protected String keyPrefix() { return "agent:session:"; }
//    最大承受的token数量
    protected int compressThreshold() { return 12000; }

    // ===== 框架逻辑，子类不用管 =====
    public final String chat(String sessionId, String question) {
        boolean useMemory = enableMemory();

        String key = keyPrefix() + sessionId;
        List<AgentMessage> history;
//        判断是否需要记忆
        if (useMemory) {
            //        拿取业务的上下文
                  history = memoryStore.getMemory(key);
//      根据业务上面的要求开始压缩
            List<AgentMessage> compressed = llmCompressor.compressMessages(
                    history, new CompressAlert(),compressExtraPrompt(), compressThreshold());
//        成功压缩小之后替换原先的上下文
            if (compressed.size() < history.size()) {
                memoryStore.replaceMemory(key, compressed);
            }
            history = compressed;
        }else{
            history = new ArrayList<>();
        }

//        得到React循环后的最后的结果，当schema为空，则是返回connect，非空则按照schema格式进行返回
        Map<String,Object> schema = outputSchema();
        String raw = agentExecutor.run(
                systemPrompt(),
                question,
                toolScanner.getToolDefinitions(serviceName()),
                schema,
                history);
//        根据schema结构是否为空,来返回不同情况,如果最后返回schema结构为空.则不解析,反之则进行解析
        String answer = (schema == null) ? raw : parseResult(raw);
//        根据是否需要记忆功能来选择是否加载上下文
        if (useMemory) {
            memoryStore.appendMemory(key, AgentMessage.user(question));
            memoryStore.appendMemory(key, AgentMessage.assistant(answer));
        }
        return answer;
    }
}
