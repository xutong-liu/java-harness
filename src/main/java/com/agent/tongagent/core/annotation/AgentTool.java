package com.agent.tongagent.core.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AgentTool {
    String toolName() default "";
    String description () default "";
    String biz() default "default";
    ExecutionMode model() default ExecutionMode.SEQUENTIAL;
}

