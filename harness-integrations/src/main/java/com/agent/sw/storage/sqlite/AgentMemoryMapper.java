package com.agent.sw.storage.sqlite;

import com.agent.sw.core.model.AgentMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public  interface AgentMemoryMapper {
    //    ---------------------------上下文压缩有关的方法-----------------------------------------
    
    /*
     * 拿取这个key下的所有历史上下文
     * @param
     * @return
     * */
    List<AgentMessage> selectAllHistory(@Param("convKey") String fullKey);

    /*
        * 向这个key下添加一条上下文
        * @param
        * @return
        * */
    void insertMemory(@Param("convKey") String conversationKey,
                      @Param("role") String role,
                      @Param("content") String content);

    void deleteHistory(@Param("convKey") String conversationKey);
    
    //    ---------------------------模拟消息队列有关的方法-----------------------------------------
    void insertUserMessage(@Param("convKey") String conversationKey,
                           @Param("question") String userQuestion);

    String selectFirstUserMessage(@Param("convKey") String conversationKey);

    void deleteFirstUserMessage(@Param("convKey") String conversationKey);

    List<String> selectUserMessages(@Param("convKey") String conversationKey);

    void deleteAllUserMessages(@Param("convKey") String conversationKey);
}
