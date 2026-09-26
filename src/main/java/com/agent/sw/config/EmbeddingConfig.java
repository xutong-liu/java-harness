package com.agent.sw.config;

import com.agent.sw.properties.AgentTextProperties;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EmbeddingConfig {
    @Bean
    public EmbeddingModel embeddingModel(AgentTextProperties props) {

        OpenAiApi api= OpenAiApi.builder()
                .baseUrl(props.getBaseUrl())
                .apiKey("lm-studio")
                .build();
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .model(props.getModel())
                .build();
        
     return new OpenAiEmbeddingModel(api, MetadataMode.EMBED, options);
    }
}
