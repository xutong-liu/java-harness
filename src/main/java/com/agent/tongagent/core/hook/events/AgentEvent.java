package com.agent.tongagent.core.hook.events;
import java.util.Map;

public record AgentEvent(
        // 是什么事件
        String type,
        // 谁的事件
        String sessionId,
        // 事件的详细内容
        Map<String, Object> payload,
        // 什么时候发生的
        long timestamp
){
    public static AgentEvent of(String type, Map<String, Object> payload) {
        return new AgentEvent(type, null, payload, System.currentTimeMillis());
    }

    public AgentEvent withSessionId(String sessionId) {
        if (sessionId == null || this.sessionId != null) return this;
        return new AgentEvent(type, sessionId, payload, timestamp);
    }

    public Object get(String key) {
        return payload == null ? null : payload.get(key);
    }
}

