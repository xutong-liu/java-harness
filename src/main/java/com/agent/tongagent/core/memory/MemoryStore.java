package com.agent.tongagent.core.memory;

import com.agent.tongagent.core.model.AgentMessage;

import java.util.List;

public interface MemoryStore {
    /*
        * 把指定key的对话拿出来
        * @param conversationKey
        * @return
        * */
    List<AgentMessage> getMemory(String fullKey);
    /*
        * 把指定key的对话添加一条消息
        * @param conversationKey
        * @param msg
        * */
    void appendMemory(String conversationKey, AgentMessage msg);
    /*
        * 把压缩后的上下文替换原来的上下文
        * @param
        * @return
        * */
    void replaceMemory(String conversationKey, List<AgentMessage> messages);
}
