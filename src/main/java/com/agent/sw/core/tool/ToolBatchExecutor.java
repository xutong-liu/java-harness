package com.agent.sw.core.tool;

import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.ToolExecResult;
import com.agent.sw.core.model.AgentMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * 内核的并行和串行的工具层
 *
 * @author 刘旭彤
 * @since 2026-10-18
 */
@Component
@Slf4j
public class ToolBatchExecutor {

    @Autowired
    @Qualifier("toolExecutor")
    private Executor toolExecutor;

    @Autowired
    private ToolInvoker toolInvoker;
    public List<ToolExecResult> execute(List<AgentMessage.ToolCall> toolCalls, Consumer<AgentEvent> sink){

        
        return null;
    }
}
