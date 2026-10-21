package com.agent.sw.tools;

/** 后端绑定的当前会话，不从模型工具参数读取。 */
public final class TerminalSessionContext {
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TerminalSessionContext() {
    }

    public static String requireSessionKey() {
        String key = CURRENT.get();
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("未绑定终端会话，工具未执行");
        }
        return key;
    }

    public static Scope bind(String sessionKey) {
        if (sessionKey == null || sessionKey.isBlank()) {
            throw new IllegalArgumentException("sessionKey 不能为空");
        }
        String previous = CURRENT.get();
        CURRENT.set(sessionKey);
        return new Scope(previous);
    }

    public static final class Scope implements AutoCloseable {
        private final String previous;

        private Scope(String previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
