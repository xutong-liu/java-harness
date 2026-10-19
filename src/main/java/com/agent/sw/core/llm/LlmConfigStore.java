package com.agent.sw.core.llm;

import com.agent.sw.constant.GlobalConstant;
import com.agent.sw.core.model.LlmConfig;
import org.springframework.stereotype.Component;

/**
 * 从后端全局配置获取各类模型配置。
 */
@Component
public class LlmConfigStore {

    /**
     * 对话模型配置。
     */

    public LlmConfig getChat() {
        LlmConfig config = createConfig(
                "chat",
                GlobalConstant.CHAT_BASE_URL,
                GlobalConstant.CHAT_MODEL,
                GlobalConstant.CHAT_API_KEY
        );

        config.setTemperature(GlobalConstant.CHAT_TEMPERATURE);
        config.setMaxTokens(GlobalConstant.CHAT_MAX_TOKENS);

        return config;
    }

    /**
     * 文本向量化模型配置。
     */
    public LlmConfig getEmbed() {
        return createConfig(
                "embed",
                GlobalConstant.EMBED_BASE_URL,
                GlobalConstant.EMBED_MODEL,
                GlobalConstant.EMBED_API_KEY
        );
    }

    /**
     * 重排模型配置，实际接入时再调用。
     */
    public LlmConfig getRerank() {
        return createConfig(
                "rerank",
                GlobalConstant.RERANK_BASE_URL,
                GlobalConstant.RERANK_MODEL,
                GlobalConstant.RERANK_API_KEY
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
                    slot + " 模型尚未配置，请检查 GlobalConstant"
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