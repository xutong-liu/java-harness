package com.agent.sw.core.llm;

import com.agent.sw.core.model.LlmConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 从 YAML 配置获取各类模型配置。
 */
@Component
public class LlmConfigStore {

    @Value("${agent.models.chat.base-url}")
    private String chatBaseUrl;
    @Value("${agent.models.chat.model}")
    private String chatModel;
    @Value("${agent.models.chat.api-key:}")
    private String chatApiKey;
    @Value("${agent.models.chat.temperature:0.3}")
    private Double chatTemperature;
    @Value("${agent.models.chat.max-tokens:8192}")
    private Integer chatMaxTokens;

    @Value("${agent.models.embedding.base-url}")
    private String embedBaseUrl;
    @Value("${agent.models.embedding.model}")
    private String embedModel;
    @Value("${agent.models.embedding.api-key:lm-studio}")
    private String embedApiKey;

    @Value("${agent.models.rerank.base-url:}")
    private String rerankBaseUrl;
    @Value("${agent.models.rerank.model:}")
    private String rerankModel;
    @Value("${agent.models.rerank.api-key:}")
    private String rerankApiKey;

    /**
     * 对话模型配置。
     */

    public LlmConfig getChat() {
        LlmConfig config = createConfig(
                ModelSlot.CHAT,
                chatBaseUrl,
                chatModel,
                chatApiKey
        );

        config.setTemperature(chatTemperature);
        config.setMaxTokens(chatMaxTokens);

        return config;
    }

    /**
     * 文本向量化模型配置。
     */
    public LlmConfig getEmbed() {
        return createConfig(
                ModelSlot.EMBED,
                embedBaseUrl,
                embedModel,
                embedApiKey
        );
    }

    /**
     * 重排模型配置，实际接入时再调用。
     */
    public LlmConfig getRerank() {
        return createConfig(
                ModelSlot.RERANK,
                rerankBaseUrl,
                rerankModel,
                rerankApiKey
        );
    }

    /**
     * 组装每类模型共用的配置字段。
     */
    private LlmConfig createConfig(
            String slot,
            String baseUrl,
            String model,
            String apiKey) {

        if (baseUrl == null || baseUrl.isBlank()
                || model == null || model.isBlank()) {
            throw new IllegalStateException(
                    slot + " 模型尚未配置，请检查 YAML 中的 agent.models 配置"
            );
        }

        LlmConfig config = new LlmConfig();
        config.setSlot(slot);
        config.setBaseUrl(baseUrl);
        config.setModel(model);
        config.setApiKey(apiKey);

        return config;
    }
}
