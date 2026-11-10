package com.agent.sw.tools.io;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ToolParam;
import com.agent.sw.core.llm.ImageDescriber;
import com.agent.sw.core.rag.DocumentReader;
import com.agent.sw.core.rag.Piece;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 读取本机文件，支持绝对路径和以工作区为基准的相对路径。
 * 支持普通文本、DOCX 和 PDF，文件访问遵循操作系统权限。
 * @author 刘旭彤
 * @since 2026-10-18
 */

@Component
@Slf4j
public class ReadFileTool {

    @Autowired
    private DocumentReader documentReader;
    @Autowired
    private ImageDescriber imageDescriber;

    //模型传相对路径时，以工作区为基准解析；绝对路径直接定位文件。
    @Value("${agent.workspace:${user.dir}}")
    private String workspace;

    //不需要解析的文件后缀
    private static final Set<String> TEXT_EXTENSIONS = GlobalConstant.TEXT_FILE_EXTENSIONS;

    /*
     * 智能体的读取工具
     * @param 文件路径，开始行数，限制读取行数(后面两个参数用于文件大，批量读取)
     * @return 读取后的文本内容
     * */
    @AgentTool(
            toolName = "readFile",
            description = "读取本机文件内容，支持常见文本文件、DOCX 和 PDF。path 可传本机绝对路径，也可传工作区相对路径。用户提供文件路径或本次上传文件的路径时，调用本工具读取实际内容。",
            biz = "default"
    )
    public String readFile(
            @ToolParam(name = "path", value = "文件的绝对路径，或以 Agent 工作区为基准的相对路径；上传文件使用上传接口返回的 path", required = true)
            String path,

            @ToolParam(name = "offset", value = "起始行号，从 1 开始；默认 1", required = false)
            Integer offset,

            @ToolParam(name = "limit", value = "最多读取多少行；默认 200", required = false)
            Integer limit
    ) {
        try {
            if (path == null || path.isBlank()) {
                return GlobalConstant.TOOL_ERROR_PREFIX + "path 不能为空";
            }

            Path inputPath = Path.of(path);
            Path requestedFile = inputPath.isAbsolute()
                    ? inputPath
                    : Path.of(workspace).toAbsolutePath().resolve(inputPath);

            // 支持工作区外文件，解析后仍需是操作系统允许访问的普通文件。
            Path file = requestedFile.normalize().toRealPath();

            //判断整个文件是不是目录
            if (!Files.isRegularFile(file)) {
                return GlobalConstant.TOOL_ERROR_PREFIX+"目标不是普通文件";
            }

            //提取文件名字转化为小写
            String fileName = file.getFileName()
                    .toString()
                    .toLowerCase(Locale.ROOT);
            
            //查看是否为非解析的文件
            if (TEXT_EXTENSIONS.stream().
                    anyMatch(extension -> fileName.endsWith(extension))) {

                //普通文件不需要解析直接读取
                return readTextFile(file);

            }

            if (fileName.endsWith(".docx") || fileName.endsWith(".pdf")) {

                //需要进行进行再读取的文件
                return readParsedDocument(file, fileName);

            }
            return GlobalConstant.TOOL_ERROR_PREFIX+"暂不支持此文件类型";
        } catch (IOException e) {
            return GlobalConstant.TOOL_ERROR_PREFIX+"读取文件失败，" + e.getMessage();
        } catch (Exception e) {
            return GlobalConstant.TOOL_ERROR_PREFIX+"处理文件失败，" + e.getMessage();
        }
    }
    /*
        * 提取不需要解析文件的文本
        * @param 
        * @return
        * */
    private String readTextFile(Path file) throws IOException {
        //用于拿取总的文本提取
        StringBuilder content  = new StringBuilder();
        //打开文件，并读取文件
        try (InputStream input = Files.newInputStream(file);
             InputStreamReader inputReader =
                     new InputStreamReader(input, StandardCharsets.UTF_8);
             BufferedReader reader = new BufferedReader(inputReader)){

            String line;
            while ((line = reader.readLine()) != null) {

                content.append(line);

                //此根据不同的操作系统，会添加不同形式的换行符
                content.append(System.lineSeparator());
            }
        }
        return content.toString();
    }
    /*
        * 提取需要解析文件的文本
        * @param 
        * @return
        * */
    private String readParsedDocument(Path file, String fileName) {

        List<Piece> pieces = documentReader.read(
                new FileSystemResource(file),
                fileName
        );

        StringBuilder content = new StringBuilder();
        for (Piece piece : pieces) {
            if (piece instanceof Piece.Text text) {
                content.append(text.text()).append(System.lineSeparator());
            } else if (piece instanceof Piece.Table table) {
                content.append(table.markdown()).append(System.lineSeparator());
            } else if (piece instanceof Piece.Image image) {
                String description = imageDescriber.describe(
                        image.bytes(),
                        image.format(),
                        image.contextBefore(),
                        image.contextAfter()
                );

                content.append("【图片描述】")
                        .append(description)
                        .append(System.lineSeparator());
            }
        }
        return content.toString();
    }
}
