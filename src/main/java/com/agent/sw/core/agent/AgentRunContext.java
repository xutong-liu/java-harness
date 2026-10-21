package com.agent.sw.core.agent;

import com.agent.sw.core.hook.events.AgentEvent;

import java.util.function.Consumer;

/**
 * 本次运行的可选信息，由接入应用提供。
 *
 * @param conversationId 会话标识；没有时不使用会话记忆和插话队列
 * @param sink 事件接收器；没有时忽略过程事件
 */
public record AgentRunContext(
        String conversationId,
        Consumer<AgentEvent> sink
) {
}