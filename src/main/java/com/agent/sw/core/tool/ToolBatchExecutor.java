package com.agent.sw.core.tool;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
import com.agent.sw.core.hook.events.ToolExecResult;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.util.BizContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * 处理工具的串并行，遇见并行放到列表不消费，串的话直接执行前面的串再消费，最后再查询是否还有剩余的并行，有则消费
 *
 * @author 刘旭彤
 * @since 2026-·10-18
 */

@Component
public class ToolBatchExecutor {

    @Autowired
    @Qualifier("toolExecutor")
    private Executor toolExecutor;

    @Autowired
    private ToolInvoker toolInvoker;

    /**
     * 本轮工具执行入口。
     *
     * 连续的并行工具一起执行；
     * 遇到串行工具，先等待前面的并行工具完成。
     */
    public List<ToolExecResult> execute(
            List<AgentMessage.ToolCall> toolCalls,
            Consumer<AgentEvent> sink) {

        List<ToolExecResult> results = new ArrayList<>();

        // 暂存连续出现的并行工具。
        List<AgentMessage.ToolCall> parallelCalls = new ArrayList<>();

        for (AgentMessage.ToolCall toolCall : toolCalls) {

            ExecutionMode mode =
                    toolInvoker.getToolMode(toolCall.getName());


            if (mode == ExecutionMode.PARALLEL) {
                parallelCalls.add(toolCall);
                continue;
            }

            // 当前工具需要串行：
            // 先执行并等待前面收集到的并行工具。
            if (!parallelCalls.isEmpty()) {
                results.addAll(parallelExecute(parallelCalls, sink));
                parallelCalls.clear();
            }

            // 当前串行工具执行完，才能继续处理后面的工具。
            results.add(sequentialExecute(toolCall, sink));
        }

        // 处理列表末尾剩余的并行工具。
        if (!parallelCalls.isEmpty()) {
            results.addAll(parallelExecute(parallelCalls, sink));
        }

        return results;
    }

    /**
     * 串行执行一个工具，执行完成后返回结果。
     */
    public ToolExecResult sequentialExecute(
            AgentMessage.ToolCall toolCall,
            Consumer<AgentEvent> sink) {

        //开始钩子
        sink.accept(AgentEvents.toolStart(
                toolCall.getName(),
                toolCall.getId(),
                toolCall.getArguments()
        ));

        ToolExecResult result = executeOne(toolCall);

        //结束钩子
        emitToolEnd(result, sink);

        return result;
    }

    /**
     * 并行执行：先提交这一组任务，再等待并收集结果。
     */
    public List<ToolExecResult> parallelExecute(
            List<AgentMessage.ToolCall> toolCalls,
            Consumer<AgentEvent> sink) {

        List<CompletableFuture<ToolExecResult>> futures =
                new ArrayList<>();

        // ThreadLocal 不会自动传入线程池，提前获取业务信息。
        String biz = BizContext.get();

        //开始钩子
        for (AgentMessage.ToolCall toolCall : toolCalls) {
            sink.accept(AgentEvents.toolStart(
                    toolCall.getName(),
                    toolCall.getId(),
                    toolCall.getArguments()
            ));
            //放入线程池
            CompletableFuture<ToolExecResult> future =
                    CompletableFuture.supplyAsync(() -> {

                        String previousBiz = BizContext.get();

                        try {
                            BizContext.set(biz);
                            return executeOne(toolCall);
                        } finally {
                            // 恢复线程原来的上下文，避免业务信息串用。
                            if (previousBiz == null) {
                                BizContext.clear();
                            } else {
                                BizContext.set(previousBiz);
                            }
                        }

                    }, toolExecutor);

            futures.add(future);
        }

        List<ToolExecResult> results = new ArrayList<>();

        // 按调用顺序收集结果；任务本身已经提交并行执行。
        for (CompletableFuture<ToolExecResult> future : futures) {
            ToolExecResult result = future.join();

            results.add(result);

            //结束钩子
            emitToolEnd(result, sink);
        }

        return results;
    }

    /**
     * 执行一个工具，并记录耗时。
     * 参数解析、权限检查仍由 ToolInvoker 处理。
     */
    private ToolExecResult executeOne(
            AgentMessage.ToolCall toolCall) {

        long start = System.currentTimeMillis();

        String text;
        try {

            //执行工具返回文本内容
            text = toolInvoker.invoke(toolCall);
        } catch (Exception e) {
            text = GlobalConstant.TOOL_ERROR_PREFIX+"工具执行异常 " + e.getMessage();
        }

        long cost = System.currentTimeMillis() - start;

        return new ToolExecResult(toolCall, text, cost);
    }

    /**
     * 统一发送工具结束事件。
     */
    private void emitToolEnd(
            ToolExecResult result,
            Consumer<AgentEvent> sink) {

        boolean isError =
                result.getResult() == null
                        || result.getResult().startsWith(GlobalConstant.TOOL_ERROR_PREFIX);

        //结束钩子
        sink.accept(AgentEvents.toolEnd(
                result.getToolCall().getName(),
                result.getToolCall().getId(),
                result.getResult(),
                isError,
                result.getCost()
        ));
    }
}