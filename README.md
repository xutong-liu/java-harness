# Java Harness

Java Harness 是一个基于 Java 21 和 Spring Boot 的智能体应用框架示例。你可以在 `harness-app` 中编写业务接口、Agent 和工具，复用现有的模型调用、ReAct 循环、会话记忆、知识库检索和子 Agent 委派。

仓库自带浏览器工作台，用于体验流式对话、查看工具调用、上传文件和管理会话。

## 快速开始

### 1. 准备 JDK、Maven 和对话模型

安装 JDK 21 和 Maven 3.9+，用 `java -version` 和 `mvn -v` 检查 Maven 使用的 Java 版本。准备一个支持 OpenAI 兼容 `/chat/completions` 的对话模型服务。要运行下文的工具调用示例，所用模型还需支持工具调用。

默认使用 SQLite 和本地向量 JSON。直接聊天时，对话模型服务可用即可，向量模型和重排服务在查询知识库时才会被调用。

### 2. 配置模型

在项目根目录新建 `config/application-real-password.yaml`。项目已启用 `real-password` 配置，Spring Boot 从项目根目录启动时会读取这个外部文件。下面以本地 OpenAI 兼容服务为例，把 `your-chat-model` 换成服务端展示的模型 ID。API Key 通过环境变量提供。

```yaml
application-real-password:
  chat:
    base-url: "${CHAT_BASE_URL:http://127.0.0.1:1234/v1}"
    model: "${CHAT_MODEL:your-chat-model}"
    api-key: "${CHAT_API_KEY:lm-studio}"

  embedding:
    base-url: "${EMBEDDING_BASE_URL:http://127.0.0.1:1234}"
    model: "${EMBEDDING_MODEL:text-embedding-bge-m3}"
    api-key: "${EMBEDDING_API_KEY:lm-studio}"

  rerank:
    base-url: "${RERANK_URL:}"
    model: "${RERANK_MODEL:}"
    api-key: "${RERANK_API_KEY:}"

  weather:
    api-key: "${WEATHER_API_KEY:}"

  ssh:
    host: "${SSH_HOST:localhost}"
    port: "${SSH_PORT:22}"
    username: "${SSH_USERNAME:}"
    password: "${SSH_PASSWORD:}"

agent:
  terminal:
    enabled: false
```

对话客户端在 `chat.base-url` 后拼接 `/chat/completions`。向量客户端默认向 `embedding.base-url` 下的 `/v1/embeddings` 发送请求。重排配置里的 `base-url` 则填写服务商提供的**完整请求地址**。使用云服务时，按服务商文档设置地址、模型 ID 和对应的 API Key。

### 3. 启动并发一条消息

首次启动先创建默认 SQLite 数据目录，然后在项目根目录构建并启动。在 IntelliJ IDEA 中也可以运行 [JavaHarnessApplication](harness-app/src/main/java/com/agent/sw/JavaHarnessApplication.java)，运行配置的工作目录设为项目根目录。

```powershell
New-Item -ItemType Directory -Force -Path (Join-Path $HOME '.java-harness/data') | Out-Null
mvn -pl harness-app -am -DskipTests package
java -jar harness-app/target/harness-app-0.0.1-SNAPSHOT.jar
```

打开 [本地工作台](http://localhost:8080)，或者在另一个 PowerShell 窗口调用聊天接口。

```powershell
'{"sessionId":"quick-start","question":"Say hello in one sentence."}' |
  curl.exe -N http://localhost:8080/api/chat/stream -H "Content-Type: application/json" --data-binary "@-"
```

这条请求会在同一个 HTTP 响应中返回 SSE 事件。`ready` 表示连接准备就绪，`llm_token` 用于接收流式文本，`tool_start` 和 `tool_end` 用于观察工具调用。

## 写一个自己的 Agent

下面实现一个问候接口。请求到达后，Controller 把任务交给 `GreetingAgent`，Agent 可以调用 `greet` 工具，最后将回答返回给请求方。Agent 类通过 `@Component` 注册为 Spring Bean，放在 `agent` 包下。应用服务可以继续定义在 `service` 包中。三个文件都放在 `harness-app/src/main/java` 下，按各自的包名放置。

### 1. 定义工具

把下面代码保存为 `com/agent/sw/tools/example/GreetingTool.java`。

```java
package com.agent.sw.tools.example;

import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.ExecutionMode;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class GreetingTool {
    @AgentTool(
            toolName = "greet",
            description = "根据姓名生成一条问候语",
            model = ExecutionMode.SEQUENTIAL,
            permission = PermissionDecision.ALLOW
    )
    public String greet(
            @ToolParam(name = "name", value = "要问候的人的姓名", required = true)
            String name
    ) {
        return "你好，" + name + "！";
    }
}
```

| 参数 | 用途 |
| --- | --- |
| `toolName` | 模型调用时使用的工具名，要与 Agent 的白名单一致 |
| `description` | 说明工具适用的任务，供模型选择 |
| `model` | 工具的执行模式，支持 `SEQUENTIAL` 和 `PARALLEL` |
| `permission` | 工具是否可以提供给模型，支持 `ALLOW` 和 `DENY` |
| `@ToolParam` | 用 `name` 定义参数名，`value` 描述参数含义，`required` 标记必填 |

### 2. 给 Agent 配置提示词和工具

把下面代码保存为 `com/agent/sw/agent/father/GreetingAgent.java`。

```java
package com.agent.sw.agent.father;

import com.agent.sw.core.agent.AbstractAgent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class GreetingAgent extends AbstractAgent {
    @Override
    public String agentName() {
        return "问候助手";
    }

    @Override
    protected String systemPrompt() {
        return "收到问候任务时，调用 greet 工具，并原样返回工具生成的问候语。";
    }

    @Override
    protected List<String> allowedTools() {
        return List.of("greet");
    }

    @Override
    protected Map<String, Object> outputSchema() {
        return null;
    }

    @Override
    protected String parseResult(String raw) {
        return raw;
    }

    @Override
    protected boolean enableMemory() {
        return false;
    }

    @Override
    protected String compressExtraPrompt() {
        return "";
    }

    @Override
    protected String keyUserMessagesPrefix() {
        return "agent:greeting:pending:";
    }

    @Override
    protected String keyMemoryPrefix() {
        return "agent:greeting:memory:";
    }
}
```

`agentName()` 是 Agent 的显示名称。`systemPrompt()` 负责告诉模型如何工作，`allowedTools()` 决定这个 Agent 可见的本地工具。示例按纯文本返回，因此 `outputSchema()` 返回 `null`。需要结构化输出时，用 `outputSchema()` 定义 Schema，并用 `parseResult(String raw)` 解析模型返回的文本。两个 Key 前缀用于区分会话记忆和待处理的追加消息。

### 3. 在业务 Controller 调用

把下面代码保存为 `com/agent/sw/controller/GreetingController.java`。

```java
package com.agent.sw.controller;

import com.agent.sw.agent.father.GreetingAgent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class GreetingController {
    private final GreetingAgent agent;

    public GreetingController(GreetingAgent agent) {
        this.agent = agent;
    }

    @GetMapping("/api/examples/greet")
    public String greet(@RequestParam("name") String name) {
        return agent.run("请向 " + name + " 问好。");
    }
}
```

重新构建并启动后执行下面的请求。如果模型按提示调用工具并转述结果，响应为 `你好，Alice！`。

```powershell
curl.exe "http://localhost:8080/api/examples/greet?name=Alice"
```

## 在 Java 中使用会话记忆和事件

`agent.run(question)` 适合一次性任务。需要保留多轮上下文或者展示执行进度时，使用 `agent.run(question, context)`。两个方法都是同步调用，完成后返回最终文本。

| 参数 | 用途 |
| --- | --- |
| `question` | 本轮任务文本，不能为空白 |
| `conversationId` | 由应用管理的会话标识。同一段对话复用同一个 ID，并在 Agent 上开启 `enableMemory()`。传 `null` 可以单独订阅事件 |
| `sink` | `Consumer<AgentEvent>` 回调，可接收模型文本片段和工具运行事件。传 `null` 时直接等待最终回答 |

下面的示例使用已开启记忆的 `ChatAssistantAgent`。用户先说明偏好，再追问第一天的安排，两轮调用共用同一会话 ID。接入 Web 应用时，每收到一条用户消息调用一次 `run`，用应用保存的会话 ID 构造上下文。

```java
package com.agent.sw.service;

import com.agent.sw.agent.father.ChatAssistantAgent;
import com.agent.sw.core.agent.AgentRunContext;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class TravelChatExample {
    private final ChatAssistantAgent agent;

    public TravelChatExample(ChatAssistantAgent agent) {
        this.agent = agent;
    }

    public String suggestFirstDay() {
        var context = new AgentRunContext(
                UUID.randomUUID().toString(),
                event -> System.out.println(event.type())
        );
        agent.run("我下周去洛阳两天，喜欢历史古迹，请记住这个偏好。", context);
        return agent.run("根据我的偏好，第一天怎么安排？", context);
    }
}
```

工作台的 [ChatController](harness-app/src/main/java/com/agent/sw/controller/ChatController.java) 用同一回调将事件转发为 SSE。

## 接入已有能力

### 知识库

1. 配置可用的向量模型和重排服务。当前 [KnowledgeTool](harness-integrations/src/main/java/com/agent/sw/rag/retrieval/KnowledgeTool.java) 使用百炼风格的重排协议，请求包含 `model`、`input` 和 `parameters`，从 `output.results` 读取结果。供应商的接口结构变动时，需要一起调整请求组装与响应解析。
2. 在外部配置文件的顶层加入下面这段，换成你自己的 PDF、DOCX 或 TXT 文件路径。设为 `load: true` 后，启动时读取文件并建立索引。完成后可以改回 `false`，查询会使用已有索引。暂时没有文件时，`source-files: []` 表示空列表。

   ```yaml
   rag:
     load: true
     source-files:
       - "D:/knowledge/项目说明.pdf"
       - "D:/knowledge/部署手册.docx"
   ```

3. 在 Agent 的 `allowedTools()` 中加入 `searchKnowledge`。内置对话助手已加入此工具。启动后可以问「请从知识库查找部署手册，列出启动步骤」。

检索时，向量与 Lucene 分别召回候选，通过 `source + chunkIndex` 合并同一文档块，再用重排服务按问题相关性排序。工作台上传的临时文件可通过 `readFile` 读取，知识库导入由上面的 `rag.source-files` 管理。

### MCP

在 [mcp.yaml](harness-app/src/main/resources/mcp.yaml) 中填写服务地址或启动命令，并将对应服务设置为 `enabled: true`。下面这个 Agent 只授权 `learn` 服务。把代码保存为 `harness-app/src/main/java/com/agent/sw/agent/father/LearnMcpAgent.java`，即可在业务代码中注入 `LearnMcpAgent` 并调用 `run(question)`。

```java
package com.agent.sw.agent.father;

import com.agent.sw.core.agent.AbstractAgent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class LearnMcpAgent extends AbstractAgent {
    @Override
    public String agentName() {
        return "文档查询助手";
    }

    @Override
    protected String systemPrompt() {
        return "使用可用的 MCP 工具查找官方文档，并在回答中附上来源。";
    }

    @Override
    protected List<String> allowedMcpServers() {
        return List.of("learn");
    }

    @Override
    protected Map<String, Object> outputSchema() {
        return null;
    }

    @Override
    protected String parseResult(String raw) {
        return raw;
    }

    @Override
    protected boolean enableMemory() {
        return false;
    }

    @Override
    protected String compressExtraPrompt() {
        return "";
    }

    @Override
    protected String keyUserMessagesPrefix() {
        return "agent:learn:pending:";
    }

    @Override
    protected String keyMemoryPrefix() {
        return "agent:learn:memory:";
    }
}
```

`learn` 是 YAML 下的服务标识。程序连接后会发现该服务的工具，提供给模型时使用 `mcp__<服务标识>__<工具名>`。只使用本地 Java 工具的 Agent 可以沿用默认的空 MCP 名单。

### 子 Agent

在 `agent/son` 下实现子 Agent，用 `@Component` 注册为 Spring Bean，再在 [AgentRegistrationConfig](harness-app/src/main/java/com/agent/sw/config/AgentRegistrationConfig.java) 中登记，给主 Agent 的工具白名单加入 `delegateTask`。下面是登记内置 `TravelAgent` 的最小配置类。新增子 Agent 时，在项目已有的配置类中添加对应的登记调用。

```text
package com.agent.sw.config;

import com.agent.sw.agent.son.TravelAgent;
import com.agent.sw.core.agent.AgentRegistry;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AgentRegistrationConfig {
    @Bean
    public ApplicationRunner registerSubAgents(AgentRegistry agentRegistry, TravelAgent travelAgent) {
        return args -> agentRegistry.register(
                "travelAgent",
                "负责处理旅行咨询和行程规划",
                travelAgent
        );
    }
}
```

主 Agent 通过 `delegateTask(agentName, task)` 委派任务。`agentName` 是注册名，`task` 应包含任务目标、必要背景、约束和期望结果。当前实现同步等待子 Agent 返回，子 Agent 的输入是传过去的任务文本。新增子 Agent 时，也要更新 [CollaborationTool](harness-app/src/main/java/com/agent/sw/tools/agent/CollaborationTool.java) 中给模型看的可选 Agent 名称和职责。

## 项目结构与可替换位置

| Maven 模块 | 职责 |
| --- | --- |
| [harness-core](harness-core/pom.xml) | Agent 模板、ReAct 执行、工具注解与调度、模型调用、MCP 客户端和记忆接口 |
| [harness-integrations](harness-integrations/pom.xml) | 文档解析、混合检索、SQLite 记忆等集成实现 |
| [harness-app](harness-app/pom.xml) | Spring Boot 启动入口、业务 Controller、业务 Agent、工具和工作台 |

`harness-app` 依赖 `harness-core` 和 `harness-integrations`，`harness-integrations` 依赖 `harness-core`。根 [pom.xml](pom.xml) 管理模块、版本和公共构建配置，从 `harness-app` 生成可运行 JAR。

| 想修改的内容 | 修改位置 |
| --- | --- |
| 业务接口或业务逻辑 | 在 `harness-app` 的 `controller`、`service` 中编写应用代码 |
| Agent 职责和提示词 | 在 [ChatAssistantAgent](harness-app/src/main/java/com/agent/sw/agent/father/ChatAssistantAgent.java) 或自己的 Agent 中修改 `systemPrompt()` |
| Agent 能用哪些工具 | 修改 `allowedTools()`、`allowedMcpServers()`，在 Spring Bean 上用 `@AgentTool` 声明新的本地工具 |
| 切换聊天、向量或重排服务 | 配置 `chat`、`embedding`、`rerank` 各自的地址、模型名和密钥。默认配置汇总在 [application.yaml](harness-app/src/main/resources/application.yaml) |
| 调整切分和检索 | 修改 `rag.splitter`、`rag.retrieval`。将已入库文档重新导入，可以应用新的切分或向量模型 |
| 更换记忆存储 | 实现 [MemoryStore](harness-core/src/main/java/com/agent/sw/core/memory/MemoryStore.java)，默认实现是 [SqliteMemoryStore](harness-integrations/src/main/java/com/agent/sw/storage/sqlite/SqliteMemoryStore.java) |
| 更换运行中追加消息的队列 | 实现 [UserMessageQueue](harness-core/src/main/java/com/agent/sw/core/memory/UserMessageQueue.java)，默认实现是 [SqliteUserMessages](harness-integrations/src/main/java/com/agent/sw/storage/sqlite/SqliteUserMessages.java) |
| 调整终端连接 | 修改 `agent.terminal.enabled`、SSH 主机、账号、凭据和 `known-hosts`。终端工具在配置的 SSH 主机上执行 |

### 示例：把 Agent 记忆换成内存实现

下面的 Bean 实现了 `MemoryStore` 的读取、追加和整段替换。放在 `harness-app/src/main/java/com/agent/sw/config/InMemoryAgentStore.java` 后，`@Primary` 会使 Spring 优先将它注入到使用 `MemoryStore` 的 Agent 组件中。它适合本地验证，重启后这部分记忆会清空。

```java
package com.agent.sw.config;

import com.agent.sw.core.memory.MemoryStore;
import com.agent.sw.core.model.AgentMessage;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

@Primary
@Component
public class InMemoryAgentStore implements MemoryStore {
    private final ConcurrentHashMap<String, List<AgentMessage>> history =
            new ConcurrentHashMap<>();

    @Override
    public List<AgentMessage> getMemory(String fullKey) {
        return history.getOrDefault(fullKey, List.of());
    }

    @Override
    public void appendMemory(String conversationKey, AgentMessage message) {
        history.compute(conversationKey, (key, messages) -> {
            var updated = new ArrayList<>(messages == null ? List.of() : messages);
            updated.add(message);
            return List.copyOf(updated);
        });
    }

    @Override
    public void replaceMemory(String conversationKey, List<AgentMessage> messages) {
        history.put(conversationKey, List.copyOf(messages));
    }
}
```

工作台的聊天记录和插话队列分别使用自己的存储。需要将它们一起迁到 Redis 或其他数据库时，还要处理 `UserMessageQueue` 和 [ChatHistoryService](harness-app/src/main/java/com/agent/sw/service/ChatHistoryService.java)，包括删除会话时清理对应数据。

## 常用 HTTP 接口

| 请求 | 用途 |
| --- | --- |
| `POST /api/chat/stream` | 发送问题，JSON 字段为 `sessionId`、`question` 和可选的 `messages`，响应为 SSE |
| `POST /api/agent/interject` | 给正在运行的会话追加消息，传入 `sessionId` 和字符串数组 `messages` |
| `POST /api/tool/approval` | 确认文件或终端操作，传入 `sessionId`、`approvalId` 和布尔值 `approved` |
| `GET /api/chat/sessions` | 列出会话 |
| `GET /api/chat/sessions/{sessionId}` | 获取会话记录 |
| `DELETE /api/chat/sessions/{sessionId}` | 删除未运行的会话 |
| `POST /api/files/upload` | 上传临时文件，表单字段为 `file`，默认上限 25 MB |

上传接口返回的 `path` 可直接传给 `readFile`。同一会话执行期间，再次提交聊天请求会返回 HTTP 409，需要追加内容时使用插话接口。

## 本地数据与构建检查

默认数据目录为 `~/.java-harness`。SQLite 会话数据在 `data/agent.db`，向量文件在 `data/vectors/`，Lucene 索引在 `data/keyword-index/`。上传文件和默认生成文件分别在工作区的 `uploads/` 和 `generated/`。

工作区由 `agent.workspace` 指定，数据库地址由 `spring.datasource.url` 指定，知识库目录分别由 `rag.storage.vector-dir` 和 `rag.storage.keyword-index-dir` 指定。旧版若使用 `.agent-switch` 或带业务名的索引子目录，可把这些配置指回实际存放数据的位置。

在项目根目录运行以下命令检查模块构建和测试。SQLite 使用单连接内存库，导入和 SSH 终端关闭。

```powershell
mvn -pl harness-app -am "-Dspring.datasource.url=jdbc:sqlite::memory:" "-Dspring.datasource.hikari.maximum-pool-size=1" "-Drag.load=false" "-Dagent.terminal.enabled=false" test
```

当前工作台面向本地开发和验证。文件工具按 Java 进程的系统权限访问文件，SSH 工具按目标账号权限执行。应用的工具名单和操作确认属于应用层控制，部署到公共环境前需要补充身份认证和运行隔离。
