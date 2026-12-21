package com.lab.pricing.core.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RoundingDriftTest {

    private static final int CONVERSIONS_PER_CURRENCY = 10_000;
    private static final MathContext REFERENCE_CONTEXT = MathContext.DECIMAL128;

    @Test
    void comparesCumulativeRoundingDriftForThreeFxPairs() {
        List<FxCase> cases =
                List.of(
                        new FxCase("PLN", "4.25"),
                        new FxCase("USD", "1.10"),
                        new FxCase("GBP", "0.85"));
        boolean foundRoundingModeDifference = false;

        for (FxCase fxCase : cases) {
            Drift drift = measureDrift(fxCase);
            assertEquals(CONVERSIONS_PER_CURRENCY, drift.conversionCount());
            assertTrue(drift.referenceTotal().scale() >= 12);
            assertTrue(drift.halfEvenAbsoluteError().signum() > 0);
            assertTrue(drift.halfUpAbsoluteError().signum() > 0);
            foundRoundingModeDifference |=
                    drift.halfEvenTotal().compareTo(drift.halfUpTotal()) != 0;
        }

        assertTrue(foundRoundingModeDifference);
    }

    private Drift measureDrift(FxCase fxCase) {
        Random random = new Random(20261220L + fxCase.currencyCode().hashCode());
        int scale = Currency.getInstance(fxCase.currencyCode()).getDefaultFractionDigits();
        BigDecimal rate = new BigDecimal(fxCase.rate());
        BigDecimal halfEvenTotal = BigDecimal.ZERO;
        BigDecimal halfUpTotal = BigDecimal.ZERO;
        BigDecimal referenceTotal = BigDecimal.ZERO;
        BigDecimal halfEvenAbsoluteError = BigDecimal.ZERO;
        BigDecimal halfUpAbsoluteError = BigDecimal.ZERO;

        for (int index = 0; index < CONVERSIONS_PER_CURRENCY; index++) {
            BigDecimal euros = BigDecimal.valueOf(random.nextInt(1, 100_001), 2);
            BigDecimal exact = euros.multiply(rate, REFERENCE_CONTEXT);
            BigDecimal reference = exact.setScale(12, RoundingMode.HALF_EVEN);
            BigDecimal halfEven = exact.setScale(scale, RoundingMode.HALF_EVEN);
            BigDecimal halfUp = exact.setScale(scale, RoundingMode.HALF_UP);

            referenceTotal = referenceTotal.add(reference);
            halfEvenTotal = halfEvenTotal.add(halfEven);
            halfUpTotal = halfUpTotal.add(halfUp);
            halfEvenAbsoluteError = halfEvenAbsoluteError.add(halfEven.subtract(reference).abs());
            halfUpAbsoluteError = halfUpAbsoluteError.add(halfUp.subtract(reference).abs());
        }

        return new Drift(CONVERSIONS_PER_CURRENCY, halfEvenTotal, halfUpTotal, referenceTotal,
                halfEvenAbsoluteError, halfUpAbsoluteError);
    }

    private record FxCase(String currencyCode, String rate) {
    }

    private record Drift(int conversionCount, BigDecimal halfEvenTotal, BigDecimal halfUpTotal,
            BigDecimal referenceTotal, BigDecimal halfEvenAbsoluteError,
            BigDecimal halfUpAbsoluteError) {
    }
}
