package com.agent.sw.service;

import com.agent.sw.core.agent.AbstractAgentService;

import java.util.Map;

/**
 * TODO：填写这个类的功能说明
 *
 * @author 刘旭彤
 * @since 2026-10-21
 */
public class TongService extends AbstractAgentService {

    @Override
    protected String serviceName() {
        return "";
    }

    @Override
    protected String systemPrompt() {
        return "";
    }

    @Override
    protected Map<String, Object> outputSchema() {
        return Map.of();
    }

    @Override
    protected String parseResult(String raw) {
        return "";
    }

    @Override
    protected String compressExtraPrompt() {
        return "";
    }

    @Override
    protected boolean enableMemory() {
        return false;
    }

    @Override
    protected boolean enableRag() {
        return false;
    }

    @Override
    protected String keyUserMessagesPrefix() {
        return "";
    }

    @Override
    protected String keyMemoryPrefix() {
        return "";
    }
}
