package com.agent.sw.core.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AgentTool {
    //工具名字
    String toolName() default "";
    //描述
    String description () default "";
    //归属业务
    String biz() default "default";
    //工具的串并行
    ExecutionMode model() default ExecutionMode.SEQUENTIAL;
    //对模型使改工具的权限
    PermissionDecision permission() default PermissionDecision.ALLOW;
}

