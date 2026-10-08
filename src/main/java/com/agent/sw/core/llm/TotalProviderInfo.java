package com.agent.sw.core.llm;

import com.agent.sw.pojo.ProviderInfo;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

@Slf4j
public class TotalProviderInfo {
    public static final Map<String, ProviderInfo> PROVIDERS = Map.of(
            "deepseek", new ProviderInfo(
                    "deepseek",
                    "https://api.deepseek.com",
                    "https://api.deepseek.com/models",
                    "openai-compatible",
                    List.of(
                            "deepseek-chat",
                            "deepseek-reasoner"
                    )
            ),

            "qwen", new ProviderInfo(
                    "qwen",
                    "https://dashscope.aliyuncs.com/compatible-mode/v1",
                    "https://dashscope.aliyuncs.com/compatible-mode/v1/models",
                    "openai-compatible",
                    List.of(
                            "qwen-turbo",
                            "qwen-plus",
                            "qwen-max"
                    )
            ),

            "kimi", new ProviderInfo(
                    "kimi",
                    "https://api.moonshot.cn/v1",
                    "https://api.moonshot.cn/v1/models",
                    "openai-compatible",
                    List.of(
                            "moonshot-v1-8k",
                            "moonshot-v1-32k",
                            "moonshot-v1-128k"
                    )
            ),

            "glm", new ProviderInfo(
                    "glm",
                    "https://open.bigmodel.cn/api/paas/v4",
                    "https://open.bigmodel.cn/api/paas/v4/models",
                    "openai-compatible",
                    List.of(
                            "glm-4",
                            "glm-4-air",
                            "glm-4-flash"
                    )
            ),

            "minimax", new ProviderInfo(
                    "minimax",
                    "https://api.minimaxi.com/v1",
                    "https://api.minimaxi.com/v1/models",
                    "openai-compatible",
                    List.of(
                            "MiniMax-Text-01",
                            "MiniMax-01"
                    )
            ),

            "doubao", new ProviderInfo(
                    "doubao",
                    "https://ark.cn-beijing.volces.com/api/v3",
                    "https://ark.cn-beijing.volces.com/api/v3/models",
                    "openai-compatible",
                    List.of(
                            "doubao-pro-32k",
                            "doubao-lite-32k",
                            "doubao-pro-128k"
                    )
            )
    );
}
