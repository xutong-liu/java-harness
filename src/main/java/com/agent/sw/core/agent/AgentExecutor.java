package com.agent.sw.core.agent;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
import com.agent.sw.core.hook.events.ToolExecResult;
import com.agent.sw.core.llm.LlmClient;
import com.agent.sw.core.mcp.McpToolProvider;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.model.AgentRunResult;
import com.agent.sw.core.tool.ToolBatchExecutor;
import com.agent.sw.core.tool.ToolScanner;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 整个harness的逻辑内核
 *
 * @author 刘旭彤
 * @since 2026-10-18
 */

@Component
@Slf4j
public class AgentExecutor {
    @Autowired
    private LlmClient llmClient;
    @Autowired
    private ToolBatchExecutor toolBatchExecutor;
    @Autowired
    private ToolScanner toolScanner;
    @Autowired
    private McpToolProvider mcpToolProvider;

    @Value("${agent.execution.max-rounds:10}")
    private int maxRound = 10;

    /*
     * 传入系统提示词,用户问题,以及可以使用的工具信息,最后返回按照schema格式的数据信息
     * @param systemPrompt 业务提示词，question 用户问题，tools 工具详情，schema 最后返回应该遵守的格式，List<AgentMessage> history 历史上下文
     * @return
     * */
    public AgentRunResult run(String serviceName,
                              String systemPrompt,
                              String question,
                              List<Map<String, Object>> tools,
                              Map<String, Object> schema,
                              List<AgentMessage> history,
                              Consumer<AgentEvent> sink,
                              Supplier<List<String>> pollPending) {
//        先把总体提示词给传入和用户的问题传入
        List<AgentMessage> sumMessages = new ArrayList<>();
        sumMessages.add(AgentMessage.system(systemPrompt));

//        拼接历史记忆
        if (history != null) {
            sumMessages.addAll(history);
        }

//        拼接用户问题
        sumMessages.add(AgentMessage.user(question));

        int round = 0;

        boolean allToolsSucceeded  = true;

        //    React循环，直到没有工具调用
        while (round++ < maxRound) {
        //循环开始前追加一次用户的消息
            List<String> userAllMessages = pollPending.get();
            if (userAllMessages != null) {
                for (String msg : userAllMessages) {
                    sumMessages.add(AgentMessage.user(msg));
                }
            }
//            预埋循环开始的钩子
            sink.accept(AgentEvents.roundStart(round));

            // 拿取模型回复
            boolean pushToken = (schema == null);
            // 没schema返回格式，则不流式推给前端
            AgentMessage response = llmClient.chatWithStreamTool(sumMessages, tools,sink,pushToken);

            //---模型自己决定不需要调取工具则可以结束
            if (response.getToolCalls() == null || response.getToolCalls().isEmpty()) {
                // 如果不指定schema，直接返回模型的回答
                if (schema == null || !allToolsSucceeded ) {
                    // 返回模型的回答
                    return new AgentRunResult(response.getContent(), false);

                }
                // 需要结构化 → 追加两条，再调一次（带 schema、不带 tools）
                sumMessages.add(response);
                sumMessages.add(AgentMessage.user("请把上面的回答按指定的 JSON 格式输出"));

                String formatted =
                        llmClient.chatWithFormat(sumMessages, schema);
                return new AgentRunResult(formatted, true);
            }


            //---若需要使用工具
            List<AgentMessage.ToolCall> toolCalls = response.getToolCalls();
            //先进行白名单测试，查看模型是否编造不存在的工具
            // 本次实际提供给模型的工具，才允许执行
            Set<String> toolNamesList = new HashSet<>();

            for (Map<String, Object> tool : tools) {

                Object functionValue = tool.get("function");

                if (!(functionValue instanceof Map<?, ?> function)) {
                    throw new IllegalArgumentException("工具定义缺少 function");
                }

                Object nameValue = function.get("name");

                if (!(nameValue instanceof String toolName)
                        || toolName.isBlank()) {
                    throw new IllegalArgumentException("工具定义缺少有效名称");
                }

                toolNamesList.add(toolName);
            }

            // 默认本轮工具调用都在允许范围内
            boolean isRealTool = true;

            //遍历模型需要的工具，如果模型需要的工具不存在则给模型返回提示信息
            for (AgentMessage.ToolCall toolCall : toolCalls) {
                if(toolNamesList.contains(toolCall.getName())){
                    continue;
                }else {
                    isRealTool=false;
                    break;
                }
            }

            sumMessages.add(response);
            // 如果模型出现瞎编的工具，则返回给模型让模型自己改正
            if (!isRealTool) {

                // 记录本次运行出现过工具调用错误。
                allToolsSucceeded = false;

                for (AgentMessage.ToolCall toolCall : toolCalls) {
                    String tip = toolNamesList.contains(toolCall.getName())
                            ? GlobalConstant.TOOL_ERROR_PREFIX+"本轮存在不存在的工具，已整批跳过，请仅使用可用工具重新调用"
                            : GlobalConstant.TOOL_ERROR_PREFIX+"不存在的工具 " + toolCall.getName() + "，可用工具为 " + toolNamesList;
                    sumMessages.add(AgentMessage.tool(tip, toolCall.getId()));
                }
                log.warn("检测到模型编造工具，本轮工具全部跳过");
                // 对外层循环continue，直接进下一轮，模型会看到错误提示
                continue;
            }


            //执行工具
            List<ToolExecResult> results =
                    toolBatchExecutor.execute(toolCalls, sink);

            for (ToolExecResult result : results) {
                String text = result.getResult();

                //查看执行工具中是否有出错的地方
                boolean isError =
                text == null|| text.startsWith(GlobalConstant.TOOL_ERROR_PREFIX);

                if (isError) {
                    allToolsSucceeded  = false;
                }

                //加到总体对话里面
                sumMessages.add(AgentMessage.tool(
                        text,
                        result.getToolCall().getId()
                ));
            }
            log.info("第 {} 轮，模型要求调用 {} 个工具", round, response.getToolCalls().size());
        }
        throw new RuntimeException("超过最大轮数 " + maxRound);
    }
}
