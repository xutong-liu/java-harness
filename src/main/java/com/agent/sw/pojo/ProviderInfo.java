package com.agent.sw.pojo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class ProviderInfo {
    String provider;
    String baseUrl;
    String modelUrl;
    String protocol;
    List<String> fallbackModels;
}
