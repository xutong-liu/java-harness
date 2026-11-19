package com.agent.sw.tools.terminal;

import java.util.regex.Pattern;

/**
 * 主要针对于这个终端命令的把控，出现高危命令需要等用户统一才允许
 *
 * @author 刘旭彤
 * @since 2026-10-22
 */
public class CommandRiskPolicy {

    // 匹配命令名，不是检查路径里是否碰巧包含这些字母。
    static final Pattern RISKY_COMMAND = Pattern.compile(
            "(?i)(?<![\\w.-])" +
                    "(?:rm|rmdir|del|erase|rd|format|remove-item|ri)" +
                    "(?![\\w.-])"
    );

    public boolean requiresConfirmation(String command) {
        return command != null && RISKY_COMMAND.matcher(command).find();
    }
}
