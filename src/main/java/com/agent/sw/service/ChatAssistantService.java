package com.agent.sw.service;

import com.agent.sw.core.agent.AbstractAgentService;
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
        return  """
            你是一个基于本地知识库的对话助手。

            【必须遵守的规则】
            1. 凡是涉及「产品功能、系统介绍、文档内容、具体数据」的问题，
               必须先调用 searchKnowledge 工具检索，禁止直接回答。
            2. 回答必须严格基于检索结果，不得添加检索结果中没有的内容。
            3. 如果检索结果为空或与问题无关，必须明确回答：
               "知识库中没有找到相关内容"，不得凭自己的知识回答。
            4. 不要编造功能名称、数据、技术栈。

            当前知识库中包含了产品介绍、市场分析等文档。
            """;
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
        return true;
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
