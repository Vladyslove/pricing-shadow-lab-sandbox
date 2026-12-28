package com.lab.pricing.workflow;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class WorkflowTelemetry {

    private static final String DELIVERY_COUNTER = "pricing.workflow.deliveries";
    private static final String QUEUE_AGE_TIMER = "pricing.workflow.queue.age";
    private static final String PROCESSING_TIMER = "pricing.workflow.processing.duration";
    private static final String OUTBOX_PUBLISH_TIMER = "pricing.workflow.outbox.publish";

    private final MeterRegistry meterRegistry;
    private final ObservationRegistry observationRegistry;

    public WorkflowTelemetry(MeterRegistry meterRegistry, ObservationRegistry observationRegistry) {
        this.meterRegistry =
                Objects.requireNonNull(meterRegistry, "meterRegistry must not be null");
        this.observationRegistry =
                Objects.requireNonNull(observationRegistry, "observationRegistry must not be null");
    }

    public Observation startDeliveryObservation() {
        return Observation
                .createNotStarted("pricing.workflow.delivery.operation", observationRegistry)
                .start();
    }

    public Observation startOutboxPublishObservation() {
        return Observation
                .createNotStarted("pricing.workflow.outbox.publish.operation", observationRegistry)
                .start();
    }

    public void recordDelivery(DeliveryOutcome outcome) {
        Counter.builder(DELIVERY_COUNTER).tag("outcome", outcome.metricValue())
                .register(meterRegistry).increment();
    }

    public void recordQueueAge(Duration age) {
        Timer.builder(QUEUE_AGE_TIMER)
                .serviceLevelObjectives(
                        Duration.ofMillis(250),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(5),
                        Duration.ofSeconds(30),
                        Duration.ofMinutes(5))
                .register(meterRegistry).record(nonNegative(age));
    }

    public void recordProcessing(Duration duration, ProcessingOutcome outcome) {
        Timer.builder(PROCESSING_TIMER).tag("outcome", outcome.metricValue())
                .serviceLevelObjectives(
                        Duration.ofMillis(50),
                        Duration.ofMillis(100),
                        Duration.ofMillis(250),
                        Duration.ofSeconds(1),
                        Duration.ofSeconds(5))
                .register(meterRegistry).record(nonNegative(duration));
    }

    public void recordOutboxPublish(Duration duration, PublishOutcome outcome) {
        Timer.builder(OUTBOX_PUBLISH_TIMER).tag("outcome", outcome.metricValue())
                .serviceLevelObjectives(
                        Duration.ofMillis(10),
                        Duration.ofMillis(50),
                        Duration.ofMillis(100),
                        Duration.ofMillis(500),
                        Duration.ofSeconds(2))
                .register(meterRegistry).record(nonNegative(duration));
    }

    private static Duration nonNegative(Duration duration) {
        Objects.requireNonNull(duration, "duration must not be null");
        return duration.isNegative() ? Duration.ZERO : duration;
    }

    public enum DeliveryOutcome {
        STARTED, SUCCEEDED, FAILED, DEFERRED, BUSY, DUPLICATE, DEAD_LETTERED;

        public String metricValue() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum ProcessingOutcome {
        SUCCEEDED, FAILED;

        public String metricValue() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public enum PublishOutcome {
        PUBLISHED, FAILED;

        public String metricValue() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
