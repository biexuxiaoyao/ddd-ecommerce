package com.example.dddecommerce.application.ai;

/** AI 服务不可用（网络/限流/鉴权失败）：接口层应翻译为 503，并提示可重试。 */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public AiUnavailableException(String message) {
        super(message);
    }
}
