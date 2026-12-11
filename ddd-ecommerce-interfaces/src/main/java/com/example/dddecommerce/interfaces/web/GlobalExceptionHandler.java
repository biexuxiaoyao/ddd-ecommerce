package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.access.CommerceAccessDenied;
import com.example.dddecommerce.application.ai.AiOutputInvalidException;
import com.example.dddecommerce.application.ai.AiUnavailableException;
import com.example.dddecommerce.application.order.CheckoutConflictException;
import com.example.dddecommerce.domain.shared.DomainException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理——接口层的职责：把【领域异常】翻译成 HTTP 语义。
 * 业务异常统一 400；领域层的语义在此处才被翻译成协议细节。
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler({CannotCreateTransactionException.class, DataAccessResourceFailureException.class})
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ApiResponse<Void> handleDatabaseUnavailable(Exception error) {
        log.warn("交易数据服务暂不可用", error);
        return ApiResponse.fail("交易数据服务暂不可用，请稍后重试");
    }

    @ExceptionHandler(CommerceAccessDenied.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ApiResponse<Void> handleAccessDenied(CommerceAccessDenied error) {
        return ApiResponse.fail(error.getMessage());
    }

    @ExceptionHandler(CheckoutConflictException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiResponse<Void> handleCheckoutConflict(CheckoutConflictException e) {
        return ApiResponse.fail(e.getMessage());
    }

    @ExceptionHandler(DomainException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> handleDomainException(DomainException e) {
        return ApiResponse.fail(e.getMessage());
    }

    /** AI 服务不可用：可重试，返回 503。 */
    @ExceptionHandler(AiUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ApiResponse<Void> handleAiUnavailable(AiUnavailableException e) {
        return ApiResponse.fail("AI 服务暂时不可用，请稍后重试: " + e.getMessage());
    }

    /** AI 输出不合法：不是网络问题，重试前应先调整提示词/模型。 */
    @ExceptionHandler(AiOutputInvalidException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public ApiResponse<Void> handleAiOutputInvalid(AiOutputInvalidException e) {
        return ApiResponse.fail("AI 输出未通过校验: " + e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> handleUnexpected(Exception e) {
        log.error("请求处理失败", e);
        return ApiResponse.fail("服务器内部错误");
    }
}
