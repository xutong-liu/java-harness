package com.agent.sw.config;

import com.agent.sw.core.llm.LlmConfigStore;
import com.agent.sw.core.model.LlmConfig;
import com.agent.sw.properties.AgentTextProperties;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EmbeddingConfig {
    @Autowired
    LlmConfigStore configStore;

    @Bean
    public EmbeddingModel embeddingModel(AgentTextProperties props) {


        LlmConfig config = configStore.getEmbed();

        OpenAiApi api= OpenAiApi.builder()
                .baseUrl(config.getBaseUrl())
                .apiKey(config.getApiKey())
                .build();

        OpenAiEmbeddingOptions options =
                OpenAiEmbeddingOptions.builder()
                .model(config.getModel())
                .build();

     return new OpenAiEmbeddingModel(api, MetadataMode.EMBED, options);
    }
}
