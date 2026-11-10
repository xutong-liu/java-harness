package com.agent.sw.core.mcp;

import cn.hutool.json.JSONObject;
import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.tool.ToolInvoker;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.spec.McpClientTransport;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * mcp协议用于调取外部的工具，封装给模型
 *
 * @author 刘旭彤
 * @since 2026-10-24
 */
@Slf4j
@Component
public class McpToolProvider implements ApplicationRunner {

  @Autowired
  private McpProperties properties;

  @Autowired
  private ObjectMapper objectMapper;

  @Autowired

  private ToolInvoker toolInvoker;

    // 每个服务保存自己的客户端。
    private final Map<String, McpSyncClient> clients =
            new LinkedHashMap<>();

    // 所有已启用服务提供给模型的工具定义。
    private final List<Map<String, Object>> modelTools =
            new ArrayList<>();

    // 所有已注册的 MCP 工具名称。
    private final List<String> modelToolNames =
            new ArrayList<>();

    @Override
    public void run(ApplicationArguments args) throws Exception {
        try {

            for (var entry : properties.getServers().entrySet()){

                //拿取服务的名字和配置
                String serverName = entry.getKey();
                McpProperties.ServerConfig config = entry.getValue();

                //不启用则把这个服务给过掉
                if (!config.isEnabled()) {
                    continue;
                }

                log.info("正在连接 MCP 服务：{}", serverName);

                log.info("正在连接 MCP 服务：{}", serverName);

                // 根据配置选择 HTTP 或 stdio。
                McpClientTransport transport =
                        createTransport(config);

                McpSyncClient client = McpClient.sync(transport)
                        .requestTimeout(Duration.ofSeconds(30))
                        .build();

                // 初始化前保存，失败时也能统一关闭。
                clients.put(serverName, client);

                client.initialize();

                // 分页发现并注册当前服务的工具。
                discoverTools(serverName, client);

                log.info("MCP 服务连接完成：{}", serverName);
            }
        }catch (RuntimeException e) {
            // 本示例采用启动失败即停止的策略，
            // 避免留下只注册了一部分的工具。
            close();
            throw new IllegalStateException("MCP 服务初始化失败", e);
        }
    }

    /**
     * 创建通信方式。
     */
    private McpClientTransport createTransport(
            McpProperties.ServerConfig config
    ) {
        if (config.getType() == null) {
            throw new IllegalArgumentException(
                    "MCP 服务必须配置 type：remote 或 local"
            );
        }

        return switch (
                config.getType().trim().toLowerCase(Locale.ROOT)
                ) {
            case "remote" -> createRemoteTransport(config);
            case "local" -> createLocalTransport(config);
            default -> throw new IllegalArgumentException(
                    "不支持的 MCP 类型：" + config.getType()
            );
        };
    }
    /**
     * remote：根据完整 URL 创建 Streamable HTTP 连接。
     */
    private McpClientTransport createRemoteTransport(
            McpProperties.ServerConfig config
    ) {
        if (config.getUrl() == null || config.getUrl().isBlank()) {
            throw new IllegalArgumentException(
                    "remote MCP 服务必须配置 url"
            );
        }


        URI uri = URI.create(config.getUrl().trim());

        // 协议部分
        String scheme = uri.getScheme();

        //判断是否为HTTP 或 HTTPS 服务地址
        if (scheme == null
                || (!"http".equalsIgnoreCase(scheme)
                && !"https".equalsIgnoreCase(scheme))
                || uri.getHost() == null
                || uri.getRawUserInfo() != null
                || uri.getRawFragment() != null) {
            throw new IllegalArgumentException(
                    "MCP url 必须是有效的 HTTP 或 HTTPS 服务地址"
            );
        }

        // 例如：https://learn.microsoft.com
        String baseUrl =
                scheme + "://" + uri.getRawAuthority();

        // 例如：/api/mcp
        String endpoint = uri.getRawPath();

        if (endpoint == null || endpoint.isEmpty()) {
            endpoint = "/";
        }

        // 保留 URL 自带的查询参数。
        if (uri.getRawQuery() != null) {
            endpoint += "?" + uri.getRawQuery();
        }

        // 发送请求
        return HttpClientStreamableHttpTransport
                .builder(baseUrl)
                .endpoint(endpoint)
                .customizeRequest(request ->
                        config.getHeaders().forEach(
                                (name, value) ->
                                        request.setHeader(name, value)
                        )
                )
                .build();
    }
    /**
     * local：启动本机 MCP 程序，通过标准输入输出通信。
     */
    private McpClientTransport createLocalTransport(
            McpProperties.ServerConfig config
    ) {

        // 拿取命令
        List<String> command = config.getCommand();

        if (command == null
                || command.isEmpty()
                || command.get(0) == null
                || command.get(0).isBlank()) {
            throw new IllegalArgumentException(
                    "local MCP 服务必须配置 command"
            );
        }


        ServerParameters parameters = ServerParameters
                .builder(command.get(0)) //启动命令
                .args(command.subList(1, command.size()))// 命令参数
                .env(config.getEnv()) // 进程环境变量
                .build();

        return new StdioClientTransport(
                parameters,
                McpJsonMapper.getDefault()
        );
    }

    /**
     * 获取一个服务的全部工具，处理分页。
     */
    private void discoverTools(
            String serverName,
            McpSyncClient client
    ) {
        String cursor = null;

        do {
            McpSchema.ListToolsResult page =
                    client.listTools(cursor);

            for (McpSchema.Tool tool : page.tools()) {
                registerMcpTool(serverName, client, tool);
            }

            cursor = page.nextCursor();

        } while (cursor != null && !cursor.isBlank());
    }

    /**
     * 将远程工具注册到现有工具体系。
     */
    private void registerMcpTool(
            String serverName,
            McpSyncClient client,
            McpSchema.Tool mcpTool
    ) {
        // 同名工具通过服务名称区分。
        String modelToolName =
                "mcp__" + serverName + "__" + mcpTool.name();

        // 按当前模型工具名称的要求检查。
        if (!modelToolName.matches("[a-zA-Z0-9_-]{1,64}")) {
            throw new IllegalArgumentException(
                    "MCP 工具别名只能包含字母、数字、下划线、短横线，"
                            + "且不能超过 64 个字符：" + modelToolName
            );
        }

        Map<String, Object> parameters =
                objectMapper.convertValue(
                        mcpTool.inputSchema(),
                        new TypeReference<Map<String, Object>>() {}
                );

        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", modelToolName);
        function.put(
                "description",
                mcpTool.description() == null
                        ? ""
                        : mcpTool.description()
        );
        function.put("parameters", parameters);

        // 这里的 client 是当前服务自己的客户端。
        // Lambda 捕获它，后续调用不会转发到其他服务。
        toolInvoker.register(
                modelToolName,
                modelArgs -> callMcpTool(
                        client,
                        mcpTool.name(),
                        modelArgs
                ),
                ExecutionMode.SEQUENTIAL,
                PermissionDecision.ALLOW
        );

        modelTools.add(Map.of(
                "type", "function",
                "function", function
        ));

        modelToolNames.add(modelToolName);

        log.info(
                "已注册 MCP 工具：服务={}，工具={}",
                serverName,
                modelToolName
        );
    }

    /**
     * 调用所属服务的工具，将文本结果交回内核。
     */
    private String callMcpTool(
            McpSyncClient client,
            String serverToolName,
            JSONObject modelArgs
    ) {
        McpSchema.CallToolResult result = client.callTool(
                new McpSchema.CallToolRequest(
                        serverToolName,
                        new HashMap<>(modelArgs)
                )
        );

        String text = result.content() == null
                ? ""
                : result.content().stream()
                .filter(McpSchema.TextContent.class::isInstance)
                .map(McpSchema.TextContent.class::cast)
                .map(McpSchema.TextContent::text)
                .collect(Collectors.joining("\n"));

        if (Boolean.TRUE.equals(result.isError())) {
            return GlobalConstant.TOOL_ERROR_PREFIX + text;
        }

        return text;
    }

    /**
     * 保留现有接口：供 Coordinator 获取工具定义。
     */
    public List<Map<String, Object>> getModelTools() {
        return new ArrayList<>(modelTools);
    }

    /**
     * 保留现有接口：供 Executor 获取工具白名单。
     */
    public List<String> getModelToolNames() {
        return new ArrayList<>(modelToolNames);
    }

    /**
     * 应用关闭时，关闭全部 MCP 客户端。
     */
    @PreDestroy
    public void close() {
        clients.forEach((serverName, client) -> {
            try {
                client.closeGracefully();
            } catch (RuntimeException e) {
                log.warn("关闭 MCP 服务失败：{}", serverName, e);
            }
        });

        clients.clear();
    }
}
