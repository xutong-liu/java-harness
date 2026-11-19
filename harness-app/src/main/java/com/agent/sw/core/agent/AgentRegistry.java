package com.agent.sw.core.agent;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;


/**
 * 用于多agent的注册
 *
 * @author 刘旭彤
 * @since 2026-11-12
 */

@Component
public class AgentRegistry {

    /**
     * key：子 Agent 名称
     * value：子 Agent 的信息和运行对象
     */

    private final Map<String,AgentRegistration> agents = new LinkedHashMap<>();

    /*
        * 注册一个可被主 Agent 委派的子 Agent。
        * @param name        子 Agent 的唯一名称
        * @param description 子 Agent 的职责描述
        * @param agent       实际运行的 Agent 对象
        *
        * */
    public void register(
            String name,
            String description,
            AbstractAgentService agent
    ){
        if (name == null || name.isBlank()){
            throw new IllegalArgumentException("Agent 名称不能为空");
        }

        if (description == null || description.isBlank()){
            throw new IllegalArgumentException("Agent 职责描述不能为空");
        }

        if(agent == null){
            throw new IllegalArgumentException("Agent 对象不能为空");
        }

        if(agents.containsKey(name)){
            throw new IllegalStateException(
                    "Agent 名称重复：" + name
            );
        }

        AgentRegistration registration =
                new AgentRegistration(name, description, agent);

        agents.put(name, registration);
    }

    /*
        * 根据名字来查找子agent
        * @param  子 Agent 名称
        * @return 注册信息；不存在时返回 null
        * */
    public AgentRegistration get(String name){
        return agents.get(name);
    }

    /*
        *
        * 获取注册信息的快照。
        * 返回一个不允许被修改的map集合
        * */
    public Map<String, AgentRegistration> getAll() {
        return Collections.unmodifiableMap(
                new LinkedHashMap<>(agents)
        );
    }
}
