package com.lab.pricing.batch;

import com.lab.pricing.persistence.PricingEngineClient;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.stereotype.Component;

@Component
public class PriceReconciliationProcessor
        implements
            ItemProcessor<PriceReconciliationCandidate, PriceReconciliationResult> {

    private final PricingEngineClient pricingEngineClient;

    public PriceReconciliationProcessor(PricingEngineClient pricingEngineClient) {
        this.pricingEngineClient =
                Objects.requireNonNull(pricingEngineClient, "pricingEngineClient must not be null");
    }

    @Override
    public PriceReconciliationResult process(PriceReconciliationCandidate candidate) {
        Objects.requireNonNull(candidate, "candidate must not be null");
        List<String> anomalies =
                candidate.legacyInputAnomaly() ? List.of(candidate.anomalyNote()) : List.of();
        var diff =
                pricingEngineClient.compareBreakdowns(
                        candidate.legacy().toBreakdown(),
                        candidate.next().toBreakdown(),
                        anomalies);
        return new PriceReconciliationResult(candidate.id(), candidate.sourceVersion(),
                candidate.orderId(), candidate.currencyCode(), diff.type(), diff.absDelta(),
                diff.relDelta(), candidate.legacy().finalTotal(), candidate.next().finalTotal(),
                diff.note(), Instant.now());
    }
}
