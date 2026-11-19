package com.agent.sw.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {


    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleException(
            Exception exception
    ) {

        // 返回异常，到这里统一处理
        ErrorInfo error =
                ExceptionSupport.resolve(exception);


        if (error.status().is5xxServerError()) {
            log.error("HTTP 请求执行失败", exception);
        } else {
            log.warn("HTTP 请求被拒绝：{}", exception.toString());
        }


        return ResponseEntity
                .status(error.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.<String, Object>of(
                        "status", error.status().value(),
                        "error", error.message()
                ));
    }
}