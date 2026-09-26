package com.agent.sw.core.memory;

import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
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
            "这是一份自动生成的检查点，浓缩了对话中较早的一段内容，用以释放上下文空间。" +
                    "请把其中记录的内容当作已经确立的背景信息，在此基础上继续，不要重述它。" +
                    "直接从后面的消息继续任务，不要提及或承认这份检查点的存在。";
    /*
        * 压缩上下文
        * @param 历史记录,钩子，专属于某业务的专属提示词
        * @return 压缩后的历史（摘要 + 最近 KEEP_RECENT 条）
        * */
    public List<AgentMessage>compressMessages(List<AgentMessage> history, Consumer<AgentEvent> sink, String bizExtraPrompt, int maxTokenNumber,int retainTokens,
                                              String systemPrompt, List<Map<String, Object>> tools, Map<String, Object> schema)

    {
        if (history == null || history.isEmpty()) {
            return history;
        }
        //        计算该业务token固定数量
        int fixedOverhead = tokenCalculator.estimateFixedOverhead(systemPrompt, tools, schema);
        int totalTokens = tokenCalculator.estimateHistoryCount(history) + fixedOverhead;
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
    private String buildCompressPrompt(List<AgentMessage> messages,String bizExtraPrompt) {
        StringBuilder sb = new StringBuilder();
        sb.append("你现在要充当上下文压缩引擎。把下面的对话浓缩成一份结构化摘要，")
                .append("使后续对话能在不丢失关键信息的前提下继续。\n\n");
        sb.append("严格按下面的 Markdown 结构输出，每个章节都不能省略，空章节写“(none)”。")
                .append("用简短条目，不要写叙述性长句。\n\n");
        sb.append("## 用户的诉求\n")
                .append("- [用户提出过的问题、目标、期望]\n\n");
        sb.append("## 已确认的事实\n")
                .append("- [对话中出现并确认过的具体信息：名称、数值、日期、地点等]\n\n");
        sb.append("## 已给出的结论\n")
                .append("- [已经回答过、达成一致的内容]\n\n");
        sb.append("## 待办事项\n")
                .append("- [用户提过但尚未解决的部分]\n\n");
        sb.append("## 关键上下文\n")
                .append("- [偏好、约束、需要记住的前提]\n\n");
        sb.append("规则：\n")
                .append("- 保留所有具体数值、名称、日期等精确信息\n")
                .append("- 忠实记录用户的偏好和明确要求，尤其是纠正意见\n")
                .append("- 不要提及本次摘要请求，也不要提及上下文被压缩过\n")
                .append("- 只输出摘要文本，不要有任何额外说明\n\n");

        if (bizExtraPrompt != null && !bizExtraPrompt.isBlank()) {
            sb.append(bizExtraPrompt).append("\n\n");
        }
        sb.append("对话内容：\n");
        for (AgentMessage msg : messages) {
            sb.append("[").append(msg.getRole()).append("] ")
                    .append(msg.getContent()).append("\n");
        }
        return sb.toString();
    }
}
