package com.agent.sw.core.permission;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.PermissionDecision;
import org.springframework.stereotype.Component;

/**
 *
 * 权限处理层，用于处理工具的权限问题。
 * 权限的问题后续开发留给开发者自己，在后面补方法就行
 * 我只写了大体的框架
 *
 * @author 刘旭彤
 * @since 2026-10-18
 *
 */

@Component
public class PermissionPolicy {
    public String hadlePermissionDecision(PermissionDecision configuredPermission) {

        // 没有权限配置时，默认拒绝。
        if (configuredPermission == null) {
            return GlobalConstant.TOOL_ERROR_PREFIX+"默认权限设置没有启动！程序出错！！！";
        }

        switch (configuredPermission) {
            case DENY->{

                return GlobalConstant.HANDLE_DENY.get();

            }
            case ASK -> {

                return GlobalConstant.HANDLE_ASK.get();

            }
            default -> {
                return GlobalConstant.HANDLE_DEFAULT.apply(configuredPermission);
            }
        }

    }

}
