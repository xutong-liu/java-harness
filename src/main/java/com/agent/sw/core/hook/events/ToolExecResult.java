package com.agent.sw.core.hook.events;

import com.agent.sw.core.model.AgentMessage;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ToolExecResult {
    public AgentMessage.ToolCall toolCall;
    public String result;
    public long cost;

}
