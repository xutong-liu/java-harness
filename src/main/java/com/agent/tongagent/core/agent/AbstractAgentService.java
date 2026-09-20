package com.agent.tongagent.core.agent;

import java.util.function.Consumer;

import ch.qos.logback.classic.spi.EventArgUtil;
import com.agent.tongagent.core.hook.events.AgentEvents;
import com.agent.tongagent.core.memory.LlmCompressor;
import com.agent.tongagent.core.memory.MemoryStore;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.core.tool.ToolInvoker;
import com.agent.tongagent.core.tool.ToolScanner;
import com.agent.tongagent.infrastructure.memory.RedisUserMessages;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import com.agent.tongagent.core.hook.events.AgentEvent;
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
    @Autowired protected RedisUserMessages redisUserMessages;
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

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
//    最大承受的token数量
    protected abstract int compressThreshold();

//把用户的消息提交到对应的队列里面
    public final void submit(String sessionId, String question) {
        redisUserMessages.appendUserMessages(keyUserMessagesPrefix() + sessionId, question);
    }



    // ===== 框架逻辑，子类不用管 =====
    public final void chat(String sessionId,Consumer<AgentEvent>sink) {
        boolean useMemory = enableMemory();


//        sink 兜底（防止 null）
            Consumer<AgentEvent> safe = (sink == null) ? e -> {
            } : sink;

//       给sink赋值session
            Consumer<AgentEvent> bound = event -> safe.accept(event.withSessionId(sessionId));

            String memoryKey = keyMemoryPrefix() + sessionId;
            List<AgentMessage> history;
            String question="";
//      用户不追加对话则结束

while ((question = redisUserMessages.getUserMessages(keyUserMessagesPrefix() + sessionId)) != null) {

    // 队列空 → 结束
            if (question == null) {
                break;
            }
//      预埋智能体开始钩子
            bound.accept(AgentEvents.agentStart(question));

            String answer = "";
            try {
//        判断是否需要记忆
                if (useMemory) {
                    //        拿取业务的上下文
                    history = memoryStore.getMemory(memoryKey);
                    //      根据业务上面的要求开始压缩
                    List<AgentMessage> compressed = llmCompressor.compressMessages(
                            history, bound, compressExtraPrompt(), compressThreshold());
                    //        成功压缩小之后替换原先的上下文
                    if (compressed.size() < history.size()) {
                        memoryStore.replaceMemory(memoryKey, compressed);
                    }
                    history = compressed;
                } else {
                    history = new ArrayList<>();
                }

//        得到React循环后的最后的结果，当schema为空，则是返回connect，非空则按照schema格式进行返回
                Map<String, Object> schema = outputSchema();

                String raw = agentExecutor.run(
                        systemPrompt(),
                        question,
                        toolScanner.getToolDefinitions(serviceName()),
                        schema,
                        history,
                        bound);
//        根据schema结构是否为空,来返回不同情况,如果最后返回schema结构为空.则不解析,反之则进行解析
                answer = (schema == null) ? raw : parseResult(raw);
//        根据是否需要记忆功能来选择是否加载上下文
                if (useMemory) {
                    memoryStore.appendMemory(memoryKey, AgentMessage.user(question));
                    memoryStore.appendMemory(memoryKey, AgentMessage.assistant(answer));
                }

            } finally {

//            预埋智能体结束钩子
                bound.accept(AgentEvents.agentEnd(question,answer));

            }
        }
    }
}
