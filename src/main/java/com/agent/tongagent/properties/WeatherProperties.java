package com.agent.tongagent.properties;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "weather")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class WeatherProperties {
    private String apiKey;
}
