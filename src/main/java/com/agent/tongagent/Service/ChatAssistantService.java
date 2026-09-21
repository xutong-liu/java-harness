package com.agent.tongagent.Service;

import com.agent.tongagent.core.agent.AbstractAgentService;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class ChatAssistantService extends AbstractAgentService {

    @Override
    protected String serviceName() {
        return "对话助手";
    }

    @Override
    protected String systemPrompt() {
        return "你是一个ai对话助手，现在需要你根据用户的问题进行回答";
    }

    @Override
    protected Map<String, Object> outputSchema() {
        return null;
    }
    @Override
    protected String parseResult(String raw) {
        return "";
    }

    @Override
    protected String compressExtraPrompt() {
        return "在压缩的时候主要提取用户比较注重的问题";
    }

    @Override
    protected boolean enableMemory() {
        return true;
    }

    @Override
    protected boolean enableRag() {
        return false;
    }

    @Override
    protected String keyUserMessagesPrefix() {
        return "agent:chatassistant:userMessages:session:";
    }

    @Override
    protected String keyMemoryPrefix() {
        return "agent:chatassistant:session:";
    }

    @Override
    protected int compressThreshold() {
        return 12000;
    }
}
