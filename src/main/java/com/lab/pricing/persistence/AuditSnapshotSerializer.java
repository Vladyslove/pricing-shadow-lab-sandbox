package com.lab.pricing.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class AuditSnapshotSerializer {

    private final ObjectMapper objectMapper;

    public AuditSnapshotSerializer(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    public String serializeInputs(OrderContext inputs) {
        Objects.requireNonNull(inputs, "inputs must not be null");
        List<ItemSnapshot> items = inputs.items().stream().map(this::itemSnapshot).toList();
        MoneySnapshot fixedDiscount =
                inputs.fixedDiscount() == null ? null : moneySnapshot(inputs.fixedDiscount());
        FxQuoteSnapshot fxQuote = inputs.fxQuote() == null ? null : quoteSnapshot(inputs.fxQuote());
        return writeValue(
                new InputsSnapshot(inputs.orderId(), inputs.bucket().name(), items,
                        decimal(inputs.promoPct()), fixedDiscount, inputs.vatRate().toPlainString(),
                        inputs.taxInclusive(), fxQuote, inputs.targetCurrency().getCurrencyCode()));
    }

    public String serializeAdjustments(List<String> adjustments) {
        Objects.requireNonNull(adjustments, "adjustments must not be null");
        return writeValue(List.copyOf(adjustments));
    }

    public String serializeFxQuote(FxQuote quote) {
        return quote == null ? null : writeValue(quoteSnapshot(quote));
    }

    private ItemSnapshot itemSnapshot(OrderItem item) {
        return new ItemSnapshot(item.sku(), moneySnapshot(item.unitPrice()), item.qty(),
                item.taxable());
    }

    private MoneySnapshot moneySnapshot(Money money) {
        return new MoneySnapshot(money.amount().toPlainString(),
                money.currency().getCurrencyCode());
    }

    private FxQuoteSnapshot quoteSnapshot(FxQuote quote) {
        return new FxQuoteSnapshot(quote.from().getCurrencyCode(), quote.to().getCurrencyCode(),
                quote.rate().toPlainString(), quote.asOf().toString(),
                quote.spread().toPlainString());
    }

    private String decimal(java.math.BigDecimal value) {
        return value == null ? null : value.toPlainString();
    }

    private String writeValue(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize immutable price audit snapshot.",
                    exception);
        }
    }

    private record InputsSnapshot(String orderId, String bucket, List<ItemSnapshot> items,
            String promoPct, MoneySnapshot fixedDiscount, String vatRate, boolean taxInclusive,
            FxQuoteSnapshot fxQuote, String targetCurrency) {
    }

    private record ItemSnapshot(String sku, MoneySnapshot unitPrice, int qty, boolean taxable) {
    }

    private record MoneySnapshot(String amount, String currency) {
    }

    private record FxQuoteSnapshot(String from, String to, String rate, String asOf,
            String spread) {
    }
}
