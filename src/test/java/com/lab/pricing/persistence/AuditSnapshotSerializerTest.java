package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AuditSnapshotSerializerTest {

    @Test
    void serializesPricingInputsAsExactCurrencyStrings() {
        Currency eur = Currency.getInstance("EUR");
        Currency pln = Currency.getInstance("PLN");
        FxQuote quote =
                new FxQuote(eur, pln, new BigDecimal("4.20000000"),
                        Instant.parse("2026-12-20T14:00:00Z"), new BigDecimal("0.001"));
        OrderContext inputs =
                new OrderContext("snapshot-order", Bucket.TOURS,
                        List.of(
                                new OrderItem("tour-123", new Money(new BigDecimal("12.34"), eur),
                                        2, true)),
                        new BigDecimal("5"), new Money(new BigDecimal("1.00"), pln),
                        new BigDecimal("0.19"), false, quote, pln);
        AuditSnapshotSerializer serializer =
                new AuditSnapshotSerializer(JsonMapper.builder().build());

        String snapshot = serializer.serializeInputs(inputs);

        assertTrue(snapshot.contains("\"orderId\":\"snapshot-order\""));
        assertTrue(snapshot.contains("\"amount\":\"12.34\""));
        assertTrue(snapshot.contains("\"currency\":\"EUR\""));
        assertTrue(snapshot.contains("\"rate\":\"4.20000000\""));
        assertTrue(snapshot.contains("\"spread\":\"0.001\""));
    }
}
