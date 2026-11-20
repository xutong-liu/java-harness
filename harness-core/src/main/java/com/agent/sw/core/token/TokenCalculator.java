package com.agent.sw.core.token;

import cn.hutool.json.JSONUtil;
import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.model.AgentMessage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
@Component
public class TokenCalculator {
//    token估计值偏移量
    private static final double TOKENS_PER_CHAR = GlobalConstant.TOKEN_ESTIMATE_PER_CHAR;
//  常量，用来加上“role”,“content”，占的固定token数量
    private static final int MESSAGE_OVERHEAD= GlobalConstant.TOKEN_MESSAGE_OVERHEAD;
//
    /*
        *估算字符等于多少token的方法
        * @param
        * @return
        * */
    public int estimateTokenCount(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        // 字符数 × 0.7
        return (int) Math.ceil(text.length() * TOKENS_PER_CHAR);
    }

    /*
     * 计算固定开销的token数量
     * @param
     * @return token数量
     * */
    public int estimateFixedOverhead(String systemPrompt, List<Map<String, Object>> tools, Map<String,Object> schema) {
        int totalTokens =0;
        if (systemPrompt!=null) {
            totalTokens+=estimateTokenCount(systemPrompt)+MESSAGE_OVERHEAD;
        }
        if (tools != null && !tools.isEmpty()) {
            String toolsJson = JSONUtil.toJsonStr(tools);
            totalTokens += estimateTokenCount(toolsJson) + MESSAGE_OVERHEAD;
        }
        if (schema != null && !schema.isEmpty()) {
            String schemaJson = JSONUtil.toJsonStr(schema);
            totalTokens += estimateTokenCount(schemaJson) + MESSAGE_OVERHEAD;
        }
        return totalTokens;
    }
    /*
        * 计算一次消息的token数量
        * @param
        * @return token数量
        * */
    public int estimateOneCount(AgentMessage oneAgentMessage) {
        int totalTokens=0;
        if (oneAgentMessage!=null) {
            totalTokens += estimateTokenCount(oneAgentMessage.getContent()) + MESSAGE_OVERHEAD;
    }
        return totalTokens;
    }
    /*
       * 计算一组消息的token数量
       * @param
       * @return token数量
       * */
    public int estimateHistoryCount(List<AgentMessage> history) {
        int totalTokens = 0;
        if (history != null && !history.isEmpty()) {
            for (AgentMessage message : history) {
                totalTokens += estimateTokenCount(message.getContent()) + MESSAGE_OVERHEAD;
            }
        }
        return totalTokens;
    }
}
