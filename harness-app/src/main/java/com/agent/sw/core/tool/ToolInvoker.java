package com.agent.sw.core.tool;

import com.agent.sw.core.annotation.ExecutionMode;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.core.permission.PermissionPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;


import java.util.*;
import java.util.function.Function;

/**
 *
 * 这个用来对工具注解信息的处理（工具的执行逻辑，串并行，以及权限）
 * 这些都是用户自己DIY的
 *
 * @author 刘旭彤
 * @since 2026-10-18
 */

@Component
public class ToolInvoker {
    @Autowired
    private PermissionPolicy  permissionPolicy;

    // 工具调用处理函数映射,存储工具名字和函数的映射关系
    private final Map<String, Function<JSONObject,String>> handlers=new HashMap<>();

    // 存入工具名字和串并行的关系
    private  final Map<String,ExecutionMode> modes =new HashMap<>();

    // 存入工具和对应工具的权限信息
    private  final  Map<String, PermissionDecision> permissions =new HashMap<>();

    /*
        * 存入工具名字和工具调用处理函数(可以根据工具名字来调用对应的处理函数)
        * @param
        * @return
        * */
    public void register(String toolName, Function<JSONObject, String> handler,ExecutionMode mode,PermissionDecision toolPermission) {
//        预防工具重名的情况
        if (handlers.containsKey(toolName)) {
            throw new IllegalStateException("工具名重复: " + toolName);
        }

        handlers.put(toolName, handler);
        modes.put(toolName, mode);
        permissions.put(toolName,toolPermission);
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
            return GlobalConstant.TOOL_ERROR_PREFIX+"未知工具 " + toolName;
        }

//      arguments的解析
        JSONObject args;
        try {
            args = JSONUtil.parseObj(toolCall.getArguments());
        } catch (Exception e) {
            return "错误：参数格式不正确 " + toolCall.getArguments();
        }

        // 拿取工具的权限信息
        PermissionDecision toolPermission = getToolPermission(toolName);

        if (toolPermission == null) {
            return "错误：工具未配置权限，已拒绝执行 " + toolName;
        }

        switch (toolPermission) {
            case ALLOW->{
                //        执行函数,并返回结果
                try {
                    return handler.apply(args);
                } catch (Exception e) {
                    return "错误：工具执行失败 " + e.getMessage();
                }
            }
            default -> {

                //处理权限不是允许的情况
                 return permissionPolicy.handlePermissionDecision(toolPermission);
            }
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
    /*
        * 通过工具的名字判断工具的执行权限
        * @param
        * @return
        * */
    public PermissionDecision getToolPermission(String toolName) {
        return permissions.get(toolName);
    }
}
