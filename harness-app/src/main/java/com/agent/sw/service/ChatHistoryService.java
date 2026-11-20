package com.agent.sw.service;

import com.agent.sw.agent.father.ChatAssistantAgent;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.storage.sqlite.AgentMemoryMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/** 页面会话记录：与会被压缩的模型记忆分开，保存用户输入和最终回答。 */
@Service
public class ChatHistoryService {
    private final JdbcTemplate jdbc;
    private final AgentMemoryMapper memoryMapper;

    public ChatHistoryService(JdbcTemplate jdbc, AgentMemoryMapper memoryMapper) {
        this.jdbc = jdbc;
        this.memoryMapper = memoryMapper;
    }

    public record SessionSummary(String sessionId, String title, long messageCount,
                                 long updatedAt, boolean legacyHistory) { }
    public record StoredMessage(long id, String role, String content) { }
    public record Conversation(String sessionId, boolean legacyHistory, List<StoredMessage> messages) { }


    @Transactional
    public List<SessionSummary> listSessions() {
        // 将旧数据库里仍然保留的记忆导入一次；已经被压缩的原文无法恢复。
        List<String> oldIds = jdbc.queryForList("""
                SELECT substr(conv_key, length(?) + 1) FROM chat_memory
                WHERE substr(conv_key, 1, length(?)) = ? GROUP BY conv_key ORDER BY max(rowid)
                """, String.class, ChatAssistantAgent.MEMORY_KEY_PREFIX,
                ChatAssistantAgent.MEMORY_KEY_PREFIX, ChatAssistantAgent.MEMORY_KEY_PREFIX);
        oldIds.forEach(this::ensureSession);
        return jdbc.query("""
                SELECT s.session_id, s.title, count(t.id), s.updated_at, s.legacy_history
                FROM chat_session s LEFT JOIN chat_transcript t ON t.session_id = s.session_id
                GROUP BY s.session_id ORDER BY s.updated_at DESC, s.rowid DESC
                """, (rs, row) -> new SessionSummary(rs.getString(1), rs.getString(2),
                rs.getLong(3), rs.getLong(4), rs.getBoolean(5)));
    }

    @Transactional
    public Conversation getConversation(String sessionId) {
        if (jdbc.queryForObject("SELECT count(*) FROM chat_session WHERE session_id = ?",
                Integer.class, sessionId) == 0) {
            if (memoryMapper.selectAllHistory(ChatAssistantAgent.MEMORY_KEY_PREFIX + sessionId).isEmpty()) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "会话不存在");
            }
            ensureSession(sessionId);
        }
        boolean legacy = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT legacy_history FROM chat_session WHERE session_id = ?", Boolean.class, sessionId));
        List<StoredMessage> messages = jdbc.query("""
                SELECT id, role, content FROM chat_transcript WHERE session_id = ? ORDER BY id
                """, (rs, row) -> new StoredMessage(rs.getLong(1), rs.getString(2), rs.getString(3)), sessionId);
        return new Conversation(sessionId, legacy, messages);
    }

    @Transactional
    public void append(String sessionId, String role, String content) {
        if (content == null || content.isBlank()) return;
        ensureSession(sessionId);
        jdbc.update("INSERT INTO chat_transcript(session_id, role, content) VALUES (?, ?, ?)",
                sessionId, role, content);
        jdbc.update("""
                UPDATE chat_session SET updated_at = ?, title = CASE
                    WHEN title = '新会话' AND ? = 'user' THEN ? ELSE title END WHERE session_id = ?
                """, System.currentTimeMillis(), role, title(content), sessionId);
    }

    /** 同一事务删除页面历史、模型记忆和插话队列，防止旧记忆再次被导入。 */
    @Transactional
    public void deleteSession(String sessionId) {
        jdbc.update("DELETE FROM chat_transcript WHERE session_id = ?", sessionId);
        jdbc.update("DELETE FROM chat_session WHERE session_id = ?", sessionId);
        jdbc.update("DELETE FROM chat_memory WHERE conv_key = ?", ChatAssistantAgent.MEMORY_KEY_PREFIX + sessionId);
        jdbc.update("DELETE FROM user_message WHERE conv_key = ?", ChatAssistantAgent.USER_MESSAGES_KEY_PREFIX + sessionId);
    }

    private void ensureSession(String sessionId) {
        int created = jdbc.update("INSERT OR IGNORE INTO chat_session(session_id, title) VALUES (?, '新会话')",
                sessionId);
        if (created == 0) return;
        List<AgentMessage> old = memoryMapper.selectAllHistory(ChatAssistantAgent.MEMORY_KEY_PREFIX + sessionId);
        if (old.isEmpty()) return;
        for (AgentMessage message : old) {
            if (message.getContent() != null) {
                jdbc.update("INSERT INTO chat_transcript(session_id, role, content) VALUES (?, ?, ?)",
                        sessionId, message.getRole(), message.getContent());
            }
        }
        String title = old.stream().filter(message -> "user".equals(message.getRole()))
                .map(AgentMessage::getContent).filter(content -> content != null && !content.isBlank())
                .findFirst().map(this::title).orElse("较早的对话");
        jdbc.update("UPDATE chat_session SET title = ?, legacy_history = 1 WHERE session_id = ?", title, sessionId);
    }

    private String title(String content) {
        String value = content.replaceAll("\\s+", " ").trim();
        return value.length() > 60 ? value.substring(0, 60) + "…" : value;
    }
}
