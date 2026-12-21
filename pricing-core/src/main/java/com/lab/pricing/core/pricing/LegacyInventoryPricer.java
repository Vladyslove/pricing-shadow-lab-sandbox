package com.lab.pricing.core.pricing;

import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.PriceBreakdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

public final class LegacyInventoryPricer {

    private static final String RULE_VERSION = "legacy-v1";
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    public enum Mode {
        HALF_UP_PER_LINE, DOUBLE_DRIFT
    }

    public record Result(PriceBreakdown breakdown, List<String> anomalies, FxQuote fxQuoteUsed) {
        public Result {
            Objects.requireNonNull(breakdown, "breakdown must not be null");
            anomalies =
                    List.copyOf(Objects.requireNonNull(anomalies, "anomalies must not be null"));
        }

        public boolean hasInputAnomaly() {
            return !anomalies.isEmpty();
        }
    }

    private final Mode mode;
    private final FxQuote staleFxQuote;

    public LegacyInventoryPricer() {
        this(Mode.HALF_UP_PER_LINE, null);
    }

    public LegacyInventoryPricer(Mode mode, FxQuote staleFxQuote) {
        this.mode = Objects.requireNonNull(mode, "mode must not be null");
        this.staleFxQuote = staleFxQuote;
    }

    public Result price(OrderContext context) {
        Objects.requireNonNull(context, "context must not be null");
        String rawPromoPct = context.promoPct() == null ? null : context.promoPct().toPlainString();
        return price(context, rawPromoPct);
    }

    public Result price(OrderContext context, String rawPromoPct) {
        Objects.requireNonNull(context, "context must not be null");
        int scale = fractionDigits(context.targetCurrency());
        List<String> anomalies = new ArrayList<>();
        BigDecimal promoPct = parsePromoPct(rawPromoPct, anomalies);
        FxQuote fxQuote = selectFxQuote(context);
        BigDecimal fxRate = fxQuote == null ? BigDecimal.ONE : fxQuote.rate();

        validateOrder(context, fxQuote);
        List<BigDecimal> lineBases = calculateLineBases(context, fxRate, scale);
        BigDecimal base = calculateBase(context, fxRate, lineBases);
        BigDecimal fixedDiscount = fixedDiscount(context, scale);
        BigDecimal totalDiscount = BigDecimal.ZERO.setScale(scale);
        BigDecimal discountedTotal = BigDecimal.ZERO.setScale(scale);
        BigDecimal totalTax = BigDecimal.ZERO.setScale(scale);

        for (int index = 0; index < lineBases.size(); index++) {
            BigDecimal lineBase = lineBases.get(index);
            BigDecimal lineDiscount =
                    calculateLineDiscount(lineBase, promoPct, fixedDiscount, scale);
            BigDecimal discountedLine = lineBase.subtract(lineDiscount).setScale(scale);
            totalDiscount = totalDiscount.add(lineDiscount);
            discountedTotal = discountedTotal.add(discountedLine);
            if (context.items().get(index).taxable()) {
                totalTax =
                        totalTax.add(
                                calculateLineTax(
                                        discountedLine,
                                        context.vatRate(),
                                        context.taxInclusive(),
                                        scale));
            }
        }

        BigDecimal finalTotal =
                context.taxInclusive() ? discountedTotal : discountedTotal.add(totalTax);
        finalTotal = finalTotal.setScale(scale, RoundingMode.HALF_UP);

        PriceBreakdown breakdown =
                new PriceBreakdown(base, totalDiscount.setScale(scale, RoundingMode.HALF_UP),
                        totalTax.setScale(scale, RoundingMode.HALF_UP), fxRate, finalTotal,
                        RoundingMode.HALF_UP, RULE_VERSION);
        return new Result(breakdown, anomalies, fxQuote);
    }

    private BigDecimal parsePromoPct(String rawPromoPct, List<String> anomalies) {
        if (rawPromoPct == null || rawPromoPct.isBlank()) {
            anomalies.add("Missing promo percentage; treated as zero.");
            return BigDecimal.ZERO;
        }

        BigDecimal promoPct;
        try {
            promoPct = new BigDecimal(rawPromoPct.trim());
        } catch (NumberFormatException exception) {
            anomalies.add("Malformed promo percentage; treated as zero.");
            return BigDecimal.ZERO;
        }

        if (promoPct.signum() < 0) {
            anomalies.add("Negative promo percentage; clamped to zero.");
            return BigDecimal.ZERO;
        }
        if (promoPct.compareTo(ONE_HUNDRED) > 0) {
            anomalies.add("Promo percentage above 100; clamped to 100.");
            return ONE_HUNDRED;
        }
        return promoPct;
    }

    private FxQuote selectFxQuote(OrderContext context) {
        FxQuote currentQuote = context.fxQuote();
        if (staleFxQuote == null) {
            return currentQuote;
        }
        if (currentQuote == null) {
            throw new IllegalArgumentException("A stale FX quote requires a current FX quote.");
        }
        if (!staleFxQuote.from().equals(currentQuote.from())
                || !staleFxQuote.to().equals(currentQuote.to())) {
            throw new IllegalArgumentException("Stale and current FX quote currencies must match.");
        }
        return staleFxQuote;
    }

    private void validateOrder(OrderContext context, FxQuote fxQuote) {
        if (context.vatRate().signum() < 0) {
            throw new IllegalArgumentException("vatRate must not be negative.");
        }
        for (OrderItem item : context.items()) {
            Currency itemCurrency = item.unitPrice().currency();
            if (fxQuote == null) {
                if (!itemCurrency.equals(context.targetCurrency())) {
                    throw new IllegalArgumentException("An FX quote is required for conversion.");
                }
            } else if (!itemCurrency.equals(fxQuote.from())
                    || !context.targetCurrency().equals(fxQuote.to())) {
                throw new IllegalArgumentException("FX quote currencies do not match the order.");
            }
        }
        if (context.fixedDiscount() != null
                && !context.fixedDiscount().currency().equals(context.targetCurrency())) {
            throw new IllegalArgumentException("fixedDiscount must use the target currency.");
        }
    }

    private List<BigDecimal> calculateLineBases(
            OrderContext context,
            BigDecimal fxRate,
            int scale) {
        List<BigDecimal> lineBases = new ArrayList<>();
        for (OrderItem item : context.items()) {
            BigDecimal exactLineBase =
                    item.unitPrice().amount().multiply(BigDecimal.valueOf(item.qty()))
                            .multiply(fxRate);
            if (mode == Mode.DOUBLE_DRIFT) {
                double lineBase = exactLineBase.doubleValue();
                lineBases.add(BigDecimal.valueOf(lineBase));
            } else {
                lineBases.add(exactLineBase.setScale(scale, RoundingMode.HALF_UP));
            }
        }
        return lineBases;
    }

    private BigDecimal calculateBase(
            OrderContext context,
            BigDecimal fxRate,
            List<BigDecimal> lineBases) {
        if (mode == Mode.DOUBLE_DRIFT) {
            double total = 0.0;
            for (OrderItem item : context.items()) {
                total +=
                        item.unitPrice().amount().doubleValue() * item.qty() * fxRate.doubleValue();
            }
            return BigDecimal.valueOf(total);
        }
        return sum(lineBases);
    }

    private BigDecimal fixedDiscount(OrderContext context, int scale) {
        if (context.fixedDiscount() == null) {
            return BigDecimal.ZERO.setScale(scale);
        }
        return context.fixedDiscount().amount().setScale(scale, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateLineDiscount(
            BigDecimal lineBase,
            BigDecimal promoPct,
            BigDecimal fixedDiscount,
            int scale) {
        BigDecimal promoDiscount =
                lineBase.multiply(promoPct).divide(ONE_HUNDRED, scale + 4, RoundingMode.HALF_UP)
                        .setScale(scale, RoundingMode.HALF_UP);
        BigDecimal lineDiscount = promoDiscount.add(fixedDiscount);
        if (lineDiscount.signum() < 0) {
            return BigDecimal.ZERO.setScale(scale);
        }
        if (lineDiscount.compareTo(lineBase) > 0) {
            return lineBase.max(BigDecimal.ZERO).setScale(scale, RoundingMode.HALF_UP);
        }
        return lineDiscount.setScale(scale, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateLineTax(
            BigDecimal discountedLine,
            BigDecimal vatRate,
            boolean taxInclusive,
            int scale) {
        BigDecimal taxNumerator = discountedLine.multiply(vatRate);
        BigDecimal denominator = taxInclusive ? BigDecimal.ONE.add(vatRate) : BigDecimal.ONE;
        return taxNumerator.divide(denominator, scale, RoundingMode.HALF_UP);
    }

    private int fractionDigits(Currency currency) {
        int scale = currency.getDefaultFractionDigits();
        if (scale < 0) {
            throw new IllegalArgumentException("Currency must define fraction digits.");
        }
        return scale;
    }

    private BigDecimal sum(List<BigDecimal> values) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            total = total.add(value);
        }
        return total;
    }
}
