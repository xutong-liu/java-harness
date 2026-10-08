package com.agent.sw.util;

import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.agent.sw.core.llm.TotalProviderInfo;
import com.agent.sw.pojo.ProviderInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@Slf4j
public class ModelListUtil {
    /*
        * 列举对应厂商的模型
        * @param 厂商名字、厂商对应的baseUrl
        * @return
        * */
    public List<String> getModelListName(String provider,String apiKey){
        ProviderInfo providerInfo = TotalProviderInfo.PROVIDERS.get(provider);
//        查看目前支持的厂商
        if(providerInfo==null){
            throw new IllegalArgumentException("不支持的厂商：" + provider);
        }
        try {
            List<String> models = switch (providerInfo.getProtocol()) {
                case "openai-compatible" ->
                        fetchOpenAiCompatibleModels(providerInfo, apiKey);
                default ->
                        throw new IllegalArgumentException(
                                "暂不支持的协议：" + providerInfo.getProtocol());
            };
            // 只过滤千问；其他厂商保持原列表
            if ("qwen".equalsIgnoreCase(provider)) {
                models = models.stream()
                        .filter(model -> model.toLowerCase(java.util.Locale.ROOT)
                                .startsWith("qwen"))
                        .toList();
            }

            if (!models.isEmpty()) {
                return models;
            }

            log.warn("厂商 {} 的动态模型列表为空，使用内置兜底列表", provider);
        } catch (Exception e) {
            // 不要把 apiKey 放进日志
            log.warn("获取厂商 {} 的模型列表失败，使用内置兜底列表：{}",
                    provider, e.getMessage());
        }
        return providerInfo.getFallbackModels();
    }
    /*
     * openAi类厂商拿取模型名字
     * @param
     * @return
     * */
    private List<String> fetchOpenAiCompatibleModels(ProviderInfo providerInfo, String apiKey){
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("API Key 不能为空");
        }
//        首先判断是否有modelUrl
        if (providerInfo.getModelUrl() == null || providerInfo.getModelUrl().isBlank()) {
            throw new IllegalArgumentException("未配置模型列表 URL");
        }
//        有则直接发送请求
        try (HttpResponse response = HttpRequest.get(providerInfo.getModelUrl())
                .header("Authorization", "Bearer " + apiKey)
                .header("Accept", "application/json")
                .timeout(15_000)
                .execute()) {
            if (!response.isOk()) {
                throw new IllegalStateException(
                        "模型列表接口返回 HTTP " + response.getStatus());
            }
            return parseModelIds(response.body());
        }
    }
    /**
     * 兼容几种常见的模型列表响应结构：
     * data[].id、models[].slug/id、output.models[].model
     */
    private List<String> parseModelIds(String body) {
        JSONObject root = JSONUtil.parseObj(body);
        List<String> result = new ArrayList<>();

        // OpenAI 风格：{"data":[{"id":"..."}]}
        JSONArray data = root.getJSONArray("data");
        addFieldValues(data, result, "id");

        // 目录风格：{"models":[{"slug":"..."}]} 或 {"models":[{"id":"..."}]}
        JSONArray models = root.getJSONArray("models");
        if (result.isEmpty()) {
            addFieldValues(models, result, "slug", "id");
        }

        // 阿里云百炼目录风格：{"output":{"models":[{"model":"..."}]}}
        JSONObject output = root.getJSONObject("output");
        if (result.isEmpty() && output != null) {
            addFieldValues(output.getJSONArray("models"), result, "model");
        }

        if (result.isEmpty()) {
            throw new IllegalStateException("响应中没有识别到模型 ID");
        }

        return result.stream().distinct().toList();
    }

    private void addFieldValues(
            JSONArray entries,
            List<String> result,
            String... fieldNames
    ) {
        if (entries == null) {
            return;
        }

        for (Object entry : entries) {
            if (!(entry instanceof JSONObject model)) {
                continue;
            }

            for (String fieldName : fieldNames) {
                String value = model.getStr(fieldName);
                if (value != null && !value.isBlank()) {
                    result.add(value);
                    break;
                }
            }
        }
    }
}
