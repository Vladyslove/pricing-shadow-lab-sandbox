package com.lab.pricing.core.fx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.lab.pricing.core.model.FxQuote;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class FxRateCacheTest {

    @Test
    void storesFindsAndRemovesQuoteByCurrencyPair() {
        Currency eur = Currency.getInstance("EUR");
        Currency pln = Currency.getInstance("PLN");
        FxRateCache cache = new FxRateCache();
        FxQuote quote = quote(eur, pln, "4.20");

        cache.put(quote);

        assertEquals(quote, cache.get(eur, pln).orElseThrow());
        assertTrue(cache.get(pln, eur).isEmpty());

        cache.remove(eur, pln);

        assertTrue(cache.get(eur, pln).isEmpty());
    }

    @Test
    void replacementPublishesTheLatestImmutableSnapshot() {
        Currency eur = Currency.getInstance("EUR");
        Currency usd = Currency.getInstance("USD");
        FxRateCache cache = new FxRateCache();
        cache.put(quote(eur, usd, "1.10"));
        FxQuote updated = quote(eur, usd, "1.12");

        cache.put(updated);

        assertEquals(updated, cache.get(eur, usd).orElseThrow());
    }

    private static FxQuote quote(Currency from, Currency to, String rate) {
        return new FxQuote(from, to, new BigDecimal(rate), Instant.parse("2026-12-19T10:00:00Z"),
                BigDecimal.ZERO);
    }
}
