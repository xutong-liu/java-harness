package com.agent.tongagent.infrastructure.memory;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class RedisUserMessages {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;
    /*
        * 把用户的消息存入redis里面
        * @param 指定key，用户消息
        * @return
        * */
    public void appendUserMessages(String conversationKey, String userQuestion){
        stringRedisTemplate.opsForList().rightPush(conversationKey, userQuestion);
    }
    /*
        * 拿取用户的消息
        * @param key
        * @return
        * */
    public String getUserMessages(String conversationKey){
        String userMessagesStr = stringRedisTemplate.opsForList().leftPop(conversationKey);
        if (userMessagesStr!=null && !userMessagesStr.isEmpty()) {
            return userMessagesStr;
        }else  {
            return null;
        }
    }
    /*
        * 把用户剩余的消息全部取出
        * @param
        * @return
        * */
    public List<String> getAllUserMessages(String conversationKey) {
        List<String> result = new ArrayList<>();
        String msg;
        while ((msg = stringRedisTemplate.opsForList().leftPop(conversationKey)) != null) {
            result.add(msg);
        }
        return result;
    }

}
