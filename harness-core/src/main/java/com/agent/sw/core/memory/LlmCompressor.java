package com.agent.sw.core.memory;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.events.AgentEvent;
import com.agent.sw.core.events.AgentEvents;
import com.agent.sw.core.llm.LlmClient;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.token.TokenCalculator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Component
@Slf4j
public class LlmCompressor {
    @Autowired
    private LlmClient llmClient;
    @Autowired
    private TokenCalculator  tokenCalculator;

    /** 摘要包装标签 */
    private static final String SUMMARY_OPEN_TAG = "<compacted-summary>";
    private static final String SUMMARY_CLOSE_TAG = "</compacted-summary>";

    /** 摘要前言：告诉模型这是背景，别重述、别承认 */
    private static final String CHECKPOINT_PREAMBLE =
        GlobalConstant.MEMORY_SUMMARY_PREAMBLE;

    /*
        * 压缩上下文
        * @param 历史记录,钩子，专属于某业务的专属提示词
        * @return 压缩后的历史
        * */

    public List<AgentMessage>compressMessages(List<AgentMessage> history, Consumer<AgentEvent> sink, String bizExtraPrompt, int maxTokenNumber,int retainTokens,
                                              String systemPrompt, List<Map<String, Object>> tools, Map<String, Object> schema,String query)

    {
        if (history == null || history.isEmpty()) {
            return history;
        }
        //        计算该业务token固定数量
        int fixedOverhead = tokenCalculator.estimateFixedOverhead(systemPrompt, tools, schema);
        int totalTokens = tokenCalculator.estimateHistoryCount(history) + fixedOverhead+tokenCalculator.estimateOneCount(AgentMessage.user(query));;
        // 触发器：没超就不动
        if (totalTokens <= maxTokenNumber) {
            return history;
        }
//        超最大token数量限制了
        int keepFromIdx  = history.size();
        int accumulated  = 0;
//        遍历,找到最后几条不需要压缩的消息
        for(int i=history.size()-1; i>=0; i--){
//            计算每一条消息的token数量
            accumulated+=tokenCalculator.estimateOneCount(history.get(i));
            keepFromIdx = i;
//            找到超压缩时需要保留的下标
            if (accumulated >= retainTokens) break;
        }
//        如果到第一个还没超压缩时需要保留的token数量,则无需压缩
        if (keepFromIdx == 0) return history;
        //   需要压缩的内容
        ArrayList<AgentMessage> toCompress=new ArrayList<>(history.subList(0, keepFromIdx+1));
        //        不需要压缩的内容
        List<AgentMessage> keep = new ArrayList<>(history.subList(keepFromIdx+1,history.size()));
        int keepTokenCount = tokenCalculator.estimateHistoryCount(keep);
        log.info("【压缩】总{}条/{}token → 压缩{}条，保留{}条/{}token（retainToken={}）",
                history.size(), totalTokens, toCompress.size(), keep.size(), keepTokenCount, retainTokens);
//            预埋开始压缩钩子
        sink.accept(AgentEvents.compressStart(history.size(), toCompress.size()));

        // 调 LLM 生成摘要
        String summary;
        try {
            summary = llmClient.chat(List.of(
                    AgentMessage.user(buildCompressPrompt(toCompress,bizExtraPrompt))
            ));
        } catch (Exception e) {

            //            预埋压缩失败钩子
            sink.accept(AgentEvents.compressError(e.getMessage()));

            log.error("【压缩】LLM 生成摘要失败，保持原历史", e);
            return history;                  // 失败降级：不动原历史
        }

        // 摘要为空也当作失败
        if (summary == null || summary.trim().isEmpty()) {

            //            预埋压缩失败钩子
            sink.accept(AgentEvents.compressError("摘要为空"));

            return history;
        }

        // 组装：包装后的摘要 + 保留的原文
        List<AgentMessage> result = new ArrayList<>();
        result.add(AgentMessage.assistant(
                CHECKPOINT_PREAMBLE + "\n\n" + SUMMARY_OPEN_TAG + "\n"
                        + summary + "\n" + SUMMARY_CLOSE_TAG));
        result.addAll(keep);

        //            预埋压缩完成钩子
        sink.accept(AgentEvents.compressDone(history.size(), result.size()));

        return result;
    }
    /**
     * 构造压缩提示词（通用，不含任何业务名词）
     */
  private String buildCompressPrompt(
        List<AgentMessage> messages,
        String bizExtraPrompt) {

    StringBuilder sb = new StringBuilder(
            GlobalConstant.MEMORY_COMPRESS_PROMPT
    );

    // 保留具体业务额外配置的压缩要求。
    if (bizExtraPrompt != null && !bizExtraPrompt.isBlank()) {
        sb.append(bizExtraPrompt).append("\n\n");
    }

    // 拼接本次需要压缩的历史消息。
    sb.append("对话内容：\n");

    for (AgentMessage msg : messages) {
        sb.append("[")
                .append(msg.getRole())
                .append("] ")
                .append(msg.getContent())
                .append("\n");
    }

    return sb.toString();
}
}