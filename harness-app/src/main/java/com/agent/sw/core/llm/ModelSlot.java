package com.agent.sw.core.llm;

/*
 * 模型槽位：一个业务运行时可能用到多类模型，用槽位区分
 */
public final class ModelSlot {
    private ModelSlot() {}

    /** 对话模型：生成回答 */
    public static final String CHAT = "chat";
    /** 向量模型：文档入库 + 检索 */
    public static final String EMBED = "embed";
    /** 重排模型：精排候选 */
    public static final String RERANK = "rerank";
}
