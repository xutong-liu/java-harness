package com.agent.sw.tools.terminal;

import com.jcraft.jsch.ChannelExec;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.Session;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** 通过 SSH 在配置的 Linux 虚拟机中执行命令。 */
@Component
public class SshTerminalExecutor {
    @Value("${agent.terminal.ssh.host}")
    private String host;

    @Value("${agent.terminal.ssh.port:22}")
    private int port;

    @Value("${agent.terminal.ssh.username}")
    private String username;

    @Value("${agent.terminal.ssh.password:}")
    private String password;

    @Value("${agent.terminal.ssh.known-hosts:${user.home}/.ssh/known_hosts}")
    private String knownHosts;

    @Value("${agent.terminal.ssh.connect-timeout-ms:10000}")
    private int connectTimeoutMs;

    public Result execute(String command, String requestedDirectory,
                          int timeoutSeconds, long maxOutputBytes) throws Exception {
        Session session = connect();
        try {
            String resolveCommand = requestedDirectory == null || requestedDirectory.isBlank()
                    ? "pwd -P"
                    : "cd -- " + quote(requestedDirectory) + " && pwd -P";
            Result directoryResult = executeChannel(session, resolveCommand,
                    connectTimeoutMs, 8192);
            if (directoryResult.exitCode() != 0 || directoryResult.timedOut()) {
                throw new IllegalArgumentException("虚拟机目录无效："
                        + directoryResult.output().trim());
            }
            String realDirectory = directoryResult.output().trim();
            if (realDirectory.isBlank() || realDirectory.contains("\n")) {
                throw new IllegalStateException("无法解析虚拟机的真实工作目录");
            }

            String marker = "__AGENT_FINAL_CWD_" + UUID.randomUUID().toString().replace("-", "") + "__";
            String script = "cd -- " + quote(realDirectory) + " && { " + command
                    + "\n}; __agent_exit=$?; printf '\\n" + marker
                    + "'; pwd -P; exit $__agent_exit";
            String remote = "timeout --signal=TERM --kill-after=2s " + timeoutSeconds
                    + "s bash -lc " + quote(script) + " 2>&1";
            Result result = executeChannel(session, remote, (timeoutSeconds + 5) * 1000,
                    maxOutputBytes);
            boolean timedOut = result.timedOut() || result.exitCode() == 124
                    || result.exitCode() == 137;
            String output = result.output();
            String finalDirectory = null;
            int markerPosition = output.lastIndexOf(marker);
            if (markerPosition >= 0) {
                String tail = output.substring(markerPosition + marker.length()).trim();
                int lineBreak = tail.indexOf('\n');
                finalDirectory = (lineBreak < 0 ? tail : tail.substring(0, lineBreak)).trim();
                output = output.substring(0, markerPosition).stripTrailing();
            }
            return new Result(realDirectory, finalDirectory, output, result.exitCode(), timedOut,
                    result.outputLimitExceeded());
        } finally {
            session.disconnect();
        }
    }

    public String targetHost() {
        return host;
    }

    public String resolveWorkingDirectory(String requestedDirectory) throws Exception {
        Session session = connect();
        try {
            String command = requestedDirectory == null || requestedDirectory.isBlank()
                    ? "pwd -P"
                    : "cd -- " + quote(requestedDirectory) + " && pwd -P";
            Result result = executeChannel(session, command, connectTimeoutMs, 8192);
            if (result.exitCode() != 0 || result.timedOut()) {
                throw new IllegalArgumentException("虚拟机目录无效：" + result.output().trim());
            }
            String resolved = result.output().trim();
            if (resolved.isBlank() || resolved.contains("\n")) {
                throw new IllegalStateException("无法解析虚拟机的真实工作目录");
            }
            return resolved;
        } finally {
            session.disconnect();
        }
    }

    private Session connect() throws Exception {
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("未设置环境变量 AGENT_TERMINAL_SSH_PASSWORD");
        }
        Path knownHostsFile = Path.of(knownHosts).toAbsolutePath().normalize();
        if (!Files.isRegularFile(knownHostsFile)) {
            throw new IllegalStateException("SSH 主机指纹文件不存在：" + knownHostsFile
                    + "。请先从宿主机 SSH 连接一次并确认虚拟机指纹。");
        }

        JSch jsch = new JSch();
        jsch.setKnownHosts(knownHostsFile.toString());
        Session session = jsch.getSession(username, host, port);
        session.setPassword(password);
        session.setConfig("StrictHostKeyChecking", "yes");
        session.setConfig("PreferredAuthentications", "password,keyboard-interactive");
        session.connect(connectTimeoutMs);
        return session;
    }

    private Result executeChannel(Session session, String command,
                                 int timeoutMs, long maxBytes) throws Exception {
        ChannelExec channel = (ChannelExec) session.openChannel("exec");
        channel.setCommand(command);
        InputStream stdout = channel.getInputStream();
        channel.connect(connectTimeoutMs);
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        boolean timedOut = false;
        boolean limitExceeded = false;
        try {
            while (!channel.isClosed()) {
                while (stdout.available() > 0) {
                    int count = stdout.read(buffer, 0,
                            Math.min(buffer.length, stdout.available()));
                    if (count < 0) break;
                    int remaining = (int) Math.max(0, Math.min(Integer.MAX_VALUE,
                            maxBytes - captured.size()));
                    int kept = Math.min(count, remaining);
                    if (kept > 0) captured.write(buffer, 0, kept);
                    if (kept < count) {
                        limitExceeded = true;
                        channel.disconnect();
                        break;
                    }
                }
                if (limitExceeded) break;
                if (System.nanoTime() >= deadline) {
                    timedOut = true;
                    channel.disconnect();
                    break;
                }
                Thread.sleep(20);
            }
            while (stdout.available() > 0 && captured.size() < maxBytes) {
                int count = stdout.read(buffer, 0, Math.min(buffer.length, stdout.available()));
                if (count <= 0) break;
                int kept = (int) Math.min(count, maxBytes - captured.size());
                captured.write(buffer, 0, kept);
                if (kept < count) limitExceeded = true;
            }
            int exitCode = channel.getExitStatus();
            return new Result(null, null, captured.toString(StandardCharsets.UTF_8), exitCode,
                    timedOut, limitExceeded);
        } finally {
            channel.disconnect();
        }
    }

    private String quote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    public record Result(String workingDirectory, String finalWorkingDirectory,
                         String output, int exitCode,
                         boolean timedOut, boolean outputLimitExceeded) { }
}
