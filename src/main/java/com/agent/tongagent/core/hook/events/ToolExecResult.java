package com.agent.tongagent.core.hook.events;

import com.agent.tongagent.core.model.AgentMessage;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class ToolExecResult {
    public AgentMessage.ToolCall toolCall;
    public String result;
    public long cost;

}
