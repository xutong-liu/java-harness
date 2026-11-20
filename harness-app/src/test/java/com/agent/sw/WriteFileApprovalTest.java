package com.agent.sw;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.controller.ChatController;
import com.agent.sw.core.agent.AgentRunCoordinator;
import com.agent.sw.agent.father.ChatAssistantAgent;
import com.agent.sw.service.ChatHistoryService;
import com.agent.sw.tools.io.WriteFileTool;
import com.agent.sw.tools.terminal.ApprovalRequest;
import com.agent.sw.tools.terminal.PendingCommandRegistry;
import com.agent.sw.tools.terminal.TerminalSessionContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 仅在临时目录写入，模拟前端确认，不调用模型或 SSH。 */
class WriteFileApprovalTest {
    @TempDir Path temporary;
    private final String owner = "chat:write-test";
    private final PendingCommandRegistry approvals = new PendingCommandRegistry();
    private final WriteFileTool tool = new WriteFileTool(approvals);

    @Test
    void noSessionOrNoFrontendDoesNotCreateDirectories() {
        Path target = temporary.resolve("not-created");
        assertTrue(tool.writeExternalFile(target.toString(), "note.txt", "正文")
                .startsWith(GlobalConstant.TOOL_ERROR_PREFIX));
        try (var context = TerminalSessionContext.bind(owner)) {
            assertTrue(tool.writeExternalFile(target.toString(), "note.txt", "正文")
                    .startsWith(GlobalConstant.TOOL_ERROR_PREFIX));
        }
        assertFalse(Files.exists(target));
    }

    @Test
    void rejectionHasNoFilesystemSideEffects() {
        Path target = temporary.resolve("new-directory");
        try (var subscription = approvals.subscribe(owner, request -> {
            assertEquals("file_write", request.kind());
            assertEquals("正文", request.contentPreview());
            assertFalse(Files.exists(target));
            assertTrue(approvals.decide(owner, request.approvalId(), false));
        }); var context = TerminalSessionContext.bind(owner)) {
            assertTrue(tool.writeExternalFile(target.toString(), "note.txt", "正文")
                    .startsWith(GlobalConstant.TOOL_ERROR_PREFIX));
        }
        assertFalse(Files.exists(target));
    }

    @Test
    void eachWriteNeedsFreshApprovalAndShowsWhetherItOverwrites() throws Exception {
        Path directory = temporary.resolve("new-directory");
        List<ApprovalRequest> requests = new ArrayList<>();
        try (var subscription = approvals.subscribe(owner, request -> {
            requests.add(request);
            assertTrue(approvals.decide(owner, request.approvalId(), true));
        }); var context = TerminalSessionContext.bind(owner)) {
            assertTrue(tool.writeExternalFile(directory.toString(), "note.txt", "第一版").startsWith("写入成功"));
            assertTrue(tool.writeExternalFile(directory.toString(), "note.txt", "第二版").startsWith("写入成功"));
        }
        assertEquals(2, requests.size());
        assertNotEquals(requests.get(0).approvalId(), requests.get(1).approvalId());
        assertFalse(requests.get(0).overwrite());
        assertTrue(requests.get(1).overwrite());
        assertEquals(directory.resolve("note.txt").toRealPath().toString(), requests.get(0).targetPath());
        assertEquals("第二版", Files.readString(directory.resolve("note.txt")));
    }

    @Test
    void rejectingOverwritePreservesOriginalContent() throws Exception {
        Path file = temporary.resolve("existing.txt");
        Files.writeString(file, "原内容");
        try (var subscription = approvals.subscribe(owner, request -> {
            assertTrue(request.overwrite());
            approvals.decide(owner, request.approvalId(), false);
        }); var context = TerminalSessionContext.bind(owner)) {
            assertTrue(tool.writeExternalFile(temporary.toString(), "existing.txt", "新内容")
                    .startsWith(GlobalConstant.TOOL_ERROR_PREFIX));
        }
        assertEquals("原内容", Files.readString(file));
    }

    @Test
    void fileAppearingWhileWaitingIsNotSilentlyOverwritten() throws Exception {
        Path file = temporary.resolve("new.txt");
        try (var subscription = approvals.subscribe(owner, request -> {
            try { Files.writeString(file, "其他程序写的内容"); }
            catch (Exception e) { throw new AssertionError(e); }
            approvals.decide(owner, request.approvalId(), true);
        }); var context = TerminalSessionContext.bind(owner)) {
            assertTrue(tool.writeExternalFile(temporary.toString(), "new.txt", "模型内容")
                    .startsWith(GlobalConstant.TOOL_ERROR_PREFIX));
        }
        assertEquals("其他程序写的内容", Files.readString(file));
    }

    @Test
    void expiredApprovalCannotBeReused() {
        AtomicReference<ApprovalRequest> request = new AtomicReference<>();
        try (var subscription = approvals.subscribe(owner, request::set)) {
            assertFalse(approvals.awaitFileWriteApproval(owner, "test.txt", false, "正文", Duration.ofMillis(25)));
        }
        assertFalse(approvals.decide(owner, request.get().approvalId(), true));
    }

    @Test
    void terminalApprovalStillWorksWithUnifiedRequest() {
        try (var subscription = approvals.subscribe(owner, request -> {
            assertEquals("terminal", request.kind());
            assertEquals("rm test.txt", request.command());
            assertEquals("/root", request.workingDirectory());
            approvals.decide(owner, request.approvalId(), true);
        })) {
            assertTrue(approvals.awaitApproval(owner, "rm test.txt", "/root", Duration.ofSeconds(1)));
        }
    }

    @Test
    void genericEndpointChecksSessionAndKeepsTerminalAlias() throws Exception {
        var controller = new ChatController(mock(ChatAssistantAgent.class), mock(AgentRunCoordinator.class),
                approvals, mock(ChatHistoryService.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        ObjectMapper json = new ObjectMapper();
        try (var subscription = approvals.subscribe(owner, request -> {
            try {
                mvc.perform(post("/api/tool/approval").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new ChatController.ApprovalDecisionRequest(
                                "other-session", request.approvalId(), true)))).andExpect(status().isGone());
                mvc.perform(post("/api/tool/approval").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new ChatController.ApprovalDecisionRequest(
                                "write-test", request.approvalId(), true)))).andExpect(status().isAccepted());
                mvc.perform(post("/api/terminal/approval").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new ChatController.ApprovalDecisionRequest(
                                "write-test", request.approvalId(), true)))).andExpect(status().isGone());
            } catch (Exception e) { throw new AssertionError(e); }
        }); var context = TerminalSessionContext.bind(owner)) {
            assertTrue(tool.writeExternalFile(temporary.toString(), "confirmed.txt", "确认后写入").startsWith("写入成功"));
        }
        assertEquals("确认后写入", Files.readString(temporary.resolve("confirmed.txt")));
    }
}
