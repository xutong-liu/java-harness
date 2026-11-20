package com.agent.sw.exception;

/**
 * 模型输出达到长度限制，本次生成未完成。
 */
public class LlmOutputLimitException extends RuntimeException {

    public LlmOutputLimitException() {
        super("模型输出达到长度上限，本次生成未完成，请增大 max_tokens 或减少生成内容");
    }
}