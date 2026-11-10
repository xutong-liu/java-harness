package com.agent.sw.core.llm;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.core.hook.events.AgentEvent;
import com.agent.sw.core.hook.events.AgentEvents;
import com.agent.sw.core.model.LlmConfig;
import com.agent.sw.core.model.AgentMessage;
import com.agent.sw.exception.LlmOutputLimitException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;


@Component
@Slf4j
public class LlmClient {
    @Autowired
    private LlmConfigStore configStore;

    @Value("${agent.llm.timeout-ms:120000}")
    private int timeoutMs;
    // 用于给模型发送消息,然后拿取模型回复的文本内容
    public String chat(List<AgentMessage> messages) {
//        参数配置
        LlmConfig cfg = configStore.getChat();
        String model    = cfg.getModel();
        String baseUrl  = cfg.getBaseUrl();
        Double temperature = cfg.getTemperature();
        Integer maxTokens  = cfg.getMaxTokens();
        boolean stream = false;
//        调用 LLM 模型,携带参数给模型
        LinkedHashMap<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages.stream().map(AgentMessage::toRequestMap).toList());
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);
        requestBody.put("stream", stream);
        String requestBodyJson = JSONUtil.toJsonStr(requestBody);
        String jsonStr = JSONUtil.formatJsonStr(requestBodyJson);
        log.info("请求体: {}", jsonStr);
//        发送请求
        try(HttpResponse response = HttpRequest.post(baseUrl + "/chat/completions")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cfg.getApiKey())
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
                .timeout(timeoutMs)
                .execute())
        {
            if (!response.isOk()) {
                throw new RuntimeException("HTTP " + response.getStatus() + " : " + response.body());
            }
            //   解析响应体
            String jsonStr1 = JSONUtil.formatJsonStr(response.body());
            log.info("响应: {}", jsonStr1);
            JSONObject json = JSONUtil.parseObj(response.body());
            //   解析 choices 字段
            JSONArray choices = json.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new RuntimeException("响应无 choices: " + response.body());
            }
            //   解析 message 字段
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
            if (message == null) {
                throw new RuntimeException("响应无 message: " + response.body());
            }
            return message.getStr("content");
        } catch (Exception e) {
            log.error("调用 LLM 失败", e);
            throw new RuntimeException("调用 LLM 失败: " + e.getMessage(), e);
        }
    }
/*
    * 调用 LLM 模型,并携带schema调用，最后返回模型回复的消息(schema和工具不能同时存在)
    * @param sumMessages
    * @return
    * */
    public String chatWithFormat(List<AgentMessage> messages, Map<String, Object> schema) {
        //        参数配置
        LlmConfig cfg = configStore.getChat();
        String model    = cfg.getModel();
        String baseUrl  = cfg.getBaseUrl();
        Double temperature = cfg.getTemperature();
        Integer maxTokens  = cfg.getMaxTokens();
        boolean stream = false;
//        调用 LLM 模型,携带参数给模型
        LinkedHashMap<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages.stream().map(AgentMessage::toRequestMap).toList());
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);
        requestBody.put("stream", stream);
        if (schema != null) {
            requestBody.put("response_format", schema);
        }
        String requestBodyJson = JSONUtil.toJsonStr(requestBody);
        // 美化一下请求体,方便查看
        String jsonStr = JSONUtil.formatJsonStr(requestBodyJson);
        log.info("请求体: {}", jsonStr);
        // 发送请求
        try(HttpResponse response = HttpRequest.post(baseUrl + "/chat/completions")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cfg.getApiKey())
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
               .timeout(timeoutMs)
                .execute())
        {
            // 查看是否响应成功
            if (!response.isOk()) {
                throw new RuntimeException("HTTP " + response.getStatus() + " : " + response.body());
            }
            //   成功则解析响应体
            // 美化一下响应体,方便查看
            String jsonStr1 = JSONUtil.formatJsonStr(response.body());
            log.info("响应: {}", jsonStr1);
            // 把响应体转换为 JSONObject 对象,方便使用api解析字段
            JSONObject json = JSONUtil.parseObj(response.body());
            //   解析 choices 字段
            JSONArray choices = json.getJSONArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new RuntimeException("响应无 choices: " + response.body());
            }
            //   解析 message 字段
            JSONObject choice = choices.getJSONObject(0);
            checkFinishReason(choice);

            JSONObject message = choice.getJSONObject("message");
            if (message == null) {
                throw new RuntimeException("响应无 message: " + response.body());
            }
            //解析 message字中带的数据
            return message.getStr("content");
        } catch (Exception e) {
            log.error("调用 LLM 失败", e);
            throw new RuntimeException("调用 LLM 失败: " + e.getMessage(), e);
        }
    }
    /*
        * 对智能体返回给用户的最后的答案单独做流式处理
        * @param
        * @return
        * */
    private static class ToolCallBuilder {
        String id;
        String name;
        final StringBuilder arguments = new StringBuilder();
    }

    public AgentMessage chatWithStreamTool(List<AgentMessage> messages, List<Map<String, Object>> tools,Consumer<AgentEvent> sink,boolean pushToken){
        //        参数配置
        LlmConfig cfg = configStore.getChat();
        String model    = cfg.getModel();
        String baseUrl  = cfg.getBaseUrl();
        Double temperature = cfg.getTemperature();
        Integer maxTokens  = cfg.getMaxTokens();
        boolean stream = true;
//        调用 LLM 模型,携带参数给模型
        LinkedHashMap<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages.stream().map(AgentMessage::toRequestMap).toList());
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);
        requestBody.put("stream", stream);
        if (tools != null && !tools.isEmpty()) {
            requestBody.put("tools", tools);
        }
        String requestBodyJson = JSONUtil.toJsonStr(requestBody);
        // 美化一下请求体,方便查看
        String jsonStr = JSONUtil.formatJsonStr(requestBodyJson);
        log.info("请求体: {}", jsonStr);

        // chunk里面的content回答容器
        StringBuilder answer = new StringBuilder();
        
        // 思考内容
StringBuilder reasoning = new StringBuilder();

        // 发送请求
        try(HttpResponse bodyStream = HttpRequest.post(baseUrl + "/chat/completions")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cfg.getApiKey())
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
                .timeout(timeoutMs)
                .executeAsync())
        {
            // 查看是否响应成功
            if (!bodyStream.isOk()) {
                throw new RuntimeException("HTTP " + bodyStream.getStatus() + " : " + bodyStream.body());
            }

//       用来存放chunk的工具的解析信息
            Map<Integer, ToolCallBuilder> acc = new LinkedHashMap<>();

//            建立输出流
            try (BufferedReader reader  = new BufferedReader
                    (new InputStreamReader(bodyStream.bodyStream(), StandardCharsets.UTF_8)))
            {
                String line;
//                拿到每一行的内容
while ((line = reader.readLine()) != null) {

//log.info("[LLM原始响应行] {}", line);

//    不带data直接pass
    if (!line.startsWith("data:"))
        continue;
//    阶段data后面的内容并取出前后的空格
    String data = line.substring("data:".length()).trim();
    // 遇到结束标记就停
    if ("[DONE]".equals(data))
        break;
// 解析每一个chunk
    JSONObject chunk = JSONUtil.parseObj(data);
    JSONArray choices = chunk.getJSONArray("choices");
    if (choices == null || choices.isEmpty())
        continue;
    JSONObject choice = choices.getJSONObject(0);

// 必须放在 delta 的空值判断前。
// 结束分片可能没有内容，但仍携带 finish_reason。
    checkFinishReason(choice);

    JSONObject delta = choice.getJSONObject("delta");
    if (delta == null) {
        continue;
    }
        
        // 提取当前分片的思考内容
String reasoningContent = delta.getStr("reasoning_content");
if (reasoningContent != null && !reasoningContent.isEmpty()) {
sink.accept(AgentEvents.llmReasoning(reasoningContent));
}

//拿取content回答并放到answer容器里面，然后推给前端
    String content = delta.getStr("content");
    if (content != null && !content.isEmpty()) {
        answer.append(content);
//        是否向前端传数据流
        if (pushToken==true){
        sink.accept(AgentEvents.llmToken(content));
        }
    }
//    去解析chunk里工具的信息
    JSONArray tcs = delta.getJSONArray("tool_calls");
    if (tcs != null) {
        for (Object o : tcs) {
            JSONObject tc = (JSONObject) o;

//            第几个工具
            int idx = tc.getInt("index", 0);
//            从篮子里取出对应的 builder（没有就新建一个）
            ToolCallBuilder b = acc.computeIfAbsent(idx, k -> new ToolCallBuilder());
//            解析id
            if (tc.getStr("id") != null) {
                b.id = tc.getStr("id");
            }
//           解析出工具名字和arguments
            JSONObject function = tc.getJSONObject("function");
            if (function != null) {
                // name 也只第一片有
                if (function.getStr("name") != null) {
                    b.name = function.getStr("name");
                }
                String piece = function.getStr("arguments");
                if (piece != null) {
                    b.arguments.append(piece);

                }
            }
        }
    }
}
        //  把读取到的工具进行赋值
                AgentMessage result = new AgentMessage("assistant",answer.toString());
                result.setReasoningContent(reasoning.toString());
        List<AgentMessage.ToolCall> toolCalls = new ArrayList<>();
                for (ToolCallBuilder b : acc.values()) {
                    AgentMessage.ToolCall tc = new AgentMessage.ToolCall();
                    tc.setId(b.id);
                    tc.setName(b.name);
                    tc.setArguments(b.arguments.toString());
                    toolCalls.add(tc);
                }
                result.setToolCalls(toolCalls);
                return result;
            }
            catch (IOException e) {
                log.error("流式调用失败", e);
                throw new RuntimeException("流式调用失败: " + e.getMessage(), e);
            }
        }
    }
    /**
     * 检查模型是否因长度限制而提前停止。
     */
    private void checkFinishReason(JSONObject choice) {
        if ("length".equals(choice.getStr("finish_reason"))) {
            throw new LlmOutputLimitException();
        }
    }
}
