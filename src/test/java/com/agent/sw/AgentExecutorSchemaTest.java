package com.agent.sw;

import cn.hutool.json.JSONUtil;
import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.agent.AgentExecutor;
import com.agent.sw.core.hook.events.ToolExecResult;
import com.agent.sw.core.llm.LlmClient;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.model.AgentRunResult;
import com.agent.sw.core.tool.ToolBatchExecutor;
import com.agent.sw.core.tool.ToolScanner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.extension.TestWatcher;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AgentExecutorSchemaTest {

    private static final String BIZ = "schema-test";
    private static final String FORMATTED = "{\"summary\":\"处理完成\"}";

    private static final Map<String, Object> SCHEMA = Map.of(
            "type", "json_schema",
            "json_schema", Map.of(
                    "name", "test_result",
                    "strict", true,
                    "schema", Map.of(
                            "type", "object",
                            "properties", Map.of("summary", Map.of("type", "string")),
                            "required", List.of("summary"),
                            "additionalProperties", false
                    )
            )
    );

    @Mock
    private LlmClient llmClient;
    @Mock
    private ToolBatchExecutor toolBatchExecutor;
    @Mock
    private ToolScanner toolScanner;
    @InjectMocks
    private AgentExecutor agentExecutor;

    // 必须在每次请求发生时复制消息列表，避免被后续追加操作影响。
    private final List<List<AgentMessage>> sentMessages = new ArrayList<>();

    @BeforeEach
    void printTestName(TestInfo testInfo) {
        System.out.println();
        System.out.println("==================================================");
        System.out.println("测试用例：" + testInfo.getDisplayName());
        System.out.println("说明：模型和工具使用 Mock，下面展示的是内核实际接收、传递和返回的数据。");
    }

    @RegisterExtension
    final TestWatcher testReporter = new TestWatcher() {
        @Override
        public void testSuccessful(ExtensionContext context) {
            System.out.println("[通过] " + context.getDisplayName());
        }

        @Override
        public void testFailed(ExtensionContext context, Throwable cause) {
            System.out.println("[失败] " + context.getDisplayName());
            System.out.println("失败原因：" + cause);
        }
    };

    @Test
    @DisplayName("无 Schema、无工具调用：直接返回模型回答")
    void noSchemaAndNoToolsReturnsText() {
        respondWith(AgentMessage.assistant("你好"));

        AgentRunResult result = run(null);

        printResult(result, "你好", false, 1, 0);
        assertPlain(result, "你好");
        assertEquals(1, sentMessages.size());
        verifyNoInteractions(toolBatchExecutor, toolScanner);
    }

    @Test
    @DisplayName("无 Schema、工具成功：仍然返回普通模型回答")
    void noSchemaAndSuccessfulToolReturnsText() {
        AgentMessage.ToolCall call = call("call-1", "toolA", "{}");
        allowTools("toolA");
        respondWith(toolReply(call), AgentMessage.assistant("查询完成"));
        when(toolBatchExecutor.execute(eq(List.of(call)), any()))
                .thenReturn(List.of(new ToolExecResult(call, "工具数据", 1L)));

        AgentRunResult result = run(null);

        printResult(result, "查询完成", false, 2, 0);
        assertPlain(result, "查询完成");
        assertToolMessage(1, "call-1", "工具数据");
        verify(llmClient, times(2))
                .chatWithStreamTool(anyList(), anyList(), any(), eq(true));
    }

    @Test
    @DisplayName("有 Schema、无工具调用：当前实现仍会执行格式化")
    void schemaWithoutToolCallsStillFormats() {
        respondWith(AgentMessage.assistant("普通总结"));
        when(llmClient.chatWithFormat(anyList(), eq(SCHEMA)))
                .thenReturn(FORMATTED);

        AgentRunResult result = run(SCHEMA);

        printResult(result, FORMATTED, true, 1, 1);
        assertTrue(result.schemaFormatted());
        assertEquals(FORMATTED, result.content());
        verify(llmClient).chatWithFormat(anyList(), eq(SCHEMA));
        verifyNoInteractions(toolBatchExecutor, toolScanner);
    }

    @Test
    @DisplayName("有 Schema、两个工具全部成功：执行格式化")
    void allToolsSucceedFormats() {
        AgentMessage.ToolCall a = call("call-a", "toolA", "{}");
        AgentMessage.ToolCall b = call("call-b", "toolB", "{}");
        allowTools("toolA", "toolB");
        respondWith(toolReply(a, b), AgentMessage.assistant("两个工具均完成"));
        when(toolBatchExecutor.execute(eq(List.of(a, b)), any()))
                .thenReturn(List.of(
                        new ToolExecResult(a, "A 的数据", 1L),
                        new ToolExecResult(b, "B 的数据", 2L)
                ));
        when(llmClient.chatWithFormat(anyList(), eq(SCHEMA)))
                .thenReturn(FORMATTED);

        AgentRunResult result = run(SCHEMA);

        printResult(result, FORMATTED, true, 2, 1);
        assertTrue(result.schemaFormatted());
        assertEquals(FORMATTED, result.content());
        assertToolMessage(1, "call-a", "A 的数据");
        assertToolMessage(1, "call-b", "B 的数据");
        verify(llmClient).chatWithFormat(anyList(), eq(SCHEMA));
        verify(llmClient, times(2))
                .chatWithStreamTool(anyList(), anyList(), any(), eq(false));
    }

    @Test
    @DisplayName("有 Schema、一个成功一个失败：错误交回模型，跳过格式化")
    void oneToolFailsSkipsFormatting() {
        AgentMessage.ToolCall a = call("call-a", "toolA", "{}");
        AgentMessage.ToolCall b = call("call-b", "toolB", "{}");
        String error = GlobalConstant.TOOL_ERROR_PREFIX + "B 执行失败";
        allowTools("toolA", "toolB");
        respondWith(toolReply(a, b), AgentMessage.assistant("B 失败，无法完成"));
        when(toolBatchExecutor.execute(eq(List.of(a, b)), any()))
                .thenReturn(List.of(
                        new ToolExecResult(a, "A 成功", 1L),
                        new ToolExecResult(b, error, 2L)
                ));

        AgentRunResult result = run(SCHEMA);

        printResult(result, "B 失败，无法完成", false, 2, 0);
        assertPlain(result, "B 失败，无法完成");
        assertToolMessage(1, "call-a", "A 成功");
        assertToolMessage(1, "call-b", error);
    }

    @Test
    @DisplayName("有 Schema、工具返回权限拒绝：错误交回模型，跳过格式化")
    void deniedToolResultSkipsFormatting() {
        AgentMessage.ToolCall call = call("call-1", "toolA", "{}");
        String error = GlobalConstant.TOOL_ERROR_PREFIX + "没有执行权限，工具未执行";
        allowTools("toolA");
        respondWith(toolReply(call), AgentMessage.assistant("没有权限，无法查询"));
        when(toolBatchExecutor.execute(eq(List.of(call)), any()))
                .thenReturn(List.of(new ToolExecResult(call, error, 0L)));

        AgentRunResult result = run(SCHEMA);

        printResult(result, "没有权限，无法查询", false, 2, 0);
        assertPlain(result, "没有权限，无法查询");
        assertToolMessage(1, "call-1", error);
    }

    @Test
    @DisplayName("有 Schema、失败后重试成功：按当前累计规则仍跳过格式化")
    void retrySuccessStillSkipsFormatting() {
        AgentMessage.ToolCall first = call("call-1", "toolA", "{\"value\":\"wrong\"}");
        AgentMessage.ToolCall retry = call("call-2", "toolA", "{\"value\":\"fixed\"}");
        String error = GlobalConstant.TOOL_ERROR_PREFIX + "参数错误";
        allowTools("toolA");
        respondWith(
                toolReply(first),
                toolReply(retry),
                AgentMessage.assistant("已修正参数并执行成功")
        );
        when(toolBatchExecutor.execute(eq(List.of(first)), any()))
                .thenReturn(List.of(new ToolExecResult(first, error, 1L)));
        when(toolBatchExecutor.execute(eq(List.of(retry)), any()))
                .thenReturn(List.of(new ToolExecResult(retry, "执行成功", 1L)));

        AgentRunResult result = run(SCHEMA);

        printResult(result, "已修正参数并执行成功", false, 3, 0);
        assertPlain(result, "已修正参数并执行成功");
        assertEquals(3, sentMessages.size());
        assertToolMessage(1, "call-1", error);
        assertToolMessage(2, "call-2", "执行成功");
        verify(toolBatchExecutor).execute(eq(List.of(first)), any());
        verify(toolBatchExecutor).execute(eq(List.of(retry)), any());
    }

    @Test
    @DisplayName("有 Schema、存在非法工具：整批跳过，每个调用补齐错误结果")
    void unknownToolSkipsWholeBatchAndFormatting() {
        AgentMessage.ToolCall valid = call("call-valid", "toolA", "{}");
        AgentMessage.ToolCall unknown = call("call-unknown", "nonexistentTool", "{}");
        allowTools("toolA");
        respondWith(
                toolReply(valid, unknown),
                AgentMessage.assistant("请求的工具不存在，无法完成")
        );

        AgentRunResult result = run(SCHEMA);

        printResult(result, "请求的工具不存在，无法完成", false, 2, 0);
        assertPlain(result, "请求的工具不存在，无法完成");
        verifyNoInteractions(toolBatchExecutor);

        List<AgentMessage> toolMessages = sentMessages.get(1).stream()
                .filter(message -> "tool".equals(message.getRole()))
                .toList();

        assertEquals(2, toolMessages.size());
        assertTrue(toolMessages.stream().allMatch(message ->
                message.getContent().startsWith(GlobalConstant.TOOL_ERROR_PREFIX)));
        assertTrue(toolMessages.stream().anyMatch(message ->
                "call-valid".equals(message.getToolCallId())));
        assertTrue(toolMessages.stream().anyMatch(message ->
                "call-unknown".equals(message.getToolCallId())
                        && message.getContent().contains("nonexistentTool")));
    }

    private AgentRunResult run(Map<String, Object> schema) {
        return agentExecutor.run(
                BIZ,
                "你是测试智能体，请根据工具结果如实回答。",
                "执行测试任务",
                List.of(toolDefinition("toolA"), toolDefinition("toolB")),
                schema,
                List.of(),
                event -> {},
                List::of
        );
    }

    private void allowTools(String... names) {
        when(toolScanner.getToolNamesByBiz(BIZ)).thenReturn(List.of(names));
    }

    private void respondWith(AgentMessage... responses) {
        AtomicInteger index = new AtomicInteger();

        when(llmClient.chatWithStreamTool(
                anyList(), anyList(), any(), anyBoolean()
        )).thenAnswer(invocation -> {
            List<AgentMessage> messages = invocation.getArgument(0);
            sentMessages.add(new ArrayList<>(messages));

            int current = index.getAndIncrement();
            assertTrue(current < responses.length, "产生了预期之外的模型请求");
            System.out.println("\n第 " + (current + 1) + " 次流式模型请求收到的消息：");
            for (AgentMessage message : messages) {
                System.out.println(JSONUtil.toJsonStr(message.toRequestMap()));
            }
            System.out.println("本次预设的模拟模型响应："
                    + JSONUtil.toJsonStr(responses[current].toRequestMap()));
            return responses[current];
        });
    }

    private void printResult(
            AgentRunResult result,
            String expectedContent,
            boolean expectedFormatted,
            int expectedStreamCalls,
            int expectedFormatCalls) {

        long actualFormatCalls = mockingDetails(llmClient).getInvocations().stream()
                .filter(invocation -> "chatWithFormat".equals(invocation.getMethod().getName()))
                .count();

        System.out.println("\n----- 最终结果对照 -----");
        System.out.println("返回内容：预期=" + expectedContent + " | 实际=" + result.content());
        System.out.println("Schema 格式化标记：预期=" + expectedFormatted
                + " | 实际=" + result.schemaFormatted());
        System.out.println("流式模型请求次数：预期=" + expectedStreamCalls
                + " | 实际=" + sentMessages.size());
        System.out.println("Schema 格式化请求次数：预期=" + expectedFormatCalls
                + " | 实际=" + actualFormatCalls);
        System.out.println("模型总请求次数（流式 + 格式化）：预期="
                + (expectedStreamCalls + expectedFormatCalls)
                + " | 实际=" + (sentMessages.size() + actualFormatCalls));
    }

    private void assertPlain(AgentRunResult result, String expected) {
        assertFalse(result.schemaFormatted());
        assertEquals(expected, result.content());
        verify(llmClient, never()).chatWithFormat(anyList(), any());
    }

    private void assertToolMessage(int requestIndex, String callId, String text) {
        assertTrue(sentMessages.get(requestIndex).stream().anyMatch(message ->
                "tool".equals(message.getRole())
                        && callId.equals(message.getToolCallId())
                        && text.equals(message.getContent())
        ), "下一次模型请求没有收到对应的工具结果：" + callId);
    }

    private static AgentMessage.ToolCall call(String id, String name, String args) {
        AgentMessage.ToolCall call = new AgentMessage.ToolCall();
        call.setId(id);
        call.setName(name);
        call.setArguments(args);
        return call;
    }

    private static AgentMessage toolReply(AgentMessage.ToolCall... calls) {
        AgentMessage message = AgentMessage.assistant("");
        message.setToolCalls(List.of(calls));
        return message;
    }

    private static Map<String, Object> toolDefinition(String name) {
        return Map.of(
                "type", "function",
                "function", Map.of(
                        "name", name,
                        "description", "测试工具",
                        "parameters", Map.of("type", "object", "properties", Map.of())
                )
        );
    }
}
