package com.agent.sw.tools.io;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import com.agent.sw.tools.terminal.PendingCommandRegistry;
import com.agent.sw.tools.terminal.TerminalSessionContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.LinkOption;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;

@Component
@Slf4j
public class WriteFileTool {
    private final PendingCommandRegistry approvals;

    public WriteFileTool(PendingCommandRegistry approvals) {
        this.approvals = approvals;
    }

    //允许智能体写完文件保存的地方
    @Value("${agent.workspace:${user.dir}}")
    private String workspace;

    /*
        * 模型再工作区里面写东西，直接允许
        * @param
        * @return
        *
    */
    @AgentTool(
            toolName = "writeWorkspaceFile",
            description = """
                      此工具用于用户不指定目录
                      根据内容生成合适的文件名；
                      如果用户指定了文件名，则使用用户指定的名称。
                    """,
            biz = "default",
            permission = PermissionDecision.ALLOW
    )
    public String  writeWorkspaceFile(
            @ToolParam(
                    name = "fileName",
                    value = "文件名，不包含目录；未指定时根据内容生成，如 项目总结.md",
                    required = true
            )
            String fileName,

            @ToolParam(
                    name = "content",
                    value = "要写入文件的完整文本",
                    required = true
            )
            String content
    ){
        if (fileName == null || fileName.isBlank() || content == null) {
            return GlobalConstant.TOOL_ERROR_PREFIX+"fileName 和 content 不能为空";
        }

        try {
            //对文件名字进行检查，防止传../ 改变目标目录。
            Path name = Path.of(fileName);
            if (name.isAbsolute()
                    || name.getNameCount() != 1
                    || fileName.equals(".")
                    || fileName.equals("..")) {
                return GlobalConstant.TOOL_ERROR_PREFIX+"fileName 不能包含目录路径";
            }

            //目标文件夹
            Path targetDirectory;

                //用户未指定，则使用默认路径
                Path workspaceRoot = Path.of(workspace).toAbsolutePath().normalize();
                Files.createDirectories(workspaceRoot);
                Path realWorkspace = workspaceRoot.toRealPath();

                //再在后面拼接
                Path generated = realWorkspace.resolve("generated");
                Files.createDirectories(generated);
                targetDirectory = generated.toRealPath();

                //判断整个工作区是否是在指定的工作区
                if (!targetDirectory.startsWith(realWorkspace)) {
                    return GlobalConstant.TOOL_ERROR_PREFIX+"generated 目录位于工作区之外";
                }

            //加上文件名字
            Path targetFile = targetDirectory.resolve(name);

            Files.writeString(
                    targetFile,
                    content,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );
            log.info("成功在{}里面写入目标文件", targetFile);
            return "写入成功：" + targetFile;
        }
        catch (FileAlreadyExistsException e)
        {
                return GlobalConstant.TOOL_ERROR_PREFIX+"文件已存在，不会覆盖";
        }
        catch (Exception e)
        {
                return GlobalConstant.TOOL_ERROR_PREFIX+"写入文件失败，" + e.getMessage();
        }
    }

    /*
        * 模型在非工作区里面写东西，这个需要询问用户
        * @param
        * @return
        * */
    @AgentTool(
            toolName = "writeExternalFile",
            description = """
            用户明确指定了本机保存目录时，使用此工具保存文件。
            directory 必须填写用户指定的目录，不要自行猜测或补充目录。
            fileName 使用用户指定的文件名；未指定时，根据内容生成合适的文件名。
            每次写入都需要前端确认，批准后才能新建文件或覆盖已有文件。
            拒绝或确认超时不会写入，只有工具返回成功时才能声称文件已保存。
            """,
            biz = "default",
            permission = PermissionDecision.ALLOW
    )
    public String  writeExternalFile(
            @ToolParam(
                    name = "directory",
                    value = "用户明确指定的目标文件夹绝对路径",
                    required = true
            )
            String directory,

            @ToolParam(
                    name = "fileName",
                    value = "文件名，不包含目录；未指定时根据内容生成，如 项目总结.md",
                    required = true
            )
            String fileName,

            @ToolParam(
                    name = "content",
                    value = "要写入文件的完整文本",
                    required = true
            )
            String content
    )
    {
        if (directory == null || directory.isBlank() || fileName == null || fileName.isBlank() || content == null) {
            return GlobalConstant.TOOL_ERROR_PREFIX+"directory、fileName 和 content 不能为空";
        }

        try {
            //对文件名字进行检查，防止传../ 改变目标目录。
            Path name = Path.of(fileName);
            if (name.isAbsolute()
                    || name.getNameCount() != 1
                    || fileName.equals(".")
                    || fileName.equals("..")) {
                return GlobalConstant.TOOL_ERROR_PREFIX+"fileName 不能包含目录路径";
            }

            //处理用户指定的位置
            Path requestedDirectory = Path.of(directory).normalize();


            //判断是否为绝对路径
            if(!requestedDirectory.isAbsolute()){
                return GlobalConstant.TOOL_ERROR_PREFIX+"directory 必须是绝对路径";
            }

            String owner = TerminalSessionContext.currentSessionKey();
            if (owner == null || owner.isBlank()) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "文件写入需要前端确认，当前没有绑定会话，文件未写入";
            }

            // 先解析已有父目录及符号链接，不创建目录，也不修改文件。
            Path requestedFile = requestedDirectory.resolve(name);
            Path targetFile = resolveRealTarget(requestedFile);
            if (Files.isDirectory(targetFile)) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "目标路径是文件夹，不能作为文件写入";
            }
            boolean overwrite = Files.exists(targetFile, LinkOption.NOFOLLOW_LINKS);
            boolean approved = approvals.awaitFileWriteApproval(owner, targetFile.toString(),
                    overwrite, content, Duration.ofMinutes(2));
            if (!approved) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "写入被拒绝、确认超时或没有前端监听，文件未写入";
            }

            // 用户确认只适用于本次文件和正文；等待期间目标变化则重新确认。
            if (!resolveRealTarget(requestedFile).equals(targetFile)
                    || Files.exists(targetFile, LinkOption.NOFOLLOW_LINKS) != overwrite) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "确认期间目标文件发生变化，请重新确认，文件未写入";
            }
            Files.createDirectories(targetFile.getParent());
            if (!resolveRealTarget(requestedFile).equals(targetFile)) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "目标路径发生变化，文件未写入";
            }
            if (overwrite) {
                Files.writeString(targetFile, content, StandardCharsets.UTF_8,
                        StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING, LinkOption.NOFOLLOW_LINKS);
            } else {
                Files.writeString(targetFile, content, StandardCharsets.UTF_8,
                        StandardOpenOption.WRITE, StandardOpenOption.CREATE_NEW, LinkOption.NOFOLLOW_LINKS);
            }

            log.info("成功在{}里面写入目标文件", targetFile);
            return "写入成功：" + targetFile;
        }
        catch (FileAlreadyExistsException e)
        {
            return GlobalConstant.TOOL_ERROR_PREFIX+"目标文件已出现，请重新确认后写入";
        }
        catch (Exception e)
        {
            return GlobalConstant.TOOL_ERROR_PREFIX+"写入文件失败，" + e.getMessage();
        }

    }

    /** 允许目标目录尚未创建，但确认时展示已解析符号链接的真实目标路径。 */
    private Path resolveRealTarget(Path requested) throws IOException {
        Deque<Path> missing = new ArrayDeque<>();
        Path existing = requested;
        while (!Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
            Path parent = existing.getParent();
            if (parent == null) throw new IOException("无法解析目标文件路径");
            missing.addFirst(existing.getFileName());
            existing = parent;
        }
        Path resolved = existing.toRealPath();
        if (!missing.isEmpty() && !Files.isDirectory(resolved)) {
            throw new IOException("目标文件的父路径不是文件夹");
        }
        for (Path segment : missing) resolved = resolved.resolve(segment);
        return resolved.normalize();
    }
}
