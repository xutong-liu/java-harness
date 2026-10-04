-- agent-switch 本地数据表结构
-- 全部 IF NOT EXISTS，重复启动安全

-- ============ 对话记忆 ============
CREATE TABLE IF NOT EXISTS chat_memory (
    conv_key     TEXT    NOT NULL,  -- 会话完整 key（= 业务前缀 + sessionId），用于隔离不同会话
    seq          INTEGER NOT NULL,  -- 会话内顺序号，从 1 开始递增（写入时取当前 MAX(seq)+1）
                                    -- ★ 不用 AUTOINCREMENT：压缩替换是"先删后插"，自增会导致 id 疯涨
    role         TEXT    NOT NULL,  -- 消息角色：system / user / assistant / tool（对应 AgentMessage.role）
    content      TEXT,              -- 消息正文； assistant 消息可能为 NULL（纯工具调用时 content 为空）
    PRIMARY KEY (conv_key, seq)
);

CREATE TABLE IF NOT EXISTS user_message (
    conv_key  TEXT    NOT NULL,  -- 会话完整 key（= 业务前缀 + sessionId）
    seq       INTEGER NOT NULL,  -- 入队顺序号，从 1 开始递增（写入时取当前 MAX(seq)+1）
                                 -- 取出时按 seq 升序 + LIMIT 1，模拟 leftPop 的"先进先出"
    question  TEXT    NOT NULL,  -- 用户提交的原始问题文本
    PRIMARY KEY (conv_key, seq)  -- 联合主键：同会话内 seq 唯一
);
-- ============================================================
-- 模型配置表
-- 一行 = 一个槽位的配置；通过 slot 区分 对话/向量/重排
-- biz 为空串表示全局配置（所有业务共用）；填了表示该业务专属
-- ============================================================

CREATE TABLE IF NOT EXISTS llm_config (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,  -- 自增，可多行
    biz         TEXT,                 -- 业务名；'' = 全局配置
    slot        TEXT    NOT NULL,     -- 槽位：chat / embed / rerank
    provider    TEXT    NOT NULL,     -- 厂商：openai / anthropic / deepseek
    protocol    TEXT    NOT NULL,     -- 协议：openai / anthropic
    base_url    TEXT    NOT NULL,     -- 接口地址
    model       TEXT    NOT NULL,     -- 模型名
    api_key     TEXT,                 -- 密钥（本地模型可空）
    temperature REAL    DEFAULT 0.3,
    max_tokens  INTEGER DEFAULT 4096,
    updated_at  TEXT,
    UNIQUE (biz, slot)
);
