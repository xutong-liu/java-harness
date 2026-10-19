package com.agent.sw.tools;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

@Component
@Slf4j
public class WriteFileTool {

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
            用户明确指定了保存目录时，使用此工具保存文件。
            directory 必须填写用户指定的目录，不要自行猜测或补充目录。
            fileName 使用用户指定的文件名；未指定时，根据内容生成合适的文件名。
            实际执行遵循应用配置的权限策略。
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
        if ( directory==null ||fileName == null || fileName.isBlank() || content == null) {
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

            //目标文件夹
            Path targetDirectory;

            //处理用户指定的位置
            Path requestedDirectory = Path.of(directory).normalize();


            //判断是否为绝对路径
            if(!requestedDirectory.isAbsolute()){
                return GlobalConstant.TOOL_ERROR_PREFIX+"directory 必须是绝对路径";
            }

            //不存在就创建
            Files.createDirectories(requestedDirectory);

            //不存在就保存
            targetDirectory = requestedDirectory.toRealPath();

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
}
