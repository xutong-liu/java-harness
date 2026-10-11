package com.agent.sw.tools;

import com.agent.sw.core.annotation.AgentTool;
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

    @AgentTool(
            toolName = "writeFile",
            description = """
                    在目标文件夹中新建文本文件，不覆盖已有文件。
                    用户指定文件夹时，将其绝对路径传给 directory；
                    未指定文件夹时不传 directory，默认保存到工作区 generated 目录。
                    用户指定文件名时按指定名称填写 fileName；
                    未指定文件名时，根据内容生成合适的文件名并填写 fileName。
                    """,
            biz = "default"
    )
    public String  writeFile(
            @ToolParam(
                    name = "directory",
                    value = "目标文件夹的绝对路径；用户未指定时可不传",
                    required = false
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
    ){
        if (fileName == null || fileName.isBlank() || content == null) {
            return "错误：fileName 和 content 不能为空";
        }

        try {
            //对文件名字进行检查，防止传../ 改变目标目录。
            Path name = Path.of(fileName);
            if (name.isAbsolute()
                    || name.getNameCount() != 1
                    || fileName.equals(".")
                    || fileName.equals("..")) {
                return "错误：fileName 不能包含目录路径";
            }

            //目标文件夹
            Path targetDirectory;

            //先处理用户未指的的位置
            if (directory == null || directory.isBlank()) {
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
                    return "错误：generated 目录位于工作区之外";
                }
            }
            //处理用户指的的位置
            else {
                Path requestedDirectory = Path.of(directory).normalize();

                //判断是否为绝对路径
                if (!requestedDirectory.isAbsolute()) {
                    return "错误：directory 必须是文件夹的绝对路径";
                }

                //不是工作区域，需要给前端发送

                //不存在就创建
                Files.createDirectories(requestedDirectory);
                //不存在就保错
                targetDirectory = requestedDirectory.toRealPath();
            }

            //加上文件名字
            Path targetFile = targetDirectory.resolve(name);

            Files.writeString(
                    targetFile,
                    content,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE
            );
            log.info("成功在{}里面写入目标文件", targetFile);
            return "写入成功：" + targetFile;
        }
        catch (FileAlreadyExistsException e)
        {
                return "错误：文件已存在，不会覆盖";
        }
        catch (Exception e)
        {
                return "错误：写入文件失败，" + e.getMessage();
        }
    }
}
