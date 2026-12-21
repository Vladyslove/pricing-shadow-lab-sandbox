package com.lab.pricing.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.lab.pricing.core.pricing.NewPricingService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class PriceAuditExplainabilityTest {

    @Test
    void auditCapturesInputsRulesFxAndReproducibleFinalPrice() {
        Currency eur = Currency.getInstance("EUR");
        Currency pln = Currency.getInstance("PLN");
        FxQuote fxQuote =
                new FxQuote(eur, pln, new BigDecimal("4.20"), Instant.parse("2026-12-19T10:00:00Z"),
                        new BigDecimal("0.001"));
        OrderContext inputs =
                new OrderContext("auditable-order", Bucket.EXCURSIONS,
                        List.of(
                                new OrderItem("museum-ticket",
                                        new Money(new BigDecimal("20.00"), eur), 2, true)),
                        new BigDecimal("10"), new Money(new BigDecimal("1.00"), pln),
                        new BigDecimal("0.23"), false, fxQuote, pln);
        NewPricingService service =
                new NewPricingService(RoundingMode.HALF_EVEN, RoundingContract.CART_LEVEL,
                        "pricing-audit-v1");

        NewPricingService.PricingResult result = service.price(inputs);
        NewPricingService.PricingResult reproduced = service.reproduce(result.auditRecord());

        assertEquals("pricing-audit-v1", result.auditRecord().ruleVersion());
        assertEquals(inputs, result.auditRecord().inputs());
        assertEquals(fxQuote, result.auditRecord().fxQuote());
        assertEquals(RoundingContract.CART_LEVEL, result.auditRecord().roundingContract());
        assertEquals(
                0,
                result.breakdown().finalTotal().compareTo(reproduced.breakdown().finalTotal()));
        assertThrows(
                UnsupportedOperationException.class,
                () -> result.auditRecord().appliedAdjustments().add("MUTATION"));
    }
}
