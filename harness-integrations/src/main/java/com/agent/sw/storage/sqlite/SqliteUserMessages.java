package com.agent.sw.storage.sqlite;


import com.agent.sw.core.memory.UserMessageQueue;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;

@Component
public class SqliteUserMessages implements UserMessageQueue {
    @Autowired
    private AgentMemoryMapper memoryMapper;
    /*
        * 把用户的消息存入
        * @param 指定key，用户消息
        * @return
        * */
    public void appendUserMessages(String conversationKey, String userQuestion){
        memoryMapper.insertUserMessage(conversationKey, userQuestion);
    }
    /*
        * 拿取用户的消息
        * @param key
        * @return
        * */
    @Transactional(rollbackFor = Exception.class)
    public String getUserMessages(String conversationKey){
        String question = memoryMapper.selectFirstUserMessage(conversationKey);
        if (question == null) {
            return null;
        }
        memoryMapper.deleteFirstUserMessage(conversationKey);
        return question;
    }
    /*
        * 把用户剩余的消息全部取出
        * @param
        * @return
        * */
    @Transactional(rollbackFor = Exception.class)
    public List<String> getAllUserMessages(String conversationKey) {
        List<String> rows = memoryMapper.selectUserMessages(conversationKey);
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        memoryMapper.deleteAllUserMessages(conversationKey);
        return rows;
    }
}
