package com.lab.pricing.batch;

import com.lab.pricing.core.shadow.DiffType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record PriceReconciliationResult(UUID candidateId, long sourceVersion, String orderId,
        String currencyCode, DiffType diffType, BigDecimal absDelta, BigDecimal relDelta,
        BigDecimal legacyTotal, BigDecimal nextTotal, String note, Instant processedAt) {

    public PriceReconciliationResult {
        Objects.requireNonNull(candidateId, "candidateId must not be null");
        Objects.requireNonNull(orderId, "orderId must not be null");
        Objects.requireNonNull(currencyCode, "currencyCode must not be null");
        Objects.requireNonNull(diffType, "diffType must not be null");
        Objects.requireNonNull(absDelta, "absDelta must not be null");
        Objects.requireNonNull(relDelta, "relDelta must not be null");
        Objects.requireNonNull(legacyTotal, "legacyTotal must not be null");
        Objects.requireNonNull(nextTotal, "nextTotal must not be null");
        Objects.requireNonNull(note, "note must not be null");
        Objects.requireNonNull(processedAt, "processedAt must not be null");
    }
}
