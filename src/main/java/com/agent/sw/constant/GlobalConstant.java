package com.agent.sw.constant;

import com.agent.sw.core.annotation.PermissionDecision;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;


/**
 * 用于标记整个项目中支持用户自由调参的配置常量（这里面没有的可以去yaml里面找找）,这个和业务层有区别的
 *
 * @author 刘旭彤
 * @since 2026-10-19
 */

public class GlobalConstant {

/*
*
* 模型相关的配置
*
*
* */

//语言模型
  public static final String CHAT_BASE_URL="https://api.deepseek.com";
  public static final String CHAT_MODEL="deepseek-flash";
//TODO 记得隐藏
  public static final String CHAT_API_KEY="sk-90f8755c3f354e62b3cb1490a963e0b1";
  public static final Double CHAT_TEMPERATURE=0.3;
  public static final Integer CHAT_MAX_TOKENS=8192;

//文本模型(用不到rag这个没用)。
  public static final String EMBED_BASE_URL = "http://127.0.0.1:1234";
  public static final String EMBED_MODEL = "text-embedding-bge-m3";
  public static final String EMBED_API_KEY = "lm-studio";

  // 重排模型(不用rag没用)
  public static final String RERANK_BASE_URL = "";
  public static final String RERANK_MODEL = "";
  public static final String RERANK_API_KEY = "";


  //   --------------------------------------------------------------------------------------------------------------------------//
    //React循环的最大循环次数
    public static final int maxRound = 10;

    //工具出现错误的前缀(主要用于让模型知道自己调取错误)
    public static final String TOOL_ERROR_PREFIX = "错误：";


    // 模型 HTTP 请求超时配置，单位毫秒；默认 120 秒。
    public static final int LLM_TIMEOUT_MS = 120_000;

    // 记忆压缩时，默认保留近期消息的 Token 数。
    public static final int DEFAULT_RETAIN_TOKENS = 2000;

    // 默认记忆压缩触发阈值,默认12万token开始压缩，可以根据模型来自己调节
    public static final int DEFAULT_COMPRESS_THRESHOLD = 120000;

    // rag检索的时候知识库每次检索最多返回的资料片段数，必须大于 0。
    public static final int KNOWLEDGE_TOP_K = 10;

    // 知识库检索相似度阈值，数值越高，筛选越严格，最大为1。
    public static final double KNOWLEDGE_SIMILARITY_THRESHOLD = 0.0;

    // 按普通文本直接读取的文件后缀，统一使用小写并包含点号。(读工具)
    public static final Set<String> TEXT_FILE_EXTENSIONS = Set.of(
            ".txt", ".md", ".html", ".htm", ".csv", ".tsv", ".log",
            ".toml", ".ini", ".conf", ".py", ".js", ".ts", ".kt",
            ".sh", ".sql", ".java", ".xml", ".yml", ".yaml", ".json",
            ".properties"
    );

    // 每个字符对应的估算 Token 数。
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
    *
    * 并行工具线程池的默认数据
    *
    * */
    // 工具线程池核心线程数。
    public static final int TOOL_CORE_POOL_SIZE = 4;

    // 工具线程池最大线程数。
    public static final int TOOL_MAX_POOL_SIZE = 16;

    // 工具线程池等待队列容量。
    public static final int TOOL_QUEUE_CAPACITY = 100;

    // 非核心线程空闲存活时间，单位秒。
    public static final int TOOL_KEEP_ALIVE_SECONDS = 60;


//   --------------------------------------------------------------------------------------------------------------------------//
    /*
    * 处理权限层(用于写出现对应权限该怎么执行)
    *
    * */
    public static final Supplier<String> HANDLE_DENY=
        () -> TOOL_ERROR_PREFIX + "没有执行权限，工具未执行";

    public static final Supplier<String> HANDLE_ASK =
            () -> TOOL_ERROR_PREFIX + "需要用户批准，当前尚未接入确认流程，工具未执行";

    public static final Function<PermissionDecision,String> HANDLE_DEFAULT =
            configuredPermission ->GlobalConstant.TOOL_ERROR_PREFIX+"没有"+configuredPermission+"这种权限!!!";

}
