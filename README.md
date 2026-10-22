# Agent Switch

Agent Switch 是一个使用 Java 和 Spring Boot 编写的 Agent Harness 实践项目，重点在 Agent 执行循环、工具接入、模型调用、会话记忆和文档处理，面向希望了解或二次开发 Java Agent 后端的开发者。

> 项目仍在开发中。当前仓库是一个可运行的应用原型，还不是可直接作为依赖引入的 Spring Boot Starter；功能和配置方式可能继续调整。

## 当前功能

- 基于 OpenAI 兼容 Chat Completions API 的模型调用与流式响应。
- ReAct 风格执行循环：模型回答、工具调用、工具结果回传，最多执行 10 轮。
- 使用 @AgentTool 和 @ToolParam 从 Spring Bean 扫描工具，并为模型生成工具 Schema。
- 工具支持顺序或并行执行模式。
- SQLite 保存会话记忆、待处理消息和模型配置。
- 工作区文件读取与写入；上传文件保存到工作区 uploads/，之后可由 Agent 读取。
- PDF、DOCX、TXT 文档读取，以及表格和图片片段处理；包含 RAG 切分、向量化和相似度检索原型。
- 简单向量存储、按业务隔离的本地 JSON 向量存储，以及 Milvus 配置。
- 基于 SSE 推送 Agent、模型和工具执行事件。
- 内置浏览器联调台，包含聊天、事件展示和文件上传。

## 技术栈

- Java 21
- Spring Boot 3.3.5
- Maven
- SQLite、MyBatis
- Spring AI Vector Store / Embedding 抽象
- Tika、Tabula 等文档处理组件

## 快速开始

### 环境要求

- JDK 21
- Maven 3.9+
- 一个提供 OpenAI 兼容 Chat Completions API 的模型服务
- 若使用 RAG，还需要可用的 OpenAI 兼容 Embedding 服务。默认配置指向本机 http://127.0.0.1:1234，模型名为 text-embedding-bge-m3。

### 配置对话模型

当前 application.yaml 激活了 real-password 配置组。天气示例工具需要本地提供天气服务 API Key；仓库忽略了 application-real-password.yaml，因此克隆项目后请先在 src/main/resources/application-real-password.yaml 中配置 application-real-password.weather.api-key。不要提交本地密钥文件。

应用启动时会在用户目录下创建 SQLite 数据库：

    用户目录/.agent-switch/data/agent.db

当前项目通过 llm_config 表读取对话模型配置。至少需要一条全局 chat 配置（biz 为空字符串）。先启动一次应用创建数据库，再使用 SQLite 客户端插入配置：

~~~sql
INSERT INTO llm_config
    (biz, slot, provider, protocol, base_url, model, api_key, temperature, max_tokens, updated_at)
VALUES
    ('', 'chat', 'deepseek', 'openai', 'https://api.deepseek.com',
     '<你的模型名>', '<你的 API Key>', 0.3, 4096, CURRENT_TIMESTAMP);
~~~

model 应填写你的账号当前可用的模型名。base_url 填 API 根地址；当前客户端会在其后拼接 /chat/completions。不要把真实 API Key 或包含密钥的 SQLite 数据库提交到公开仓库。

### 启动

~~~bash
mvn spring-boot:run
~~~

启动后访问 http://localhost:8080/。

## 自定义工具

工具需要是 Spring 管理的 Bean。将工具类加入应用并重新构建，ToolScanner 会扫描 Spring 容器中的 Bean，查找带有 @AgentTool 的方法。

~~~java
@Component
public class GreetingTool {

    @AgentTool(
            toolName = "greet",
            description = "根据姓名生成问候语",
            biz = "default"
    )
    public String greet(
            @ToolParam(name = "name", value = "对方姓名", required = true)
            String name) {
        return "你好，" + name;
    }
}
~~~

工具方法当前要求返回 String。biz = "default" 表示默认业务可见；也可以指定业务名，让相应 Agent 服务加载该工具。

@AgentTool.permission 和 PermissionDecision 已定义，但当前扫描器和调用器尚未据此实施统一的授权、拒绝或用户确认流程。不要把它当作已经生效的安全边界。

## HTTP 接口

### 提交问题

    POST /api/agent/submit
    Content-Type: application/json

~~~json
{
  "sessionId": "demo-session",
  "question": "你好"
}
~~~

### 接收 Agent 事件

    GET /api/chat/stream?sessionId=demo-session&biz=对话助手
    Accept: text/event-stream

SSE 事件包括 agent_start、round_start、llm_token、tool_start、tool_end、error 和 agent_end 等。biz 默认是 对话助手。

### 上传文件

    POST /api/files/upload
    Content-Type: multipart/form-data

表单字段名为 file。成功响应中的 path 是工作区相对路径，例如 uploads/<随机名称>.pdf。上传接口只保存文件，不会自动解析并写入向量库；可将返回的相对路径交给 readFile 工具。

当前允许上传 TXT、Markdown、HTML、CSV/TSV、常见配置和代码文本、DOCX、PDF。

## 数据与工作区

默认工作区：

    用户目录/.agent-switch

常用数据位置：

    用户目录/.agent-switch/data/agent.db       SQLite 数据库
    用户目录/.agent-switch/uploads/            上传文件
    用户目录/.agent-switch/generated/          工作区写入工具的默认目录
    用户目录/.agent-switch/data/vectors/       biz 向量存储数据

agent.workspace 可在 application.yaml 中覆盖。读取工具只接收工作区内的相对路径，并会校验解析后的实际路径没有越出工作区。

## 当前限制与路线图

- 当前是单体 Spring Boot 应用；开发者添加 Java 注解工具后，需要构建自己的应用。尚不支持把 JAR 放入目录后热加载。
- 尚未实现 MCP Client 或 MCP Server 接入。
- 工具权限元数据尚未接入统一权限决策层；权限确认 UI、策略接口和 Bash 沙盒仍在设计阶段。
- RAG 文档解析、入库服务和检索工具已有原型；当前上传接口不负责知识库入库，知识库管理 HTTP API 尚未完成。
- 工具调用参数解析依赖模型生成合法 JSON；错误反馈和恢复能力仍在完善。
- 项目尚未声明开源许可证。正式公开发布前，请补充许可证、贡献指南、配置示例和端到端运行说明。

## 参与开发

欢迎通过 Issue 或 Pull Request 反馈问题和改进建议。提交前请勿包含 API Key、数据库文件、用户文档或其他本地私有数据。
