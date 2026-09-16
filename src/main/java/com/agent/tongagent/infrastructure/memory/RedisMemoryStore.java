package com.agent.tongagent.infrastructure.memory;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.tongagent.core.model.AgentMessage;
import com.agent.tongagent.core.memory.MemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;



import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
@Slf4j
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
    /*
     * 把压缩后的上下文替换原来的上下文
     * @param
     * @return
     * */
    private static final DefaultRedisScript<Long> REPLACE_SCRIPT;
    static{
        REPLACE_SCRIPT = new DefaultRedisScript<>();
        REPLACE_SCRIPT.setLocation(new ClassPathResource("lua/replaceMemory.lua"));
        REPLACE_SCRIPT.setResultType(Long.class);
    }
    @Override
    public void replaceMemory(String conversationKey, List<AgentMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            stringRedisTemplate.delete(conversationKey);
            return;
        }
//        把压缩后的消息转换为字符串数组格式
        String[] args = messages.stream()
                .map(msg -> JSONUtil.toJsonStr(msg.toRequestMap()))
                .toArray(String[]::new);
        Long count  = stringRedisTemplate.execute(
                REPLACE_SCRIPT,
                Collections.singletonList(conversationKey),
                (Object[]) args
        );
        log.info("(替换历史)key={}, 写入 {} 条", conversationKey, count);
    }
}
