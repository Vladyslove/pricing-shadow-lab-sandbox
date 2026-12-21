package com.lab.pricing.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.shadow.DiffType;
import com.lab.pricing.core.shadow.ShadowComparator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PriceReconciliationProcessorTest {

    private final PriceReconciliationProcessor processor =
            new PriceReconciliationProcessor(new ShadowComparator());

    @Test
    void classifiesAnomalousLegacyInputAndPreservesTheExplanation() {
        PriceReconciliationCandidate candidate =
                candidate("100.00", "90.00", true, "legacy row needs review");

        PriceReconciliationResult result = processor.process(candidate);

        assertEquals(DiffType.DATA_DIRTINESS, result.diffType());
        assertEquals("Legacy input anomaly: legacy row needs review", result.note());
        assertEquals(0, new BigDecimal("10.00").compareTo(result.absDelta()));
        assertEquals(0, new BigDecimal("0.1").compareTo(result.relDelta()));
    }

    @Test
    void rejectsAnomalyWithoutAnExplanation() {
        assertThrows(
                IllegalArgumentException.class,
                () -> candidate("100.00", "90.00", true, null));
    }

    private PriceReconciliationCandidate candidate(
            String legacyTotal,
            String nextTotal,
            boolean anomaly,
            String anomalyNote) {
        return new PriceReconciliationCandidate(UUID.randomUUID(), 1, "reconciliation-order",
                Bucket.TOURS, "EUR", side(legacyTotal, "legacy-v1"), side(nextTotal, "pricing-v1"),
                anomaly, anomalyNote);
    }

    private PriceReconciliationCandidate.PriceSide side(String total, String ruleVersion) {
        return new PriceReconciliationCandidate.PriceSide(new BigDecimal(total), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ONE, new BigDecimal(total), RoundingMode.HALF_UP,
                ruleVersion);
    }
}
