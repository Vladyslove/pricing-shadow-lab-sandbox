package com.lab.pricing.core.shadow;

import java.util.Objects;

public final class TraceContext {

    private static final ThreadLocal<String> TRACE_ID = new ThreadLocal<>();

    private TraceContext() {
    }

    public static String currentTraceId() {
        return TRACE_ID.get();
    }

    public static void runWithTraceId(String traceId, Runnable action) {
        Objects.requireNonNull(traceId, "traceId must not be null");
        Objects.requireNonNull(action, "action must not be null");
        String previousTraceId = TRACE_ID.get();
        TRACE_ID.set(traceId);
        try {
            action.run();
        } finally {
            if (previousTraceId == null) {
                TRACE_ID.remove();
            } else {
                TRACE_ID.set(previousTraceId);
            }
        }
    }
}
