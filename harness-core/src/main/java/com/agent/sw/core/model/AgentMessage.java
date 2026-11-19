package com.agent.sw.core.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

//用于角色消息的封装
@Data
@NoArgsConstructor
public class AgentMessage {
    // 创建工具内部类
        @Data
        public static class ToolCall {
        private String id;
        private String name;
        private String arguments;
        // 序列化为 OpenAI 协议要求的请求报文结构
        public Map<String, Object> toRequestMap() {
            LinkedHashMap<String, Object> map = new LinkedHashMap<>();
            LinkedHashMap<String, Object> function = new LinkedHashMap<>();
            function.put("name", name);
            function.put("arguments", arguments);
            map.put("id", id);
            map.put("type", "function");
            map.put("function", function);
            return map;
        }
    }
    private String role;
    private String content;
    //模型需要调用的工具列表(包括id,name,arguments)
    private List<ToolCall> toolCalls;
    //记录"我这条结果是回应哪次调用"的id(模型需要调用工具时会返回一个id，这里记录的是这个id),
    // 用于后续处理工具调用结果时，根据id匹配到对应的工具调用
    private String toolCallId;
    //模型的思考内容
    private String reasoningContent;
    public AgentMessage(String role, String content) {
        this.role = role;
        this.content = content;

    }

    public AgentMessage(String role, String content, String toolCallId) {
        this.role = role;
        this.content = content;
        this.toolCallId = toolCallId;
    }

    // 序列化为 OpenAI 协议要求的请求报文结构
    public Map<String, Object> toRequestMap() {
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        map.put("role", role);
        if (content != null) {
            map.put("content", content);
        }
        if (toolCalls != null) {
            map.put("tool_calls", toolCalls.stream().map(ToolCall::toRequestMap).toList());
        }
        if (toolCallId != null) {
            map.put("tool_call_id", toolCallId);
        }
        return map;
    }
//    角色消息,便于直接调用赋值，防止赋值顺序错误
    public static AgentMessage user(String content) {
        return new AgentMessage("user",content);
    }
    public static AgentMessage system(String content) {
        return  new AgentMessage("system",content);
    }
    public static AgentMessage assistant(String content) {
        return  new AgentMessage("assistant",content);
    }
    public static AgentMessage tool(String content,String toolCallId) {
        return  new AgentMessage("tool",content,toolCallId);
    }
}
