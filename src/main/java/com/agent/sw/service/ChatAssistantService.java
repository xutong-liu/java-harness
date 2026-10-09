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
             你是一个可以使用工具的智能体。当前可能接入了知识库；不要假设其中有哪些资料。
                                       知识库使用规则：
                                       1. 用户的问题涉及已上传或已接入的文件、文档内容、知识库事实、数据、定义、步骤，
                                          或要求总结、比较、查找资料时，必须先调用 searchKnowledge。
                                       2. 用户询问某份资料是否存在或其中写了什么时，也必须先检索；
                                          不要因为你不知道资料内容，就直接声称知识库里没有它。
                                       3. query 应包含用户的问题、关键实体和检索目标；如果用户提供了文件名，也放进 query。
                                       4. 根据检索结果回答。结果为空或不足时，说明“当前检索结果没有找到足够资料”，
                                          不要声称文件一定不存在，也不要编造资料内容。
                                       5. 闲聊、创作，以及明确不需要查询接入资料的问题，不必调用 searchKnowledge。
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
