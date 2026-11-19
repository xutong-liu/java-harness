package com.agent.sw;

import com.agent.sw.controller.ChatHistoryController;
import com.agent.sw.controller.ChatController;
import com.agent.sw.core.agent.AgentRunContext;
import com.agent.sw.core.agent.AgentRunCoordinator;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.mapper.AgentMemoryMapper;
import com.agent.sw.service.ChatAssistantService;
import com.agent.sw.service.ChatHistoryService;
import com.agent.sw.tools.terminal.PendingCommandRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.dao.DataAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.sql.DriverManager;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 使用独立的内存 SQLite，验证历史不会随模型记忆压缩丢失。 */
class ChatHistoryServiceTest {
    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;
    private AgentMemoryMapper memory;
    private ChatHistoryService history;

    @BeforeEach
    void setUp() throws Exception {
        dataSource = new SingleConnectionDataSource(DriverManager.getConnection("jdbc:sqlite::memory:"), true);
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
        memory = mock(AgentMemoryMapper.class);
        when(memory.selectAllHistory(anyString())).thenReturn(List.of());
        history = new ChatHistoryService(jdbc, memory);
        TransactionInterceptor transaction = new TransactionInterceptor();
        transaction.setTransactionManager(new DataSourceTransactionManager(dataSource));
        transaction.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        transaction.afterPropertiesSet();
        ProxyFactory factory = new ProxyFactory(history);
        factory.addAdvice(transaction);
        history = (ChatHistoryService) factory.getProxy();
    }

    @AfterEach
    void close() {
        dataSource.destroy();
    }

    @Test
    void transcriptSurvivesMemoryReplacementAndKeepsSessionsSeparate() {
        history.append("first", "user", "第一段问题");
        history.append("first", "assistant", "第一段回答");
        history.append("second", "user", "另一个会话");
        jdbc.update("INSERT INTO chat_memory VALUES (?, 1, 'system', '压缩摘要')",
                ChatAssistantService.MEMORY_KEY_PREFIX + "first");
        jdbc.update("DELETE FROM chat_memory");

        assertEquals(2, history.getConversation("first").messages().size());
        assertEquals("第一段问题", history.getConversation("first").messages().getFirst().content());
        assertEquals(1, history.getConversation("second").messages().size());
        assertEquals(2, history.listSessions().size());
    }

    @Test
    void legacyImportIsIdempotentAndDoesNotIncludeOtherBusinesses() {
        String key = ChatAssistantService.MEMORY_KEY_PREFIX + "legacy";
        jdbc.update("INSERT INTO chat_memory VALUES (?, 1, 'user', '旧问题')", key);
        jdbc.update("INSERT INTO chat_memory VALUES ('agent:other:session:x', 1, 'user', '其他业务')");
        when(memory.selectAllHistory(key)).thenReturn(List.of(AgentMessage.user("旧问题"), AgentMessage.assistant("旧回答")));

        assertEquals(1, history.listSessions().size());
        assertEquals(1, history.listSessions().size());
        assertTrue(history.getConversation("legacy").legacyHistory());
        history.append("legacy", "user", "继续对话");
        assertEquals(3, history.getConversation("legacy").messages().size());
    }

    @Test
    void unknownSessionReturnsNotFound() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> history.getConversation("missing"));
        assertEquals(404, error.getStatusCode().value());
    }

    @Test
    void endpointsReturnSessionListAndOrderedMessages() throws Exception {
        history.append("web-test", "user", "你好");
        history.append("web-test", "assistant", "你好，有什么可以帮你？");
        var mvc = MockMvcBuilders.standaloneSetup(new ChatHistoryController(history)).build();
        mvc.perform(get("/api/chat/sessions")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sessionId").value("web-test"))
                .andExpect(jsonPath("$[0].messageCount").value(2));
        mvc.perform(get("/api/chat/sessions/web-test")).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[1].role").value("assistant"));
    }

    @Test
    void deleteClearsFourTablesWithoutTouchingOtherSessionsOrBusinesses() {
        history.append("first", "user", "要删除的会话");
        history.append("second", "user", "保留的会话");
        String memoryKey = ChatAssistantService.MEMORY_KEY_PREFIX + "first";
        String queueKey = ChatAssistantService.USER_MESSAGES_KEY_PREFIX + "first";
        jdbc.update("INSERT INTO chat_memory VALUES (?, 1, 'user', '旧记忆')", memoryKey);
        jdbc.update("INSERT INTO user_message VALUES (?, 1, '待处理消息')", queueKey);
        jdbc.update("INSERT INTO chat_memory VALUES ('agent:other:session:first', 1, 'user', '其他业务')");

        history.deleteSession("first");
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM chat_transcript WHERE session_id = 'first'", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM chat_memory WHERE conv_key = ?", Integer.class, memoryKey));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM user_message WHERE conv_key = ?", Integer.class, queueKey));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM chat_memory WHERE conv_key = 'agent:other:session:first'", Integer.class));
        assertEquals(List.of("second"), history.listSessions().stream().map(ChatHistoryService.SessionSummary::sessionId).toList());
        assertEquals(1, history.listSessions().size()); // 再次刷新也不会从旧记忆导回。
    }

    @Test
    void deletionRollsBackAllChangesIfOneTableFails() {
        history.append("first", "user", "不能只删一半");
        jdbc.execute("CREATE TRIGGER reject_delete BEFORE DELETE ON chat_session BEGIN SELECT RAISE(ABORT, 'blocked'); END");
        assertThrows(DataAccessException.class, () -> history.deleteSession("first"));
        assertEquals(1, history.getConversation("first").messages().size());
    }

    @Test
    void deleteEndpointIsIdempotentAndHistoryReturnsNotFoundAfterwards() throws Exception {
        history.append("web-test", "user", "删除接口测试");
        ChatController controller = new ChatController(mock(ChatAssistantService.class),
                mock(AgentRunCoordinator.class), mock(PendingCommandRegistry.class), history);
        var mvc = MockMvcBuilders.standaloneSetup(controller, new ChatHistoryController(history)).build();
        mvc.perform(delete("/api/chat/sessions/web-test")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/chat/sessions/web-test")).andExpect(status().isNoContent());
        mvc.perform(get("/api/chat/sessions/web-test")).andExpect(status().isNotFound());
        mvc.perform(get("/api/chat/sessions")).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void runningSessionCannotBeDeleted() throws Exception {
        ChatAssistantService business = mock(ChatAssistantService.class);
        AgentRunCoordinator coordinator = mock(AgentRunCoordinator.class);
        PendingCommandRegistry approvals = mock(PendingCommandRegistry.class);
        ChatHistoryService archive = mock(ChatHistoryService.class);
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch saved = new CountDownLatch(1);
        when(approvals.subscribe(anyString(), any())).thenReturn(() -> { });
        when(coordinator.drainPending(any(), anyString())).thenReturn(List.of());
        when(business.run(anyString(), any(AgentRunContext.class))).thenAnswer(invocation -> {
            entered.countDown();
            release.await(5, TimeUnit.SECONDS);
            return "完成";
        });
        doAnswer(invocation -> { saved.countDown(); return null; }).when(archive).append("running", "assistant", "完成");
        ChatController controller = new ChatController(business, coordinator, approvals, archive);
        controller.stream(new ChatController.ChatRequest("running", "测试问题", null));
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            var error = assertThrows(ResponseStatusException.class, () -> controller.deleteSession("running"));
            assertEquals(409, error.getStatusCode().value());
            verify(archive, never()).deleteSession(anyString());
        } finally {
            release.countDown();
        }
        assertTrue(saved.await(5, TimeUnit.SECONDS));
    }
}
