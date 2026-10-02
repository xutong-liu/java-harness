package com.agent.sw.core.agent;

import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
import com.agent.sw.core.hook.events.ToolExecResult;
import com.agent.sw.core.llm.LlmClient;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.tool.ToolInvoker;
import com.agent.sw.core.tool.ToolScanner;
import com.agent.sw.util.BizContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Component
@Slf4j
public class AgentExecutor {
    @Autowired
    private LlmClient llmClient;
    @Autowired
    private ToolInvoker toolInvoker;
    @Autowired
    @Qualifier("toolExecutor")
    private Executor toolExecutor;
    @Autowired
    private ToolScanner toolScanner;

    /*
     * 传入系统提示词,用户问题,以及可以使用的工具信息,最后返回按照schema格式的数据信息
     * @param systemPrompt 业务提示词，question 用户问题，tools 工具详情，schema 最后返回应该遵守的格式，List<AgentMessage> history 历史上下文
     * @return
     * */
//    React循环，直到没有工具调用
    public String run(String serviceName,String systemPrompt, String question, List<Map<String, Object>> tools, Map<String, Object> schema, List<AgentMessage> history, Consumer<AgentEvent> sink, Supplier<List<String>> pollPending) {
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
            int maxRound = 10;//最大循环次数
            boolean anyToolSucceeded = false;
            while (round++ < maxRound) {
//                循环开始前追加一次用户的消息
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
//                没schema返回格式，则不流式推给前端
                AgentMessage response = llmClient.chatWithStreamTool(sumMessages, tools,sink,pushToken);

                //---模型自己决定不需要调取工具则可以结束
                if (response.getToolCalls() == null || response.getToolCalls().isEmpty()) {
                    // 如果不指定schema，直接返回模型的回答
                    if (schema == null || !anyToolSucceeded) {
                    // 返回模型的回答
                     return response.getContent();

                    }
                    // 需要结构化 → 追加两条，再调一次（带 schema、不带 tools）
                    sumMessages.add(response);
                    sumMessages.add(AgentMessage.user("请把上面的回答按指定的 JSON 格式输出"));
                    return llmClient.chatWithFormat(sumMessages, schema);
                }


                //---若需要使用工具
                List<AgentMessage.ToolCall> toolCalls = response.getToolCalls();
                //先进行白名单测试，查看模型是否编造不存在的工具
                boolean isRealTool=true;
                List<String> toolNamesList = toolScanner.getToolNamesByBiz(serviceName);

//                遍历模型需要的工具，如果模型需要的工具不存在则给模型返回提示信息

               for (AgentMessage.ToolCall toolCall : toolCalls) {
                   if(toolNamesList.contains(toolCall.getName())){
                       continue;
                   }else {
                       isRealTool=false;
                       break;
                   }
               }
                sumMessages.add(response);
//               如果模型出现瞎编的工具，则返回给模型让模型自己改正
                if (!isRealTool) {
                    for (AgentMessage.ToolCall toolCall : toolCalls) {
                        String tip = toolNamesList.contains(toolCall.getName())
                                ? "错误：本轮存在不存在的工具，已整批跳过，请仅使用可用工具重新调用"
                                : "错误：不存在的工具 " + toolCall.getName() + "，可用工具为 " + toolNamesList;
                        sumMessages.add(AgentMessage.tool(tip, toolCall.getId()));
                    }
                    log.warn("检测到模型编造工具，本轮工具全部跳过");
                    // 对外层循环continue，直接进下一轮，模型会看到错误提示
                    continue;
                }

                //   遍历整个，判断是否需要然后检查需要的工具中是否含有串行工具
                boolean needSequential=false;
                //需要调取的工具个数为1，按串行处理
                if (toolCalls.size()==1){
                    needSequential=true;
                }
                for (AgentMessage.ToolCall toolCall : toolCalls) {
                //如果有串行的就直接串行
                    if (toolInvoker.getToolMode(toolCall.getName())== ExecutionMode.SEQUENTIAL) {
                        needSequential=true;
                        break;
                    }
                }

                // 串行处理
                if (needSequential) {
                    // 拿到模型需要的工具集合,然后遍历所需要整个工具集合,程序一个个调用工具,在组装成工具角色发给模型
                    for (AgentMessage.ToolCall toolCall : response.getToolCalls()) {

//                预埋模型开始调用工具的钩子
                        sink.accept(AgentEvents.toolStart(
                                toolCall.getName(), toolCall.getId(), toolCall.getArguments()));

//                工具调用的起始时间

                        long t0 = System.currentTimeMillis();
                        // 执行工具调用
                        String toolResult = toolInvoker.invoke(toolCall);
//                计算工具的花费时间
                        long cost = System.currentTimeMillis() - t0;
//                如果工具结果为空，或者有错误的返回，则是错误调用
                        boolean isError = toolResult == null || toolResult.startsWith("错误：");
                        if (!isError) {
                            anyToolSucceeded = true;
                        }
                        sumMessages.add(AgentMessage.tool(toolResult, toolCall.getId()));
                        // 预埋使用工具结束的钩子
                        sink.accept(AgentEvents.toolEnd(
                                toolCall.getName(), toolCall.getId(), toolResult, isError, cost));
                    }
                }
                //线程池并行处理
                else {
                        // 预埋模型开始调用工具的钩子,并行直接全部发完
                    for (AgentMessage.ToolCall toolCall : toolCalls) {
                        sink.accept(AgentEvents.toolStart(
                                toolCall.getName(), toolCall.getId(), toolCall.getArguments()));
                    }

                    // 用来存放线程池里面的任务
                    List<CompletableFuture<ToolExecResult>>futures=new ArrayList<>();
                    for (AgentMessage.ToolCall toolCall : response.getToolCalls()) {
                        String biz = BizContext.get();
                        //把任务放到线程池里面运行
                        CompletableFuture<ToolExecResult> future = CompletableFuture.supplyAsync(
                                () -> {
                                    long t0 = System.currentTimeMillis();
                                    BizContext.set(biz);
                                    String result;
                                    try {
                                        result = toolInvoker.invoke(toolCall);
                                    } catch (Exception e) {
                                        result = "错误：工具执行异常 " + e.getMessage();
                                    }finally {
                                        BizContext.clear();
                                    }
                                    return new ToolExecResult(toolCall, result, System.currentTimeMillis() - t0);
                                }, toolExecutor);
                        futures.add(future);
                    }
//                    遍历整个futures，join()是线程任务完成就拿出来，没完成等待完成
                    for (CompletableFuture<ToolExecResult> future : futures) {
                        ToolExecResult r  = future.join();
                        boolean isError = r.getResult() == null || r.getResult().startsWith("错误：");
                        if (!isError) {
                            anyToolSucceeded = true;
                        }
                        sumMessages.add(AgentMessage.tool(r.getResult(), r.getToolCall().getId()));
                        // 预埋模型结束调用工具的钩子
                        sink.accept(AgentEvents.toolEnd(
                                r.getToolCall().getName(), r.getToolCall().getId(), r.getResult(), isError, r.getCost()));
                    }

                }
                log.info("第 {} 轮，模型要求调用 {} 个工具", round, response.getToolCalls().size());
            }
            throw new RuntimeException("超过最大轮数 " + maxRound);
        }
    }