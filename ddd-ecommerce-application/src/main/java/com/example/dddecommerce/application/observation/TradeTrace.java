package com.example.dddecommerce.application.observation;

import org.slf4j.MDC;

import java.util.UUID;
import java.util.regex.Pattern;

public final class TradeTrace {

    public static final String HTTP_HEADER = "X-Trace-Id";
    public static final String KAFKA_HEADER = "trace-id";
    private static final String MDC_KEY = "traceId";
    private static final Pattern TRACE_ID = Pattern.compile("[0-9a-f]{32}");

    private TradeTrace() {
    }

    public static String current() {
        return MDC.get(MDC_KEY);
    }

    public static Scope open(String traceId) {
        String previous = current();
        String selected = valid(traceId) ? traceId : valid(previous) ? previous
                : UUID.randomUUID().toString().replace("-", "");
        MDC.put(MDC_KEY, selected);
        return () -> {
            if (previous == null) {
                MDC.remove(MDC_KEY);
            } else {
                MDC.put(MDC_KEY, previous);
            }
        };
    }

    private static boolean valid(String traceId) {
        return traceId != null && TRACE_ID.matcher(traceId).matches() && !traceId.equals("0".repeat(32));
    }

    @FunctionalInterface
    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
