package com.lab.pricing.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PriceUpdateAvroCodecTest {

    private final PriceUpdateAvroCodec codec = new PriceUpdateAvroCodec();

    @Test
    void roundTripsAvroEventWithoutConvertingMoneyThroughFloatingPoint() {
        PriceUpdateEvent event =
                new PriceUpdateEvent("event-001", "museum-ticket", new BigDecimal("19.00"), "EUR",
                        7, Instant.parse("2026-12-20T14:00:00Z"));

        PriceUpdateEvent decoded = codec.decode(codec.encode(event));

        assertEquals(event.eventId(), decoded.eventId());
        assertEquals(event.sku(), decoded.sku());
        assertEquals(0, event.amount().compareTo(decoded.amount()));
        assertEquals(event.currencyCode(), decoded.currencyCode());
        assertEquals(event.version(), decoded.version());
        assertEquals(event.occurredAt(), decoded.occurredAt());
    }

    @Test
    void rejectsInvalidPriceEvents() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new PriceUpdateEvent("event-002", "sku", new BigDecimal("1.001"), "EUR", 1,
                        Instant.now()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PriceUpdateEvent("event-003", "sku", new BigDecimal("-0.01"), "EUR", 1,
                        Instant.now()));
        assertThrows(
                IllegalArgumentException.class,
                () -> new PriceUpdateEvent("event-004", "sku", BigDecimal.ONE, "EUR", -1,
                        Instant.now()));
    }

    @Test
    void rejectsMalformedAvroPayloads() {
        assertThrows(IllegalArgumentException.class, () -> codec.decode(new byte[]{1, 2, 3}));
    }
}
