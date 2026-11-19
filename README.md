# Java Harness

Java Harness 是使用 Java 21 和 Spring Boot 编写的 Agent Harness 实践项目，围绕模型调用、ReAct 执行循环、工具执行、会话记忆、混合检索和子 Agent 委派组织代码。

项目内置浏览器工作台，可以观察流式回答、工具执行、操作确认和会话历史，适合学习 Java Agent 的实现方式，或在现有代码上开发自己的业务应用。

> 当前定位是持续开发中的单体应用原型，尚未封装为可直接引入的 Spring Boot Starter。以下说明对应仓库当前实现。

## 已实现的能力

| 模块 | 当前能力 |
| --- | --- |
| 模型调用 | OpenAI 兼容 Chat Completions、流式文本、部分模型的思考事件、结构化输出 |
| ReAct | 多轮模型与工具交互、工具错误反馈、工具白名单、最大轮数限制 |
| 本地工具 | Spring Bean 注解扫描、参数 Schema 生成、串行和并行执行 |
| 工具访问 | 按 Agent 配置本地工具名单和 MCP 服务名单，过滤禁止执行的工具 |
| MCP Client | 多服务连接、远程 Streamable HTTP、本地 stdio、工具发现和调用转发 |
| 多 Agent | 启动时注册子 Agent，主 Agent 按需同步委派并接收结果 |
| 会话 | SQLite 历史记录、会话记忆、历史压缩、运行中追加消息 |
| RAG | 文档解析与切分、向量召回、Lucene 关键词召回、去重与重排 |
| 文件与终端 | 本机文件读取、文件写入、SSH 终端执行和工具专用确认流程 |
| 浏览器工作台 | SSE 事件展示、文件上传、会话切换与删除 |

## 执行流程

1. 工作台提交问题，`ChatController` 创建 SSE 响应并启动任务。
2. `AgentRunCoordinator` 准备提示词、记忆、当前 Agent 的工具和事件出口。
3. `AgentExecutor` 调用模型；模型需要工具时，校验本次工具白名单。
4. `ToolBatchExecutor` 执行工具，将结果返回给模型，再进入下一轮。
5. 模型给出最终回答后，协调层按需解析结果、保存记忆并发送结束事件。

`delegateTask` 也是一个工具。它在执行过程中调用已注册子 Agent 的同一套内核，将子任务结果作为工具结果交回主 Agent。

## 在 Java 代码中运行 Agent

从 Spring 注入一个 `AbstractAgentService` 的具体实现，例如 `ChatAssistantService`。在 Controller、定时任务或其他 Service 中调用它的 `run(...)` 方法。两个重载都会等待本次任务完成，然后返回最终回答 `String`。运行异常会抛给调用方。

| 参数 | 用途 |
| --- | --- |
| `question` | 本次交给 Agent 的问题或任务文本。传入 `null` 或空白字符串会抛出 `IllegalArgumentException`。 |
| `context` | `AgentRunContext`，用于传递会话 ID 和接收运行事件。省略时使用 `run(question)`，也可以将整个 `context` 传为 `null`。 |
| `context.conversationId()` | 由应用管理的会话 ID。同一段对话的每轮调用使用同一个 ID。Agent 开启 `enableMemory()` 时会按这个 ID 读写对话记忆。它也用于关联运行中追加的消息。传 `null` 或空白字符串时，本次运行跳过会话记忆和插话队列。 |
| `context.sink()` | `Consumer<AgentEvent>` 回调。运行期间会收到模型文本片段、工具开始和结束等事件，可以写日志或转发给前端。传 `null` 时可直接等待最终回答。 |

`run(question)` 适合一次性任务，例如在定时任务里请 Agent 生成一条提醒。需要跟进上一轮对话或展示运行进度时，使用 `run(question, context)`。两项能力可以独立使用，例如 `new AgentRunContext(sessionId, null)` 只使用会话，`new AgentRunContext(null, event -> ...)` 只接收事件。

截图或 IDEA 中显示的 `business:`、`conversationId:`、`sink:` 是参数名提示。源码中的 `this` 表示当前 Agent Service 实例。`run(...)` 会把它交给 `AgentRunCoordinator` 执行任务。调用方只传问题和所需的会话信息。

### 示例：带记忆和进度的多轮对话

用户先告诉助手「下周要去洛阳两天」，接着追问「第一天怎么安排」。应用在两轮中复用会话 ID，回调在运行期间记录事件。实际接入聊天页时，由应用保存会话 ID，每收到一条消息调用一次 `run(...)`。

```java
import com.agent.sw.core.agent.AgentRunContext;
import com.agent.sw.service.ChatAssistantService;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class TravelChatExample {
    private final ChatAssistantService agent;

    public TravelChatExample(ChatAssistantService agent) {
        this.agent = agent;
    }

    public String suggestFirstDay() {
        String sessionId = UUID.randomUUID().toString();
        AgentRunContext context = new AgentRunContext(sessionId, event ->
                System.out.println("Agent 事件 " + event.type()));

        agent.run("我下周要去洛阳两天，偏好博物馆和历史古迹。请先记下。", context);
        return agent.run("根据刚才的偏好，第一天怎么安排？", context);
    }
}
```

项目内的 `ChatController` 使用同一个重载，把事件回调接到 SSE 响应。示例中的 `ChatAssistantService` 已开启会话记忆。

## 环境要求

- JDK 21。
- Maven 3.9+。
- 一个支持 OpenAI 兼容 Chat Completions 和工具调用的对话模型服务。
- 使用 RAG 时，需要向量模型和当前重排协议兼容的服务。
- 使用本地 MCP 时，需要对应服务的启动程序及运行环境。
- 使用终端工具时，需要可通过 SSH 访问的目标主机。

SQLite 随应用使用，无需单独部署数据库。默认向量存储类型为 `biz`，不需要启动 Milvus。

## 快速开始

### 1. 配置本地模型与可选服务

当前 `application.yaml` 激活 `real-password` 配置组，并引用其中的属性。新建 `harness-app/src`，可以使用下面的配置作为起点：

```yaml
application-real-password:
  Deepseek:
    # 属性名沿用现有代码，可以接入其他 OpenAI 兼容对话服务。
    base-url: ${CHAT_BASE_URL:http://127.0.0.1:1234/v1}
    model: ${CHAT_MODEL:your-tool-capable-chat-model}
    api-key: ${CHAT_API_KEY:lm-studio}

  Qwen:
    # 暂不使用知识库检索时可以留空。
    base-url: ${RERANK_URL:}
    model: ${RERANK_MODEL:}
    api-key: ${RERANK_API_KEY:}

  weather:
    api-key: ${WEATHER_API_KEY:}

  ssh:
    host: ${AGENT_TERMINAL_SSH_HOST:127.0.0.1}
    port: ${AGENT_TERMINAL_SSH_PORT:22}
    username: ${AGENT_TERMINAL_SSH_USERNAME:unused}
    password: ${AGENT_TERMINAL_SSH_PASSWORD:}

agent:
  terminal:
    enabled: false
  models:
    chat:
      max-tokens: 4096
```

将 `CHAT_MODEL` 设置为实际已加载或可调用的模型名称。普通聊天可以先验证对话服务；验证工具调用时，模型和服务端都需要支持工具调用。

路径规则：

- 对话模型的 `base-url` 由 `LlmClient` 直接拼接 `/chat/completions`。例如 `http://127.0.0.1:1234/v1` 最终请求 `/v1/chat/completions`，末尾不要再加 `/`。
- 向量模型默认在 `application.yaml` 的 `agent.models.embedding` 中配置，当前为 `http://127.0.0.1:1234` 和 `text-embedding-bge-m3`；Spring AI 客户端使用该服务的 Embeddings 接口。
- 重排的 `base-url` 当前实际表示完整请求地址，不会自动追加接口路径。当前实现要求的协议见下文 RAG 说明。

模型配置从 YAML 读取，不需要手动向 SQLite 的 `llm_config` 表插入记录。示例为所有当前引用的私有属性提供了值；暂不使用的服务可以保留示例空值，但调用对应工具前必须配置完整。

该本地配置文件已被 `.gitignore` 排除。Maven 打包仍会复制资源目录中的配置文件，发布 JAR 前应将真实密钥改由外部配置或环境变量提供。

### 2. 启动应用

在项目根目录执行：

```shell
mvn spring-boot:run
```

启动类为 `com.agent.sw.JavaHarnessApplication`。启动后打开 [本地工作台](http://localhost:8080/)，先发送一句普通问候，验证对话服务。

默认 `rag.load: false`，两个示例 MCP 服务也处于禁用状态。启动应用不会自动将上传文件加入知识库。

### 3. 构建与测试

```shell
# 编译主代码和测试代码，不运行测试
mvn -DskipTests test-compile

# 运行不依赖外部模型服务的会话历史、文件确认测试
mvn "-Dtest=ChatHistoryServiceTest,WriteFileApprovalTest" test

# 跳过测试并生成可执行 JAR
mvn -DskipTests package

java -jar target/java-harness-0.0.1-SNAPSHOT.jar
```

目前部分其他测试依赖本机文档、已有索引或 Spring 配置，尚不能保证全量测试在全新环境中直接通过。

## 本地工具与 Agent 授权

工具类需要由 Spring 管理。`ToolScanner` 扫描 `@AgentTool` 方法，生成工具定义并向 `ToolInvoker` 注册执行函数。工具方法当前返回 `String`。

```java
import com.agent.sw.core.annotation.AgentTool;
import com.agent.sw.core.annotation.PermissionDecision;
import com.agent.sw.core.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class GreetingTool {
    @AgentTool(
            toolName = "greet",
            description = "根据姓名生成问候语",
            model = ExecutionMode.SEQUENTIAL,
            permission = PermissionDecision.ALLOW
    )
    public String greet(
            @ToolParam(name = "name", value = "对方姓名", required = true)
            String name) {
        return "你好，" + name;
    }
}
```

注册后，在对应 `AbstractAgentService` 子类的工具名单中追加名称：

```java
@Override
protected List<String> allowedTools() {
    return List.of("greet");
}
```

已有工具时保留原有列表并追加 `greet`。工具名必须与注解的 `toolName` 一致。

- `allowedTools()` 默认返回空列表，不开放本地工具。
- `permission = ALLOW` 允许进入执行流程；`DENY` 会被过滤并拒绝执行。
- `model` 是当前注解中的执行模式属性名，值为 `SEQUENTIAL` 或 `PARALLEL`。
- 连续并行工具会成组执行；遇到串行工具时先等待前一组完成。这不是根据参数自动推断依赖的调度器。
- 文件写入和终端工具还有各自的操作确认流程，注解权限不替代这些确认。

当前主 Agent 为 `ChatAssistantService`，已配置文件、知识库、终端和委派工具。默认不向任何 Agent 开放 MCP 服务。

## MCP 服务接入

`application.yaml` 已通过 `spring.config.import: classpath:mcp.yaml` 加载独立配置。服务配置位于 `agent.mcp.servers`：

```yaml
agent:
  mcp:
    servers:
      learn:
        type: remote
        url: https://learn.microsoft.com/api/mcp
        enabled: false

      blender:
        type: local
        command:
          - 'D:\Python\Scripts\uvx.exe'
          - mcp-for-blender
        enabled: false
```

接入时按实际安装位置调整命令，并将需要的服务改为 `enabled: true`。远程服务还可以配置 `headers`，本地进程可以配置 `env`。

在需要使用该服务的 Agent 中覆盖：

```java
@Override
protected List<String> allowedMcpServers() {
    return List.of("learn");
}
```

`enabled` 决定应用是否连接服务，`allowedMcpServers()` 决定当前 Agent 是否获得该服务的工具。服务启用后，应用启动时就会连接，即使尚未被任何 Agent 选用。

工具以 `mcp__服务名__原始工具名` 暴露给模型，调用时转发到对应客户端。按服务授权会开放该服务发现到的全部可用工具，无需逐个硬编码工具名称。应用关闭时会关闭客户端；当前启用服务初始化失败会导致应用启动失败。

Blender 示例还需要安装对应插件，并在 Blender 内启动插件服务。MCP Client 的 stdio 连接与 Blender 插件端口不是同一种接口，不能直接将插件端口作为 MCP HTTP 地址。

当前 MCP 工具结果主要回传文本，尚未将图片结果作为多模态消息传给模型。

## 子 Agent 委派

子 Agent 在应用启动时通过 `AgentRegistry` 注册。当前 `AgentRegistrationConfig` 注册了 `travelAgent`，实际实现为 `TravelAgentService`，已开放天气工具。

主 Agent 可以通过 `delegateTask` 调用它，模型生成的工具参数形如：

```json
{
  "agentName": "travelAgent",
  "task": "查询洛阳未来两天的天气，按日期返回天气和温度，不要猜测。"
}
```

天气工具需要先配置有效的天气服务密钥。模型是否选择委派取决于任务、提示词及工具描述。

当前委派是同步串行执行：主 Agent 等待子 Agent 完成，再核对和汇总结果。子 Agent 只接收显式传入的任务文本，默认不携带父任务完整对话、会话记忆或过程事件出口。

新增子 Agent 时，需要实现 `AbstractAgentService`、配置其工具名单、在注册表中注册，并更新委派工具中的可用 Agent 描述。当前子 Agent 没有开放 `delegateTask`；尚未实现通用的委派深度限制、全局任务预算和并行子任务调度。

## RAG 混合检索

当前检索链路为：

```text
问题 / 关键词
    ├─ Lucene 关键词召回
    └─ 向量相似度召回
           ↓
    按 source + chunkIndex 合并去重
           ↓
    重排模型排序
           ↓
    将来源与资料片段返回给对话模型
```

这是两路召回加重排，重排不属于第三种索引。当前代码将完整 `query` 用于 Lucene 召回和重排，将 `keywords` 用于向量召回。

- 文档解析、切分和入库由 `RagKnowledgeService` 等组件负责。
- `LuceneKeywordIndex` 使用 `CJKAnalyzer`，在配置目录中管理各文档的 chunk 索引。
- 默认 `biz` 向量存储从配置目录读取本地 JSON 文件；另有 SimpleVectorStore 和 Milvus 配置。
- `KnowledgeTool` 当前直接组装阿里云 Qwen 重排格式，读取 `output.results`，并按返回的 `index` 找回原候选 chunk。
- 当前请求中的重排模型名 `qwen3.7-text-rerank`、返回条数等仍写在 `KnowledgeTool` 中；仅修改 YAML 的 `rerank.model` 不会改变该工具实际发送的模型名。
- 重排失败会使本次检索工具调用失败，尚未实现重排不可用时的召回结果降级。

默认 `rag.load: false`。需要在应用启动时导入文档，可以在现有 `rag` 配置下打开 `load`，并把 `source-files` 配置为文件路径列表。

```yaml
rag:
  load: true
  source-files:
    - "D:/knowledge/产品说明书.pdf"
    - "D:/knowledge/常见问题.docx"
```

相对路径以应用的启动目录为准。`source-files` 默认为空列表，开启导入且列表为空时会记录日志并跳过。应用每次启动都会处理配置的文件。知识库管理 Controller 尚无可调用的入库、删除等 HTTP 接口。

上传文件与知识库入库是两条流程：上传接口只保存文件，`readFile` 读取后也不会自动建立索引。

## HTTP 接口

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| POST | `/api/chat/stream` | 提交问题，并在同一响应中接收 SSE 事件 |
| POST | `/api/agent/interject` | 向正在运行的会话追加消息 |
| POST | `/api/tool/approval` | 提交文件或终端操作确认 |
| POST | `/api/terminal/approval` | 终端确认接口的兼容路径 |
| GET | `/api/chat/sessions` | 获取会话列表 |
| GET | `/api/chat/sessions/{sessionId}` | 获取会话正文 |
| DELETE | `/api/chat/sessions/{sessionId}` | 删除未运行中的会话 |
| POST | `/api/files/upload` | 上传文件，表单字段为 `file` |

### 聊天与事件

请求 `POST /api/chat/stream`，请求头为 `Content-Type: application/json`，响应类型为 `text/event-stream`：

```json
{
  "sessionId": "demo-session",
  "question": "你好",
  "messages": []
}
```

`messages` 可省略，用于同时排队的追加消息。同一会话运行中再次提交聊天请求会返回 HTTP 409，此时应使用插话接口。

SSE 事件包含 `ready`、`agent_start`、`round_start`、`llm_token`、`tool_start`、`tool_end`、`tool_approval_required`、`error` 和 `agent_end` 等。提交问题和读取事件使用同一次 POST 请求。

插话请求：

```json
{
  "sessionId": "demo-session",
  "messages": ["请用中文回答，并列出资料来源。"]
}
```

操作确认请求：

```json
{
  "sessionId": "demo-session",
  "approvalId": "从确认事件中取得的 ID",
  "approved": true
}
```

### 文件上传

`POST /api/files/upload` 使用 `multipart/form-data`，字段名为 `file`。返回的 `path` 是工作区相对路径，例如 `uploads/<随机名称>.pdf`，可以交给 `readFile`。

支持 PDF、DOCX 及允许列表内的常见文本、代码和配置文件。当前单文件及单次上传请求上限均为 25MB。

## 数据目录与文件访问

默认数据与工作区目录为 `.java-harness`：

```text
用户目录/.java-harness/
├── data/
│   ├── agent.db                 SQLite 会话与记忆数据
│   ├── vectors/                 文档向量 JSON
│   └── keyword-index/           Lucene 管理的索引文件
├── uploads/                     上传文件
└── generated/                   默认生成文件
```

旧版本使用 `.agent-switch`。升级后程序默认读取 `.java-harness`，不会自动搬迁旧目录。需要沿用已有数据时，先停止应用并备份，再将用户目录下的 `.agent-switch` 重命名为 `.java-harness`；若两个目录都已存在，请先确认数据归属，不要直接覆盖。

`agent.workspace` 控制上传文件、默认生成文件和相对读取路径的工作区。通过 `rag.storage.vector-dir` 和 `rag.storage.keyword-index-dir` 可以为当前部署指定知识库目录。SQLite 使用单独的数据源配置。

如果旧索引在业务子目录里，停机后可以将单个知识库的向量 JSON 文件和 Lucene 索引文件分别复制到配置的目录。Lucene 的 `write.lock` 由运行时管理。切换前确认目标目录中的索引归属。

`readFile` 支持本机绝对路径以及工作区相对路径，可读取操作系统允许访问的工作区外文件。`writeWorkspaceFile` 写入默认生成目录；指定目录写入使用 `writeExternalFile`，需要通过会话确认流程。

终端工具通过 SSH 在目标主机执行命令，并非直接在运行 Java 的主机中执行。使用前需配置目标主机、凭据和 `known_hosts`；工具执行模式和确认策略不等于完整的操作系统沙盒。

## 主要代码位置

```text
src/main/java/com/agent/sw/
├── JavaHarnessApplication.java  启动入口
├── controller/                  聊天、会话、上传等 HTTP 接口
├── core/
│   ├── agent/                   Agent 模板、协调层、ReAct、注册表
│   ├── annotation/              工具及参数注解
│   ├── hook/                    运行事件
│   ├── llm/                     模型配置和调用
│   ├── mcp/                     MCP 配置、连接和工具发现
│   ├── memory/                  会话记忆与压缩
│   ├── rag/                     文档处理、向量及关键词检索
│   └── tool/                    工具扫描、调用和串并行执行
├── service/                     主 Agent、示例子 Agent 和应用服务
└── tools/                       文件、知识库、终端和委派工具
```

浏览器工作台位于 `harness-app/src`。项目技术栈还包括 SQLite、MyBatis、Hutool、Spring AI、Lucene、Tika、Tabula 和 MCP Java SDK。

## 当前边界与后续工作

- 模型协议兼容性取决于服务端，结构化输出、工具调用和思考字段需要分别验证。
- 当前配置的 ReAct 上限为 25 轮，可通过 `agent.execution.max-rounds` 调整；这不是主任务与所有子任务共享的总预算。
- 流式工具调用识别 `finish_reason = length` 并报告输出截断；增大 `max_tokens` 不能替代上下文和工具返回长度管理。
- 历史压缩不等于单次任务中的工具结果裁剪；大文件、长工具结果仍可能撑大上下文。
- 子 Agent 暂无独立任务树、全局取消或并行调度；其内部过程默认不向主会话推送。
- MCP 当前提供客户端能力，尚未提供本项目自身的 MCP Server；未实现完整 OAuth 接入和动态工具列表刷新。
- 工具名单和已有操作确认用于本地应用控制，尚未实现完整的用户认证、多租户隔离和公网部署防护。
- Java 注解工具需要重新构建应用，不支持将工具 JAR 放入目录后热加载。
- 知识库索引一致性、检索评估、错误恢复和核心执行循环测试仍需完善。

## 贡献与许可证

反馈问题时，请提供复现步骤、相关配置项名称、脱敏日志、模型服务及版本信息。提交前应运行与改动相关的测试，并同步更新接口或配置说明。

目前仓库尚未添加项目级 `LICENSE`，不能据此假定采用 MIT、Apache-2.0 等许可证。正式开源发布前需要明确许可证；已包含的第三方资源遵循各自随附的许可文件。
