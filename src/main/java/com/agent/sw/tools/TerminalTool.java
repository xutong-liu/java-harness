package com.agent.sw.tools;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Component
@Slf4j
public class TerminalTool {

    @Value("${agent.workspace:${user.dir}}")
    private String workspace;

    // 此示例仍是宿主机执行，尚未实现 Windows 沙盒，默认关闭。
    @Value("${agent.terminal.enabled:false}")
    private boolean enabled;

    @Value("${agent.terminal.shell:C:/Windows/System32/cmd.exe}")
    private String shell;

    @Value("${agent.terminal.default-timeout-seconds:30}")
    private int defaultTimeoutSeconds;

    @Value("${agent.terminal.max-timeout-seconds:120}")
    private int maxTimeoutSeconds;

    // 原始日志软上限，执行期间每 100ms 检查一次。
    @Value("${agent.terminal.max-output-bytes:1048576}")
    private long maxOutputBytes;

    // 结束后最多捕获多少字符，限制每份内存快照的大小。
    @Value("${agent.terminal.max-captured-chars:1048576}")
    private int maxCapturedChars;

    @Value("${agent.terminal.charset:GBK}")
    private String outputCharset;


    private final com.agent.sw.tools.TerminalOutputStore outputStore;

    public TerminalTool(com.agent.sw.tools.TerminalOutputStore outputStore) {
        this.outputStore = outputStore;
    }

    @AgentTool(
            toolName = "terminal",
            description = """
                    执行 Windows CMD 命令，等待结束后返回退出码和首段输出。
                    directory 为工作区内的相对目录；未指定时使用工作区根目录。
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
            @ToolParam(name = "command", value = "Windows CMD 命令，例如 dir")
            String command,
            @ToolParam(name = "directory", value = "工作区内的相对目录", required = false)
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
        if (maxOutputBytes <= 0 || maxCapturedChars <= 0) {
            return GlobalConstant.TOOL_ERROR_PREFIX + "终端输出上限配置必须大于 0";
        }

        Process process = null;
        Path outputFile = null;

        try {
            // 会话来自后端运行上下文，不允许模型填写 sessionId。
            String owner = com.agent.sw.tools.TerminalSessionContext.requireSessionKey();
            Charset charset = Charset.forName(outputCharset);

            Path root = Path.of(workspace).toAbsolutePath().normalize();
            Files.createDirectories(root);
            root = root.toRealPath();

            //工作区路径
            Path workingDirectory = root;

            if (directory != null && !directory.isBlank()) {
                Path relative = Path.of(directory);
                if (relative.isAbsolute()) {
                    return GlobalConstant.TOOL_ERROR_PREFIX
                            + "directory 请传工作区内的相对目录";
                }
                workingDirectory = root.resolve(relative).normalize().toRealPath();
            }

            if (!Files.isDirectory(workingDirectory) || !workingDirectory.startsWith(root)) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "工作目录必须位于工作区内";
            }

            //生成日志文件，用于记录每次终端执行后的结果数据
            outputFile = Files.createTempFile("agent-terminal-", ".log");

            //组装终端命令
            ProcessBuilder builder = new ProcessBuilder(shell, "/d", "/c", command);

            // 指定工作目录
            builder.directory(workingDirectory.toFile());

            //redirectErrorStream(true) 会把 stderr 合并进 stdout，然后 redirectOutput(...) 再把合并后的内容写入日志文件。
            builder.redirectErrorStream(true);
            builder.redirectOutput(outputFile.toFile());

            //启动命令进程
            process = builder.start();
            process.getOutputStream().close();

            //等待命令结束，并检查超时和输出大小
            long startedAt = System.nanoTime();
            boolean timedOut = false;
            boolean outputLimitExceeded = false;



            while (true) {
                boolean exited = process.waitFor(100, TimeUnit.MILLISECONDS);


                if (Files.size(outputFile) > maxOutputBytes) {
                    outputLimitExceeded = true;
                    break;
                }
                if (exited) {
                    break;
                }
                if (System.nanoTime() - startedAt >= TimeUnit.SECONDS.toNanos(seconds)) {
                    timedOut = true;
                    break;
                }
            }


            if (timedOut || outputLimitExceeded) {
                stopProcessTree(process);
                process.waitFor(2, TimeUnit.SECONDS);
            }


            CapturedOutput captured = readOutput(outputFile, charset);
            Integer exitCode = process.isAlive() ? null : process.exitValue();
            boolean succeeded = !timedOut && !outputLimitExceeded
                    && Integer.valueOf(0).equals(exitCode);

            String status = timedOut ? "timed_out"
                    : outputLimitExceeded ? "output_limit"
                    : exitCode == null ? "termination_pending"
                    : succeeded ? "completed" : "failed";

            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("commandSucceeded", succeeded);
            metadata.put("status", status);
            metadata.put("exitCode", exitCode);
            metadata.put("timedOut", timedOut);
            metadata.put("outputLimitExceeded", outputLimitExceeded);
            metadata.put("outputTruncated", captured.truncated() || outputLimitExceeded);
            metadata.put("stream", "stdout+stderr");

            // 缓存的是捕获范围内的完整文本；只把第一页返回给模型。
            return outputStore.firstPage(owner, captured.text(), metadata);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return GlobalConstant.TOOL_ERROR_PREFIX
                    + "终端执行被中断；若命令已启动，可能已产生副作用，请勿自动重试";
        } catch (Exception e) {
            log.error("终端执行或结果处理失败", e);
            String phase = process == null
                    ? "命令未启动"
                    : "命令已启动，请勿因结果处理失败而自动重试";
            return GlobalConstant.TOOL_ERROR_PREFIX + phase + "：" + e.getMessage();
        } finally {
            if (process != null) {
                stopProcessTree(process);
            }
            // 后续分页读取内存快照，因此原始临时日志可以删除。
            if (outputFile != null) {
                try {
                    Files.deleteIfExists(outputFile);
                } catch (Exception e) {
                    log.warn("终端临时日志未能删除：{}", outputFile, e);
                }
            }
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
                    com.agent.sw.tools.TerminalSessionContext.requireSessionKey(), runId, cursor
            );
        } catch (Exception e) {
            return GlobalConstant.TOOL_ERROR_PREFIX + e.getMessage();
        }
    }

    private CapturedOutput readOutput(Path file, Charset charset) throws Exception {
        try (Reader reader = new InputStreamReader(Files.newInputStream(file), charset)) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[2048];

            while (text.length() < maxCapturedChars) {
                int count = reader.read(buffer, 0,
                        Math.min(buffer.length, maxCapturedChars - text.length()));
                if (count == -1) {
                    return new CapturedOutput(text.toString(), false);
                }
                text.append(buffer, 0, count);
            }

            boolean truncated = reader.read() != -1;
            if (truncated && !text.isEmpty()
                    && Character.isHighSurrogate(text.charAt(text.length() - 1))) {
                text.setLength(text.length() - 1);
            }
            return new CapturedOutput(text.toString(), truncated);
        }
    }

    private void stopProcessTree(Process process) {
        try {
            process.descendants().forEach(child -> {
                try {
                    child.destroyForcibly();
                } catch (Exception e) {
                    log.warn("终止子进程失败：{}", child.pid(), e);
                }
            });
        } catch (Exception e) {
            log.warn("枚举终端子进程失败", e);
        }
        try {
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        } catch (Exception e) {
            log.warn("终止终端进程失败", e);
        }
    }

    private record CapturedOutput(String text, boolean truncated) {
    }
}
