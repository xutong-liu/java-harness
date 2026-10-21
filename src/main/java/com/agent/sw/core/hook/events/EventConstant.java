package com.agent.sw.core.hook.events;

public class EventConstant {
    private EventConstant() {
        // 工具类，禁止实例化
    }
//   智能体开始
    public static final String AGENT_START = "agent_start";
// 模型思考内容
    public static final String LLM_REASONING = "llm_reasoning";
//    智能体结束
    public static final String AGENT_END   = "agent_end";
//    错误
    public static final String ERROR       = "error";
//    循环
    public static final String ROUND_START = "round_start";
//    智能体回答响应
    public static final String LLM_RESPONSE = "llm_response";
//    开始调用工具
    public static final String TOOL_START  = "tool_start";
//    结束工具使用
    public static final String TOOL_END    = "tool_end";
//    开始压缩上下文
    public static final String COMPRESS_START = "compress_start";
//    结束压缩上下文
    public static final String COMPRESS_DONE  = "compress_done";
//    压缩时出现错误
    public static final String COMPRESS_ERROR = "compress_error";
//  流式输出返回
    public static final String LLM_TOKEN = "llm_token";
}
