package com.agent.sw.tools.terminal;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.LinkedHashMap;
import java.util.Map;
import java.time.Duration;

@Component
@Slf4j
public class TerminalTool {
    // 命令在 SSH 虚拟机中运行；本机 workspace 不作为终端边界。
    @Value("${agent.terminal.enabled:false}")
    private boolean enabled;

    @Value("${agent.terminal.default-timeout-seconds:30}")
    private int defaultTimeoutSeconds;

    @Value("${agent.terminal.max-timeout-seconds:120}")
    private int maxTimeoutSeconds;

    // 命令输出字节上限，防止一次执行占用过多内存。
    @Value("${agent.terminal.max-output-bytes:1048576}")
    private long maxOutputBytes;

    private final TerminalOutputStore outputStore;
    private final SshTerminalExecutor sshTerminalExecutor;
    private final PendingCommandRegistry pendingCommandRegistry;

    public TerminalTool(TerminalOutputStore outputStore,
                        SshTerminalExecutor sshTerminalExecutor,
                        PendingCommandRegistry pendingCommandRegistry) {
        this.outputStore = outputStore;
        this.sshTerminalExecutor = sshTerminalExecutor;
        this.pendingCommandRegistry = pendingCommandRegistry;
    }

    @AgentTool(
            toolName = "terminal",
            description = """
                    在配置的 Linux SSH 虚拟机内执行 Bash 命令，等待结束后返回退出码、
                    虚拟机真实工作目录和首段输出。命令可访问虚拟机内的任意路径；
                    directory 是虚拟机路径，不是本机工作区路径；未指定时使用 SSH 登录用户的当前目录。
                    不用于交互式程序、后台任务或长期运行的服务。
                    hasMore=true 时，可以将 runId、nextCursor 原样传给
                    readTerminalOutput 继续读取，不要为了读取日志而重新执行命令。
                    hasMore=false 表示可用输出已读完。
                    outputTruncated=true 表示触及捕获上限，整份命令输出未完整保留。
                    失败命令的错误输出也可能需要分批读取。
                    """,
            biz = "default",
            model = ExecutionMode.SEQUENTIAL,
            permission = PermissionDecision.ALLOW
    )
    public String terminal(
            @ToolParam(name = "command", value = "Linux Bash 命令，例如 ls -la")
            String command,
            @ToolParam(name = "directory", value = "虚拟机内的目录路径；不指定时使用登录用户默认目录", required = false)
            String directory,
            @ToolParam(name = "timeoutSeconds", value = "超时秒数", required = false)
            Integer timeoutSeconds
    ) {
        if (!enabled) {
            return GlobalConstant.TOOL_ERROR_PREFIX + "终端工具尚未启用，命令未执行";
        }
        if (command == null || command.isBlank()) {
            return GlobalConstant.TOOL_ERROR_PREFIX + "command 不能为空";
        }

        int seconds = timeoutSeconds == null ? defaultTimeoutSeconds : timeoutSeconds;

        if (seconds <= 0 || seconds > maxTimeoutSeconds) {
            return GlobalConstant.TOOL_ERROR_PREFIX
                    + "timeoutSeconds 必须在 1 到 " + maxTimeoutSeconds + " 之间";
        }
        if (maxOutputBytes <= 0) {
            return GlobalConstant.TOOL_ERROR_PREFIX + "终端输出上限配置必须大于 0";
        }

        try {
            // 会话标识只用于隔离不同对话的分页输出，不作为 SSH 登录信息。
            String owner = TerminalSessionContext.requireSessionKey();
            if (new CommandRiskPolicy().requiresConfirmation(command)) {
                String realDirectory = sshTerminalExecutor.resolveWorkingDirectory(directory);
                boolean approved = pendingCommandRegistry.awaitApproval(
                        owner, command, realDirectory, Duration.ofMinutes(2));
                if (!approved) {
                    return GlobalConstant.TOOL_ERROR_PREFIX
                            + "命令被拒绝、确认超时或没有前端监听，命令未执行";
                }
                directory = realDirectory;
            }
            SshTerminalExecutor.Result execution = sshTerminalExecutor.execute(
                    command, directory, seconds, maxOutputBytes);
            boolean succeeded = !execution.timedOut() && !execution.outputLimitExceeded()
                    && execution.exitCode() == 0;

            String status = execution.timedOut() ? "timed_out"
                    : execution.outputLimitExceeded() ? "output_limit"
                    : succeeded ? "completed" : "failed";

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("commandSucceeded", succeeded);
            metadata.put("status", status);
            metadata.put("exitCode", execution.exitCode());
            metadata.put("timedOut", execution.timedOut());
            metadata.put("outputLimitExceeded", execution.outputLimitExceeded());
            metadata.put("outputTruncated", execution.outputLimitExceeded());
            metadata.put("workingDirectory", execution.workingDirectory());
            metadata.put("finalWorkingDirectory", execution.finalWorkingDirectory());
            metadata.put("executionHost", "ssh:" + sshTerminalExecutor.targetHost());
            metadata.put("stream", "stdout+stderr");

            return outputStore.firstPage(owner, execution.output(), metadata);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return GlobalConstant.TOOL_ERROR_PREFIX + "SSH 终端执行被中断";
        } catch (Exception e) {
            log.error("SSH 终端执行或结果处理失败", e);
            return GlobalConstant.TOOL_ERROR_PREFIX + "SSH 终端执行失败：" + e.getMessage();
        }
    }

    @AgentTool(
            toolName = "readTerminalOutput",
            description = """
                    读取 terminal 已执行命令的后续输出，不会重新执行命令。
                    runId 使用 terminal 返回的标识；cursor 原样使用上一页的 nextCursor。
                    不要自行计算 cursor，不要填写 sessionId。
                    hasMore=true 时按需继续读取；false 时停止。
                    只允许读取当前会话的输出，过期的输出无法继续读取。
                    每页保留原命令的执行状态；读取日志不能修正命令失败。
                    """,
            biz = "default",
            model = ExecutionMode.SEQUENTIAL,
            permission = PermissionDecision.ALLOW
    )
    public String readTerminalOutput(
            @ToolParam(name = "runId", value = "terminal 返回的 runId")
            String runId,
            @ToolParam(name = "cursor", value = "上一页返回的 nextCursor，原样传回")
            Integer cursor
    ) {
        try {
            return outputStore.readPage(
                    TerminalSessionContext.requireSessionKey(), runId, cursor
            );
        } catch (Exception e) {
            return GlobalConstant.TOOL_ERROR_PREFIX + e.getMessage();
        }
    }

}
