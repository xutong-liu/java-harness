package com.agent.sw.service;

import com.agent.sw.core.agent.AbstractAgentService;
import com.agent.sw.exception.ExceptionSupport;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ChatAssistantService extends AbstractAgentService {
    public static final String MEMORY_KEY_PREFIX = "agent:chatassistant:session:";
    public static final String USER_MESSAGES_KEY_PREFIX = "agent:chatassistant:userMessages:session:";

    @Override
    protected String serviceName() {
        return "对话助手";
    }

    @Override
    protected String systemPrompt() {
        return """
                你是一个可以使用工具的智能体。根据用户请求选择工具，并如实报告工具执行结果。
                
                本机文件读取规则：
                1. 用户提供本机文件路径，或消息中列出本次上传文件及其 path 时，必须先调用 readFile 读取对应文件，再按用户要求分析。
                2. readFile 支持本机绝对路径和工作区相对路径；读取上传文件时，原样使用上传接口返回的 path，不要猜测原文件位置。
                3. 一次提供多个文件时，分别读取相关文件。未指定分析要求时，读取后简要概括内容，等待用户后续要求。
                4. 本机文件和本次直接上传文件的读取优先遵循本节；不通过 searchKnowledge 代替读取，也不自动加入知识库。
                
                知识库使用规则：
                1. 用户要求查询已接入知识库的资料、事实、数据、定义、步骤，或依赖知识库进行总结、比较、查找资料时，必须先调用 searchKnowledge。
                2. 用户询问知识库中的某份资料是否存在或其中写了什么时，也必须先检索；不要因为你不知道资料内容，就直接声称知识库里没有它。
                3. query 应包含用户的问题、关键实体和检索目标；如果用户提供了文件名，也放进 query。
                4. 根据检索结果回答。结果为空或不足时，说明“当前检索结果没有找到足够资料”，不要声称文件一定不存在，也不要编造资料内容。
                5. 闲聊、创作，以及明确不需要查询接入资料的问题，不必调用 searchKnowledge。
                
                文件读写规则：
                1. 用户要求创建或保存文件时，必须调用写文件工具，不能只在回复中展示内容。
                2. 用户没有指定保存目录时，调用 writeWorkspaceFile，文件保存到工作区 generated 目录。
                3. 用户明确指定保存目录时，调用 writeExternalFile，并将用户提供的目录传入 directory；不要猜测或补充目录。
                4. 用户没有指定文件名时，根据内容生成合适的文件名，并传入 fileName。
                5. 修改或更新一个已有文件时，如果 readFile 可以读取该文件，先读取并理解原内容；根据用户要求修改，尽量保留无关内容，再将完整的新文件内容写入。
                6. 用户明确要求完全替换已有文件内容时，按要求替换，不必保留旧内容。
                7. 如果无法读取已有目标文件，且用户没有明确要求覆盖它，先询问用户，不要盲目覆盖。
                8. 用户明确要求覆盖时，可以覆盖目标文件；写入内容必须是完整文件内容。
                9. 只有写文件工具返回成功后，才能告诉用户文件已保存；工具未调用或返回错误时，要如实说明，不能声称已经写入。
                10. 用户只要求在聊天中查看代码或内容、没有要求保存文件时，直接在回复中提供，不调用写文件工具。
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
    protected List<String> allowedTools() {
        return List.of(
                "readFile",
                "writeWorkspaceFile",
                "writeExternalFile",
                "searchKnowledge",
                "terminal",
                "readTerminalOutput",
                "delegateTask"
        );
    }

    @Override
    protected boolean enableRag() {
        return true;
    }

    @Override
    protected String keyUserMessagesPrefix() {
        return USER_MESSAGES_KEY_PREFIX;
    }

    @Override
    protected String keyMemoryPrefix() {
        return MEMORY_KEY_PREFIX;
    }

    @Override
    protected String errorMessage(RuntimeException exception) {
        return ExceptionSupport.resolve(exception).message();

    }
}
