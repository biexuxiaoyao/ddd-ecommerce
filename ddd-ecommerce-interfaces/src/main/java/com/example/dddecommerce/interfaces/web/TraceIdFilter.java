package com.example.dddecommerce.interfaces.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/** 将 HTTP 入口的 traceId 放进同步调用链的日志上下文。 */
@Component
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Pattern TRACE_PARENT = Pattern.compile("00-([0-9a-f]{32})-([0-9a-f]{16})-[0-9a-f]{2}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String traceId = resolveTraceId(request.getHeader("traceparent"));
        response.setHeader("X-Trace-Id", traceId);
        try (var ignored = MDC.putCloseable("traceId", traceId)) {
            chain.doFilter(request, response);
        }
    }

    private String resolveTraceId(String header) {
        if (header != null) {
            var matcher = TRACE_PARENT.matcher(header);
            if (matcher.matches() && !matcher.group(1).equals("0".repeat(32))
                    && !matcher.group(2).equals("0".repeat(16))) {
                return matcher.group(1);
            }
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}
