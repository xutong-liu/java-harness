package com.agent.sw.util;

public class BizContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    public static void set(String biz) {
        CURRENT.set(biz);
    }

    public static String get() {
        return CURRENT.get();
    }

    public static void clear() {
        CURRENT.remove();
    }
}
