package com.example.dddecommerce.interfaces.web;

import com.example.dddecommerce.application.protection.TradeAdmission;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Profile("trade-protection")
@Configuration
class TradeAdmissionWebConfiguration implements WebMvcConfigurer, HandlerInterceptor {

    private final TradeAdmission admission;
    private final ObjectMapper json;

    TradeAdmissionWebConfiguration(TradeAdmission admission, ObjectMapper json) {
        this.admission = admission;
        this.json = json;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        var limit = method.getMethodAnnotation(TradeLimited.class);
        if (limit == null) {
            return true;
        }
        var decision = admission.tryAdmit(limit.value());
        if (decision.result() == TradeAdmission.Result.ALLOWED) {
            return true;
        }
        boolean limited = decision.result() == TradeAdmission.Result.LIMITED;
        response.setStatus(limited ? HttpStatus.TOO_MANY_REQUESTS.value() : HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(decision.retryAfterSeconds()));
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        json.writeValue(response.getOutputStream(), ApiResponse.fail(limited ? "交易请求过多，请稍后重试" : "交易入口暂不可用"));
        return false;
    }
}
