package com.agent.sw.properties;


import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "agent.embedding")
@Data
@NoArgsConstructor
public class AgentTextProperties {
    private String baseUrl;
    private String model;
}
