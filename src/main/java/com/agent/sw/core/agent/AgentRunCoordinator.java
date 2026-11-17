package com.agent.sw.core.agent;

import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
import com.agent.sw.core.mcp.McpToolProvider;
import com.agent.sw.core.memory.LlmCompressor;
import com.agent.sw.core.memory.MemoryStore;
import com.agent.sw.core.memory.UserMessageQueue;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.model.AgentRunResult;
import com.agent.sw.core.tool.ToolScanner;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 统一协调任务执行，连接记忆、压缩、插话队列和事件组件。
 * 业务模板负责提供规则，本层负责组织执行流程。
 *
 * <p>会话数据通过“业务前缀 + sessionId”进行关联：
 * 前缀区分业务和数据用途，sessionId 区分具体会话。
 * 历史记忆和待处理消息使用各自的前缀。
 *
 * <p>按当前设计：
 * 1. 未提供 sessionId：作为独立任务执行，
 *    不读取或保存会话记忆，也不接收跨请求插话。
 * 2. 提供 sessionId：可以关联对应的记忆和消息队列。
 *    是否使用历史记忆由业务配置决定；
 *    接入插话队列及消费流程后，可在运行期间接收追加消息。
 *
 * <p>一次独立任务仍然可以包含多轮模型请求和工具调用。
 *
 * @author 刘旭彤
 * @since 2026-10-21
 */
@Component
@Slf4j
public class AgentRunCoordinator {

    private final AgentExecutor agentExecutor;
    private final ToolScanner toolScanner;
    private final MemoryStore memoryStore;
    private final LlmCompressor compressor;
    private final UserMessageQueue messageQueue;
    private final McpToolProvider mcpToolProvider;

    public AgentRunCoordinator(
            AgentExecutor agentExecutor,
            ToolScanner toolScanner,
            MemoryStore memoryStore,
            LlmCompressor compressor,
            UserMessageQueue messageQueue,
            McpToolProvider mcpToolProvider
    ) {
        this.agentExecutor = agentExecutor;
        this.toolScanner = toolScanner;
        this.memoryStore = memoryStore;
        this.compressor = compressor;
        this.messageQueue = messageQueue;
        this.mcpToolProvider = mcpToolProvider;
    }

    /** 将同一会话的新消息交给现有插话队列，运行中的内核会在下一轮读取。 */
    public void enqueuePending(AbstractAgentService business, String conversationId, String message) {
        messageQueue.appendUserMessages(
                business.keyUserMessagesPrefix() + conversationId,
                message
        );
    }

    /** 本次运行结束后，取出尚未被内核读取的消息，用于启动下一次运行。 */
    public List<String> drainPending(AbstractAgentService business, String conversationId) {
        return messageQueue.getAllUserMessages(
                business.keyUserMessagesPrefix() + conversationId
        );
    }

    //运行
    public String execute(
            AbstractAgentService business,
            String question,
            AgentRunContext context
    ) {

        if (question == null || question.isBlank()) {
            throw new IllegalArgumentException("question 不能为空");
        }

        AgentRunContext current;

        //处理会话id为空的情况
        if (context == null) {
            current = new AgentRunContext(null, null);
        } else {
            current = context;
        }

        //对话id
        String conversationId = current.conversationId();


        boolean hasConversation =
                conversationId != null
                        && !conversationId.isBlank();

        //记忆功能的前提是有会话id和开启记忆
        boolean useMemory =
                hasConversation && business.enableMemory();

        //记忆的key
        String memoryKey = hasConversation
                ? business.keyMemoryPrefix() + conversationId
                : null;

        //队列的key
        String queueKey = hasConversation
                ? business.keyUserMessagesPrefix() + conversationId
                : null;

        //给钩子赋值
        Consumer<AgentEvent> sink = createSink(current);

        String answer = "";

        try {

            //开始的钩子
            sink.accept(AgentEvents.agentStart(question));

            // 一、本次业务使用的模型输入和工具。
            String systemPrompt = business.systemPrompt();

            List<String> exclude = business.enableRag()
                    ? List.of()
                    : List.of("searchKnowledge");

            List<Map<String, Object>> tools =
                    toolScanner.getToolDefinitions(
                            business.allowedTools(),
                            exclude
                    );

            // 只追加当前 Agent 选择的 MCP 服务所提供的工具
            tools.addAll(
                    mcpToolProvider.getModelTools(
                            business.allowedMcpServers()
                    )
            );

            Map<String, Object> schema =
                    business.outputSchema();

            // 二、读取并压缩历史。
            List<AgentMessage> history = new ArrayList<>();

            if (useMemory) {

                //取出记忆
                history.addAll(memoryStore.getMemory(memoryKey));

                // 满足压缩条件则压缩，不满足则不压缩
                List<AgentMessage> compressed =
                        compressor.compressMessages(
                                history,
                                sink,
                                business.compressExtraPrompt(),
                                business.compressThreshold(),
                                business.retainTokens(),
                                systemPrompt,
                                tools,
                                schema
                        );

                //如果触发压缩，则把压缩后的替换原来的
                if (compressed != history) {
                    memoryStore.replaceMemory(
                            memoryKey,
                            compressed
                    );
                }

                history = compressed;

                // 历史已经读取，当前问题不会被重复传入模型。
                // 先保存当前问题，保证后续插话的存储顺序。
                memoryStore.appendMemory(
                        memoryKey,
                        AgentMessage.user(question)
                );
            }

            // 三、为内核提供插话读取回调。
            Supplier<List<String>> pollPending = () -> {

                //没有指定会话
                if (!hasConversation) {
                    return List.of();
                }

                //取出消息队列的全部消息
                List<String> pending =
                        messageQueue.getAllUserMessages(queueKey);

                if (useMemory) {

                    //一条条加入到总的对话里面
                    for (String message : pending) {
                        memoryStore.appendMemory(
                                memoryKey,
                                AgentMessage.user(message)
                        );
                    }
                }

                return pending;
            };

            // 四、执行模型与工具循环。
            AgentRunResult result = agentExecutor.run(
                    business.serviceName(),
                    systemPrompt,
                    question,
                    tools,
                    schema,
                    history,
                    sink,
                    pollPending
            );

            // 五、 Schema 解析规则。
            answer = result.schemaFormatted()
                    ? business.parseResult(result.content())
                    : result.content();

            // 六、成功完成后保存回答。
            if (useMemory) {
                memoryStore.appendMemory(
                        memoryKey,
                        AgentMessage.assistant(answer)
                );
            }

            return answer;

        } catch (RuntimeException e) {
            log.error(
                    "Agent 执行失败，业务={}",
                    business.serviceName(),
                    e
            );

            sink.accept(
                    AgentEvents.agentError(
                            business.errorMessage(e)
                    )
            );

            throw e;

        } finally {

            //结束的钩子
            sink.accept(
                    AgentEvents.agentEnd(question, answer)
            );
        }
    }

    /**
     * 为每次运行单独创建事件出口。
     * 页面断连或监听器异常，不应打断已经开始的工具执行。
     */
    private Consumer<AgentEvent> createSink(
            AgentRunContext context
    )
    {
        return event -> {
            if (context.sink() == null) {
                return;
            }

            //
            try {
                context.sink().accept(
                        event.withSessionId(context.conversationId())
                );
            } catch (RuntimeException e) {
                log.warn("事件接收器处理失败", e);
            }
        };
    }
}
