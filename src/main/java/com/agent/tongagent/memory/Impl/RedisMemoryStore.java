package com.agent.tongagent.memory.Impl;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.memory.MemoryStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;



import java.util.ArrayList;
import java.util.List;

@Component
public class RedisMemoryStore implements MemoryStore {
    @Autowired
    private StringRedisTemplate  stringRedisTemplate;
    /*
        * 读取指定会话的全部历史消息（只读，不删除）
        * @param 
        * @return
        * */
    @Override
    public List<AgentMessage> getMemory(String fullKey) {
        String key=fullKey;
//        拿取指定key的全部记忆
        List<String> beforeMemoriesJson = stringRedisTemplate.opsForList().range(key, 0, -1);
        List<AgentMessage> memories = new ArrayList<>();
//        遍历整个记忆数组
        if(beforeMemoriesJson!=null){
          for (String memoriesJson : beforeMemoriesJson) {
//              解析出每个记忆的角色和内容
              JSONObject entries = JSONUtil.parseObj(memoriesJson);
              AgentMessage msg = new AgentMessage(entries.getStr("role"),entries.getStr("content"));
              memories.add(msg);
          }
        }
        return memories;
    }
    /*
        * 把指定key的对话添加一条消息
        * @param conversationKey
        * @param msg
        * */
    @Override
    public void appendMemory(String conversationKey, AgentMessage msg) {
    String key=conversationKey;
//    把记忆存入到对应Redis的key中
        stringRedisTemplate.opsForList().rightPush(key,JSONUtil.toJsonStr(msg.toRequestMap()));
    }
}
