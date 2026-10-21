package com.agent.sw.core.hook.events;

import java.util.LinkedHashMap;
import java.util.Map;

public final class AgentEvents {
    private AgentEvents() {
    }
    /*
        * 输入若干k和v，组装成map
        * @param 若干kv
        * @return map集合
        * */
    private static Map<String,Object>map(Object... kv){
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
//   智能体的生命周期
    public static AgentEvent agentStart(String question){
        return AgentEvent.of(EventConstant.AGENT_START, map("question",question));
    }

    public static AgentEvent agentEnd(String question,String answer){
        return AgentEvent.of(EventConstant.AGENT_END, map("question",question,"answer",answer));
    }

    public static AgentEvent agentError(String errorMessage){
        return AgentEvent.of(EventConstant.ERROR, map("message",errorMessage));
    }
    
    // 模型思考内容分片
    public static AgentEvent llmReasoning(String token) {
        return AgentEvent.of(
                EventConstant.LLM_REASONING,
                map("token", token)
        );
    }
// 循环
    public static AgentEvent roundStart(int round){
        return AgentEvent.of(EventConstant.ROUND_START, map("round",round));
    }

    // 模型
    public static AgentEvent llmResponse(int round, boolean hasToolCalls, String content) {
        return AgentEvent.of(EventConstant.LLM_RESPONSE,
                map("round", round,
                        "hasToolCalls", hasToolCalls,
                        "content", content == null ? "" : content));
    }

//    工具
public static AgentEvent toolStart(String toolName, String toolCallId, String arguments) {
    return AgentEvent.of(EventConstant.TOOL_START,
            map("toolName", toolName,
                    "toolCallId", toolCallId,
                    "arguments", arguments));
}
    public static AgentEvent toolEnd(String toolName, String toolCallId, String result,
                                     boolean isError, long consumeTime) {
        return AgentEvent.of(EventConstant.TOOL_END,
                map("toolName", toolName,
                        "toolCallId", toolCallId,
                        "result", result,
                        "isError", isError,
                        "consumeTime", consumeTime));
    }

    // 压缩
    public static AgentEvent compressStart(int before, int needCompressCount) {
        return AgentEvent.of(EventConstant.COMPRESS_START,
                map("before", before, "compress", needCompressCount));
    }

    public static AgentEvent compressDone(int before, int after) {
        return AgentEvent.of(EventConstant.COMPRESS_DONE,
                map("before", before, "after", after));
    }

    public static AgentEvent compressError(String message) {
        return AgentEvent.of(EventConstant.COMPRESS_ERROR, map("message", message));
    }

//流式输出返回
    public static AgentEvent llmToken(String token) {
        return AgentEvent.of(EventConstant.LLM_TOKEN, map("token", token));
    }
}
