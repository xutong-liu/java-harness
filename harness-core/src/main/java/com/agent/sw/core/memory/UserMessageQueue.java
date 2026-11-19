package com.agent.sw.core.memory;

import java.util.List;

public interface UserMessageQueue {

    // 追加一条消息。
    void appendUserMessages(String conversationKey, String question);

    // 取出并删除全部待处理消息；没有则返回空列表。
    List<String> getAllUserMessages(String conversationKey);
}