package com.agent.sw.core.annotation;

//模型调用工具权限的枚举
public enum PermissionDecision{

    ALLOW,//直接允许
    DENY,//拒绝执行工具
    ASK //需要先请应用的用户确认，确认后再决定是否执行

}
