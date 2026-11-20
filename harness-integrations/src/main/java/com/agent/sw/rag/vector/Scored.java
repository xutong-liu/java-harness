package com.agent.sw.rag.vector;

import java.util.Map;

public record Scored(String text, Map<String, Object> metadata,
                     String source, double similarity)
{

}
