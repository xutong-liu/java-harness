package com.agent.sw.controller;

import com.agent.sw.service.ChatHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 本地工作台的历史会话列表和正文读取接口。 */
@RestController
public class ChatHistoryController {
    private final ChatHistoryService history;

    public ChatHistoryController(ChatHistoryService history) {
        this.history = history;
    }

    @GetMapping("/api/chat/sessions")
    public List<ChatHistoryService.SessionSummary> sessions() {
        return history.listSessions();
    }

    @GetMapping("/api/chat/sessions/{sessionId}")
    public ChatHistoryService.Conversation conversation(@PathVariable String sessionId) {
        return history.getConversation(sessionId);
    }
}
