package com.agent.sw.exception;

import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.validation.BindException;
import org.springframework.web.ErrorResponse;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

public final class ExceptionSupport {


//     处理抛出的异常
    public static ErrorInfo resolve(Exception exception) {
        // Spring MVC 的标准异常：保留它原有的 HTTP 状态。
        if (exception instanceof ErrorResponse response) {
            HttpStatusCode status = response.getStatusCode();


            String message = switch (status.value()) {
                case 400 -> "请求参数不正确";
                case 404 -> "请求的资源不存在";
                case 405 -> "不支持当前请求方式";
                case 413 -> "上传文件超过大小限制";
                case 415 -> "不支持当前请求内容类型";
                default -> "请求处理失败";
            };

            return new ErrorInfo(status, message);
        }

        //参数异常
        if (exception instanceof BindException
                || exception instanceof ConstraintViolationException) {
            return new ErrorInfo(
                    HttpStatus.BAD_REQUEST,
                    "请求参数校验失败"
            );
        }

        // Hutool、RuntimeException 等可能包装了真正的网络异常。
        Throwable cause = exception;

        while (cause != null) {
        if (cause instanceof LlmOutputLimitException limitException) {
    return new ErrorInfo(
            HttpStatus.BAD_GATEWAY,
            limitException.getMessage()
    );
}
            if (cause instanceof ConnectException) {
                return new ErrorInfo(
                        HttpStatus.BAD_GATEWAY,
                        "无法连接目标服务，请检查服务地址、网络和代理配置"
                );
            }

            //  超时异常
            if (cause instanceof SocketTimeoutException) {
                return new ErrorInfo(
                        HttpStatus.GATEWAY_TIMEOUT,
                        "请求目标服务超时，请稍后重试"
                );
            }


            if (cause instanceof UnknownHostException) {
                return new ErrorInfo(
                        HttpStatus.BAD_GATEWAY,
                        "无法解析服务域名，请检查服务地址和网络"
                );
            }

            cause = cause.getCause();
        }

        // 未预期异常：详细信息由后端日志记录。
        return new ErrorInfo(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "服务执行失败，请查看后端日志"
        );
    }
}