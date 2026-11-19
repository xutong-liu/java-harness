package com.agent.sw.core.model;

import lombok.Data;
import lombok.NoArgsConstructor;

/*
 * 模型配置（本地 SQLite 单行记录）
 */
@Data
@NoArgsConstructor
public class LlmConfig {
    private Integer id;
    private String biz;      // 业务名，空 = 全局
    private String slot;     // chat / embed / rerank
    private String provider;     // openai / anthropic / deepseek
    private String protocol;     // openai / anthropic
    private String baseUrl;
    private String model;
    private String apiKey;    //本地模型空着就行
    private Double temperature;
    private Integer maxTokens;
    private String updatedAt;
}
