package com.agent.sw.tools.agent;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.agent.AgentRegistration;
import com.agent.sw.core.agent.AgentRegistry;
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * agent协同工具
 *
 * @author 刘旭彤
 * @since 2026-11-12
 */
@Component
public class CollaborationTool {
    
    @Autowired
    private AgentRegistry agentRegistry;
    
    /*
        * 为子agent安排任务
        * @param
        * @return
        * */
    @AgentTool(
            toolName ="delegateTask",
            description = "",
            biz = "对话助手",
            model = ExecutionMode.SEQUENTIAL
    )
    public String delegateTask(
            @ToolParam(
                    name = "agentName",
                    value = "已注册的子 Agent 名称，当前可用：travelAgent",
                    required = true
            )String agentName,
            @ToolParam(
                    name = "task",
                    value = "交给子 Agent 的明确任务，包含必要背景和期望结果",
                    required = true
            ) String task
            )
    {
        if (agentName == null || agentName.isBlank())
        {
            return GlobalConstant.TOOL_ERROR_PREFIX
                    + "agentName 不能为空";
        }

        if (task == null || task.isBlank())
        {
            return GlobalConstant.TOOL_ERROR_PREFIX
                    + "task 不能为空";
        }

        //1、根据名字找到对应的子agent
        AgentRegistration registration  = agentRegistry.get(agentName);

        if (registration == null) {
            return GlobalConstant.TOOL_ERROR_PREFIX
                    + "未注册的子 Agent：" + agentName;
        }

        try{
            //2、使用现有的内核运行子agent，等待运行结束
            String result = registration.agent().run(task);
            if (result == null||result.isBlank())
            {
                return GlobalConstant.TOOL_ERROR_PREFIX
                        + "子 Agent " + agentName + " 返回了空结果";
            }

            // 保留错误前缀，让现有内核能够识别失败
            if (result.startsWith(GlobalConstant.TOOL_ERROR_PREFIX)) {
                return result;
            }

            // 3. 返回给主 Agent，作为本次工具调用的结果
            return "子 Agent：" + registration.name()
                    + "\n执行结果：\n" + result;
        }catch (RuntimeException e){
            return GlobalConstant.TOOL_ERROR_PREFIX
                    + "子 Agent " + agentName
                    + " 执行失败：" + e.getMessage();
        }
    }
}
