package com.lab.pricing.core.shadow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.PriceBreakdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class AsyncShadowExecutorTest {

    @Test
    void rejectsInvalidWorkerAndBulkheadSizes() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AsyncShadowExecutor(0, 1, ignored -> {
                }));
        assertThrows(
                IllegalArgumentException.class,
                () -> new AsyncShadowExecutor(1, 0, ignored -> {
                }));
    }

    @Test
    void fullBulkheadDoesNotChangeThePrimaryCheckoutResult() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch completed = new CountDownLatch(1);
        AsyncShadowExecutor shadow = new AsyncShadowExecutor(1, 1, exception -> {
            throw exception;
        });
        try {
            String firstResult = shadow.execute("checkout-approved", () -> {
                started.countDown();
                await(release);
                completed.countDown();
                return diff(DiffType.MATCH);
            }, "trace-first");
            assertEquals("checkout-approved", firstResult);
            assertTrue(started.await(2, TimeUnit.SECONDS));

            String saturatedResult =
                    shadow.execute(
                            "checkout-still-approved",
                            () -> diff(DiffType.LOGIC_BUG),
                            "trace-second");

            assertEquals("checkout-still-approved", saturatedResult);
            assertEquals(1, shadow.skippedCount());
            release.countDown();
            assertTrue(completed.await(2, TimeUnit.SECONDS));
            awaitCount(shadow, DiffType.MATCH, 1);
            assertEquals(1, shadow.count(DiffType.MATCH));
            assertEquals(0, shadow.count(DiffType.LOGIC_BUG));
        } finally {
            release.countDown();
            shadow.close();
        }
    }

    @Test
    void propagatesTraceIdToShadowWorkerAndCountsItsDiff() throws Exception {
        CompletableFuture<String> observedTrace = new CompletableFuture<>();
        AsyncShadowExecutor shadow = new AsyncShadowExecutor(1, 2, exception -> {
            throw exception;
        });
        try {
            String primaryResult = shadow.execute("primary-result", () -> {
                observedTrace.complete(TraceContext.currentTraceId());
                return diff(DiffType.FX_SKEW);
            }, "trace-123");

            assertEquals("primary-result", primaryResult);
            assertEquals("trace-123", observedTrace.get(2, TimeUnit.SECONDS));
            assertNull(TraceContext.currentTraceId());
            awaitCount(shadow, DiffType.FX_SKEW, 1);
            assertEquals(1, shadow.count(DiffType.FX_SKEW));
        } finally {
            shadow.close();
        }
    }

    @Test
    void reportsShadowCalculationFailuresToTheProvidedHandler() throws Exception {
        CompletableFuture<RuntimeException> reported = new CompletableFuture<>();
        AsyncShadowExecutor shadow = new AsyncShadowExecutor(1, 1, reported::complete);
        try {
            shadow.execute("primary-result", () -> {
                throw new IllegalStateException("shadow failed");
            }, "trace-error");

            assertEquals("shadow failed", reported.get(2, TimeUnit.SECONDS).getMessage());
            assertEquals(1, shadow.failureCount());
        } finally {
            shadow.close();
        }
    }

    @Test
    void reportsExecutorRejectionWithoutChangingPrimaryResult() {
        CompletableFuture<RuntimeException> reported = new CompletableFuture<>();
        AsyncShadowExecutor shadow = new AsyncShadowExecutor(1, 1, reported::complete);
        shadow.close();

        String result =
                shadow.execute("checkout-result", () -> diff(DiffType.MATCH), "trace-closed");

        assertEquals("checkout-result", result);
        assertEquals(1, shadow.skippedCount());
        assertEquals(1, shadow.failureCount());
        assertTrue(reported.join() instanceof java.util.concurrent.RejectedExecutionException);
    }

    private static ShadowDiff diff(DiffType type) {
        PriceBreakdown breakdown =
                new PriceBreakdown(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ONE,
                        BigDecimal.ONE, RoundingMode.HALF_EVEN, "test-v1");
        return new ShadowDiff(type, BigDecimal.ZERO, BigDecimal.ZERO, breakdown, breakdown, "test");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(2, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for test latch.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for test latch.", exception);
        }
    }

    private static void awaitCount(AsyncShadowExecutor executor, DiffType type, long expected)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        while (executor.count(type) != expected && System.nanoTime() < deadline) {
            TimeUnit.MILLISECONDS.sleep(5);
        }
        assertEquals(expected, executor.count(type));
    }
}
