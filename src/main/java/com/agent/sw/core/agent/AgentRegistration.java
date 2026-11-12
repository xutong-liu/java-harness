package com.agent.sw.core.agent;

/**
 * 一条子 Agent 注册信息。
 *
 * @author 刘旭彤
 * @since 2026-11-12
 */
public record  AgentRegistration(
        String name,
        String description,
        AbstractAgentService agent
) {

}
