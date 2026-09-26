package com.agent.sw.infrastructure.memory;

import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.memory.MemoryStore;
import com.agent.sw.mapper.AgentMemoryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
@Slf4j
@Component
public class SqliteMemoryStore implements MemoryStore {
    @Autowired
    private AgentMemoryMapper  memoryMapper;
    /*
        * 读取指定会话的全部历史消息（只读，不删除）
        * @param 
        * @return
        * */
    @Override
    public List<AgentMessage> getMemory(String fullKey) {
        List<AgentMessage> memories = memoryMapper.selectAllHistory(fullKey);
        log.info("(读取历史)key={}, 共 {} 条", fullKey, memories.size());
        return memories;
    }
    /*
        * 把指定key的对话添加一条消息
        * @param conversationKey
        * @param msg
        * */
    @Override
    public void appendMemory(String conversationKey, AgentMessage msg) {
//    把记忆存入到对应Redis的key中
        memoryMapper.insertMemory(conversationKey, msg.getRole(), msg.getContent());
    }
    /*
     * 把压缩后的上下文替换原来的上下文
     * @param
     * @return
     * */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void replaceMemory(String conversationKey, List<AgentMessage> messages) {
        memoryMapper.deleteHistory(conversationKey);

        if (messages != null && !messages.isEmpty()) {
            for (AgentMessage msg : messages) {
                memoryMapper.insertMemory(conversationKey, msg.getRole(), msg.getContent());
            }
        }
        log.info("(替换历史)key={}, 写入 {} 条", conversationKey,
                messages == null ? 0 : messages.size());
    }
}
