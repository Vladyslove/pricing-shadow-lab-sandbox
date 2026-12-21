package com.lab.pricing.core.shadow;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class AsyncShadowExecutor implements AutoCloseable {

    private final ExecutorService executor;
    private final Semaphore bulkhead;
    private final Map<DiffType, LongAdder> diffCounters = new EnumMap<>(DiffType.class);
    private final LongAdder skippedCount = new LongAdder();
    private final LongAdder failureCount = new LongAdder();
    private final Consumer<RuntimeException> failureHandler;

    public AsyncShadowExecutor(int workerCount, int maxInFlight,
            Consumer<RuntimeException> failureHandler) {
        if (workerCount <= 0) {
            throw new IllegalArgumentException("workerCount must be greater than zero.");
        }
        if (maxInFlight <= 0) {
            throw new IllegalArgumentException("maxInFlight must be greater than zero.");
        }
        this.executor = Executors.newFixedThreadPool(workerCount);
        this.bulkhead = new Semaphore(maxInFlight);
        this.failureHandler =
                Objects.requireNonNull(failureHandler, "failureHandler must not be null");
        for (DiffType type : DiffType.values()) {
            diffCounters.put(type, new LongAdder());
        }
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }

    public <T> T execute(T primaryResult, Supplier<ShadowDiff> shadowCalculation, String traceId) {
        Objects.requireNonNull(shadowCalculation, "shadowCalculation must not be null");
        Objects.requireNonNull(traceId, "traceId must not be null");

        if (!bulkhead.tryAcquire()) {
            skippedCount.increment();
            return primaryResult;
        }

        try {
            executor.execute(() -> runShadow(shadowCalculation, traceId));
        } catch (RejectedExecutionException exception) {
            bulkhead.release();
            skippedCount.increment();
            failureCount.increment();
            failureHandler.accept(exception);
        }
        return primaryResult;
    }

    public long count(DiffType type) {
        return diffCounters.get(Objects.requireNonNull(type, "type must not be null")).sum();
    }

    public long skippedCount() {
        return skippedCount.sum();
    }

    public long failureCount() {
        return failureCount.sum();
    }

    private void runShadow(Supplier<ShadowDiff> shadowCalculation, String traceId) {
        try {
            TraceContext.runWithTraceId(traceId, () -> {
                ShadowDiff diff =
                        Objects.requireNonNull(
                                shadowCalculation.get(),
                                "shadow calculation must return a diff");
                diffCounters.get(diff.type()).increment();
            });
        } catch (RuntimeException exception) {
            failureCount.increment();
            failureHandler.accept(exception);
        } finally {
            bulkhead.release();
        }
    }
}
