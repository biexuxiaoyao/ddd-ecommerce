package com.example.dddecommerce.application.ai;

/**
 * AI 输出不合法（解析失败/字段缺失/置信度不足）。
 * 与"服务不可用"区分：这是模型的问题，不是网络的问题，重试未必有用。
 */
public class AiOutputInvalidException extends RuntimeException {

    public AiOutputInvalidException(String message) {
        super(message);
    }

    public AiOutputInvalidException(String message, Throwable cause) {
        super(message, cause);
    }
}
