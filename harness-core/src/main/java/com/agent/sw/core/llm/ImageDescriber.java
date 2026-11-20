package com.agent.sw.core.llm;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.core.model.LlmConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
@Slf4j
public class ImageDescriber {
    @Autowired
    private LlmConfigStore configStore;

    @Value("${agent.llm.timeout-ms:120000}")
    private int timeoutMs;
    private static final Set<String> SUPPORTED_FORMATS = Set.of("png", "jpeg", "jpg", "gif", "webp");

    public String describe(byte[] imageBytes,String format,String contextBefore,String contextAfter) {
        // 格式清洗 + 校验
        format = format == null ? "" : format.replace(".", "").toLowerCase();
        if (!SUPPORTED_FORMATS.contains(format)) {
            log.warn("[图片描述] 不支持的格式: {}，跳过", format);
            return null;
        }
        String b64= Base64.getEncoder().encodeToString(imageBytes);
        String before = contextBefore == null ? "" : contextBefore;
        String after  = contextAfter == null ? "" : contextAfter;
//        组装给模型发送的请求
        List<Map<String, Object>> content=List.of(
            Map.of("type","text","text","这张图片出现在以下文档中：\n" +
                    "\n" +
                    "【前文】\n" +
                    before +
                    "\n" +
                    "【后文】\n" +
                    after+
                    "\n" +
                    "请用 100-150字描述这张图片。\n" +
                    "如果图中有文字，请完整提取；如果有表格数据，用 Markdown 输出。\n"),
            Map.of("type", "image_url","image_url",Map.of("url","data:image/" + format + ";base64," + b64))
        );
        Map<String, Object> message = Map.of("role", "user", "content", content);
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        LlmConfig cfg = configStore.getChat();
        String model    = cfg.getModel();
        String baseUrl  = cfg.getBaseUrl();
        Double temperature = cfg.getTemperature();
        Integer maxTokens  = cfg.getMaxTokens();
        body.put("model", model);
        body.put("messages", List.of(message));
        body.put("max_tokens", maxTokens);
        String requestBodyJson = JSONUtil.toJsonStr(body);
        String jsonStr = JSONUtil.formatJsonStr(requestBodyJson);
//        发送请求
            try(HttpResponse response = HttpRequest.post(baseUrl + "/chat/completions")
                    .header("Authorization", "Bearer " + cfg.getApiKey())
                    .header("Content-Type", "application/json")
                    .charset(StandardCharsets.UTF_8)
                    .body(requestBodyJson)
                   .timeout(timeoutMs)
                    .execute()){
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
                JSONObject messageInfo = choices.getJSONObject(0).getJSONObject("message");
                if (messageInfo == null) {
                    throw new RuntimeException("响应无 message: " + response.body());
                }
                return messageInfo.getStr("content");

            }catch (Exception e){
                log.error("[图片描述] 调用失败", e);
                throw new RuntimeException("调用 LLM 失败: " + e.getMessage(), e);
            }
        }
    }
