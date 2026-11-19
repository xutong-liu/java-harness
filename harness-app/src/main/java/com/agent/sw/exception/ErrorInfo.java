package com.agent.sw.exception;

import org.springframework.http.HttpStatusCode;

public record ErrorInfo(
            HttpStatusCode status,
            String message
    ) {}