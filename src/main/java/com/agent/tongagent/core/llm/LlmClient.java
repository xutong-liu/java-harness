package com.agent.tongagent.core.llm;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.tongagent.core.hook.events.AgentEvent;
import com.agent.tongagent.core.hook.events.AgentEvents;
import com.agent.tongagent.properties.AgentProperties;
import com.agent.tongagent.core.model.AgentMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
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
    private AgentProperties agentProperties;
    // 用于给模型发送消息,然后拿取模型回复的文本内容
    public String chat(List<AgentMessage> messages) {
//        参数配置
        String model = agentProperties.getModel();
        String baseUrl = agentProperties.getBaseUrl();
        Double temperature = 0.3;
        Integer maxTokens = 4096;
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
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
                .timeout(120000)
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
        * 调用 LLM 模型,并携带工具调用，最后返回模型回复的消息
        * @param messages
        * @return
        * */
    public AgentMessage chatWithTool(List<AgentMessage> messages, List<Map<String, Object>> tools){
//        参数配置
        String model = agentProperties.getModel();
        String baseUrl = agentProperties.getBaseUrl();
        Double temperature = 0.3;
        Integer maxTokens = 4096;
        boolean stream = false;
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
        // 发送请求
        try(HttpResponse response = HttpRequest.post(baseUrl + "/chat/completions")
                .header("Content-Type", "application/json")
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
                .timeout(120000)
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
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
            if (message == null) {
                throw new RuntimeException("响应无 message: " + response.body());
            }
            //解析 message字中带的数据
            String role = message.getStr("role");
            String content = message.getStr("content");
            //解析 tool_calls 字段
            JSONArray toolCallsJson = message.getJSONArray("tool_calls");
            List<AgentMessage.ToolCall> toolCalls = new ArrayList<>();
            if (toolCallsJson != null && !toolCallsJson.isEmpty()) {
                //解析 tool_calls 字段中的每个元素,并赋值给 toolCalls 列表
              for (Object item : toolCallsJson) {
                  JSONObject node = (JSONObject) item;
                  JSONObject fn = node.getJSONObject("function");
                  AgentMessage.ToolCall call = new AgentMessage.ToolCall();
                  call.setId(node.get("id").toString());
                  call.setName(fn.get("name").toString());
                  call.setArguments(fn.get("arguments").toString());
                  toolCalls.add(call);
              }
            }
            AgentMessage agentGiveUserMessage = new AgentMessage(role, content);
            agentGiveUserMessage.setToolCalls(toolCalls);
            return agentGiveUserMessage;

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
        String model = agentProperties.getModel();
        String baseUrl = agentProperties.getBaseUrl();
        Double temperature = 0.3;
        Integer maxTokens = 4096;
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
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
                .timeout(120000)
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
            JSONObject message = choices.getJSONObject(0).getJSONObject("message");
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
    public String chatStream(List<AgentMessage> messages, Consumer<AgentEvent> sink){
        //        参数配置
        String model = agentProperties.getModel();
        String baseUrl = agentProperties.getBaseUrl();
        Double temperature = 0.3;
        Integer maxTokens = 4096;
        boolean stream = true;
//        调用 LLM 模型,携带参数给模型
        LinkedHashMap<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("model", model);
        requestBody.put("messages", messages.stream().map(AgentMessage::toRequestMap).toList());
        requestBody.put("temperature", temperature);
        requestBody.put("max_tokens", maxTokens);
        requestBody.put("stream", stream);
        String requestBodyJson = JSONUtil.toJsonStr(requestBody);
        // 美化一下请求体,方便查看
        String jsonStr = JSONUtil.formatJsonStr(requestBodyJson);
        log.info("请求体: {}", jsonStr);

        StringBuilder answer = new StringBuilder();

        // 发送请求
        try(HttpResponse bodyStream = HttpRequest.post(baseUrl + "/chat/completions")
                .header("Content-Type", "application/json")
                .charset(StandardCharsets.UTF_8)
                .body(requestBodyJson)
                .timeout(120000)
                .execute())
        {
            // 查看是否响应成功
            if (!bodyStream.isOk()) {
                throw new RuntimeException("HTTP " + bodyStream.getStatus() + " : " + bodyStream.body());
            }
//            建立输出流
            try (BufferedReader reader  = new BufferedReader
                    (new InputStreamReader(bodyStream.bodyStream(), StandardCharsets.UTF_8)))
            {
                String line;
//                拿到没一行的内容
while ((line = reader.readLine()) != null) {
//    不带data直接pass
    if (!line.startsWith("data:")) continue;
//    阶段data后面的内容并取出前后的空格
    String data = line.substring("data:".length()).trim();
    // 遇到结束标记就停
    if ("[DONE]".equals(data))
        break;
    JSONObject chunk = JSONUtil.parseObj(data);
    JSONArray choices = chunk.getJSONArray("choices");
    if (choices == null || choices.isEmpty())
        continue;

    JSONObject delta = choices.getJSONObject(0).getJSONObject("delta");
    if (delta == null) continue;

    String content = delta.getStr("content");
    if (content != null && !content.isEmpty()) {
        answer.append(content);
        sink.accept(AgentEvents.llmToken(content));
    }
        }

            } catch (IOException e) {
                log.error("流式调用失败", e);
                throw new RuntimeException("流式调用失败: " + e.getMessage(), e);
            }


        }

        return answer.toString();
    }
    }