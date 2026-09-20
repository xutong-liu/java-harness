package com.agent.tongagent.core.tool;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.tongagent.core.annotation.ExecutionMode;
import com.agent.tongagent.core.model.AgentMessage;
import org.springframework.stereotype.Component;


import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

@Component
public class ToolInvoker {
    // 工具调用处理函数映射,存储工具名字和函数的映射关系
    private final Map<String, Function<JSONObject,String>> handlers=new HashMap<>();

//    存入工具名字和串并行的关系
    private final Map<String,ExecutionMode> modes =new HashMap<>();

    /*
        * 存入工具名字和工具调用处理函数(可以根据工具名字来调用对应的处理函数)
        * @param
        * @return
        * */
    public void register(String toolName, Function<JSONObject, String> handler,ExecutionMode mode) {
//        预防工具重名的情况
        if (handlers.containsKey(toolName)) {
            throw new IllegalStateException("工具名重复: " + toolName);
        }

        handlers.put(toolName, handler);
        modes.put(toolName, mode);
    }

    /*
        * 执行函数调用
        * @param
        * @return
        * */
    public String invoke(AgentMessage.ToolCall toolCall) {
//        根据工具名字拿到函数映射关系
        String toolName = toolCall.getName();
        Function<JSONObject, String> handler = handlers.get(toolName);
        if (handler == null) {
            return "错误：未知工具 " + toolName;
        }
//      arguments的解析
        JSONObject args;
        try {
            args = JSONUtil.parseObj(toolCall.getArguments());
        } catch (Exception e) {
            return "错误：参数格式不正确 " + toolCall.getArguments();
        }
//        执行函数,并返回结果
        try {
            return handler.apply(args);
        } catch (Exception e) {
            return "错误：工具执行失败 " + e.getMessage();
        }
    }
    
    /*
        * 通过工具的名字判断工具的串并行方式
        * @param 
        * @return
        * */
    public ExecutionMode getToolMode(String toolName) {
        return modes.get(toolName);
    }
}
