package com.agent.sw.core.mcp;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用于和mcp.yaml的绑定
 *
 * @author 刘旭彤
 * @since 2026-10-24
 */
@ConfigurationProperties(prefix = "agent.mcp")
@Data
@Component
public class McpProperties {
    // key 为服务名称，例如 learn、blender。
    private Map<String,ServerConfig> servers = new LinkedHashMap<>();
    @Data
    public static class ServerConfig {

        // 是否启用这个服务。
        private boolean enabled = true;

        // remote：HTTP；local：stdio。
        private String type;

        // remote 使用的完整 MCP 地址。
        private String url;

        // local 使用的启动命令，第一个元素是程序，后面是参数。
        private List<String> command = new ArrayList<>();

        // remote 使用的请求头，例如 Authorization。
        private Map<String, String> headers = new LinkedHashMap<>();

        // local 使用的环境变量。
        private Map<String, String> env = new LinkedHashMap<>();
    }

}
