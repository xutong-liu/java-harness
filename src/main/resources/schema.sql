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

-- 页面历史独立保存，模型压缩记忆时不会删掉这里的原始对话。
CREATE TABLE IF NOT EXISTS chat_session (
    session_id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    updated_at INTEGER NOT NULL DEFAULT 0,
    legacy_history INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS chat_transcript (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id TEXT NOT NULL,
    role TEXT NOT NULL,
    content TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_chat_transcript_session
    ON chat_transcript(session_id, id);
