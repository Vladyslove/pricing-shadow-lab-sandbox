package com.lab.pricing.core.fx;

import com.lab.pricing.core.model.FxQuote;
import java.util.Currency;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.StampedLock;

public final class FxRateCache {

    private record CurrencyPair(Currency from, Currency to) {
        private CurrencyPair {
            Objects.requireNonNull(from, "from must not be null");
            Objects.requireNonNull(to, "to must not be null");
        }
    }

    private final StampedLock lock = new StampedLock();
    private volatile Map<CurrencyPair, FxQuote> quotes = Map.of();

    public Optional<FxQuote> get(Currency from, Currency to) {
        CurrencyPair pair = new CurrencyPair(from, to);
        long stamp = lock.tryOptimisticRead();
        Map<CurrencyPair, FxQuote> snapshot = quotes;
        FxQuote quote = snapshot.get(pair);
        if (lock.validate(stamp)) {
            return Optional.ofNullable(quote);
        }

        stamp = lock.readLock();
        try {
            return Optional.ofNullable(quotes.get(pair));
        } finally {
            lock.unlockRead(stamp);
        }
    }

    public void put(FxQuote quote) {
        Objects.requireNonNull(quote, "quote must not be null");
        long stamp = lock.writeLock();
        try {
            Map<CurrencyPair, FxQuote> updated = new HashMap<>(quotes);
            updated.put(new CurrencyPair(quote.from(), quote.to()), quote);
            quotes = Map.copyOf(updated);
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    public void remove(Currency from, Currency to) {
        CurrencyPair pair = new CurrencyPair(from, to);
        long stamp = lock.writeLock();
        try {
            Map<CurrencyPair, FxQuote> updated = new HashMap<>(quotes);
            updated.remove(pair);
            quotes = Map.copyOf(updated);
        } finally {
            lock.unlockWrite(stamp);
        }
    }
}
