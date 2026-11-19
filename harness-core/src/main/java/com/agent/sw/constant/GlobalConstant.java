package com.agent.sw.constant;

import com.agent.sw.core.annotation.PermissionDecision;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;


/**
 * 固定规则、提示词和权限处理函数；运行参数请在 application.yaml 中配置。
 *
 * @author 刘旭彤
 * @since 2026-10-19
 */

public class GlobalConstant {

    //工具出现错误的前缀(主要用于让模型知道自己调取错误)
    public static final String TOOL_ERROR_PREFIX = "错误：";


    // 按普通文本直接读取的文件后缀，统一使用小写并包含点号。(读工具)
    public static final Set<String> TEXT_FILE_EXTENSIONS = Set.of(
            ".txt", ".md", ".html", ".htm", ".csv", ".tsv", ".log",
            ".toml", ".ini", ".conf", ".py", ".js", ".ts", ".kt",
            ".sh", ".sql", ".java", ".xml", ".yml", ".yaml", ".json",
            ".properties"
    );

    // 每个字符对应的估算 Token 数。(压缩时候需要)
    public static final double TOKEN_ESTIMATE_PER_CHAR = 0.7;

    // 每条消息的估算固定 Token 开销。
    public static final int TOKEN_MESSAGE_OVERHEAD = 8;

    //   --------------------------------------------------------------------------------------------------------------------------//

    /*
    *
    * 提示词类的
    *
    *
    * */
    // 告诉模型如何使用压缩后的历史摘要。
    public static final String MEMORY_SUMMARY_PREAMBLE =
            "这是一份自动生成的检查点，浓缩了对话中较早的一段内容，用以释放上下文空间。"
                    + "请把其中记录的内容当作已经确立的背景信息，在此基础上继续，不要重述它。"
                    + "直接从后面的消息继续任务，不要提及或承认这份检查点的存在。";

    // 生成记忆压缩摘要时使用的通用提示词。
    public static final String MEMORY_COMPRESS_PROMPT = """
        你现在要充当上下文压缩引擎。把下面的对话浓缩成一份结构化摘要，使后续对话能在不丢失关键信息的前提下继续。

        严格按下面的 Markdown 结构输出，每个章节都不能省略，空章节写“(none)”。用简短条目，不要写叙述性长句。

        ## 用户的诉求
        - [用户提出过的问题、目标、期望]

        ## 已确认的事实
        - [对话中出现并确认过的具体信息：名称、数值、日期、地点等]

        ## 已给出的结论
        - [已经回答过、达成一致的内容]

        ## 待办事项
        - [用户提过但尚未解决的部分]

        ## 关键上下文
        - [偏好、约束、需要记住的前提]

        规则：
        - 保留所有具体数值、名称、日期等精确信息
        - 忠实记录用户的偏好和明确要求，尤其是纠正意见
        - 不要提及本次摘要请求，也不要提及上下文被压缩过
        - 只输出摘要文本，不要有任何额外说明

        """;


//   --------------------------------------------------------------------------------------------------------------------------//


    /*
    * 处理权限层(用于写出现对应权限该怎么执行)
    *
    * */
    public static final Supplier<String> HANDLE_DENY=
        () -> TOOL_ERROR_PREFIX + "没有执行权限，工具未执行";

    public static final Function<PermissionDecision,String> HANDLE_DEFAULT =
            configuredPermission ->GlobalConstant.TOOL_ERROR_PREFIX+"没有"+configuredPermission+"这种权限!!!";

}
