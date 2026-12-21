package com.lab.pricing.core.pricing;

import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

public final class NewPricingService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");
    private static final BigDecimal ONE = BigDecimal.ONE;
    private static final MathContext CALCULATION_CONTEXT = MathContext.DECIMAL128;

    public record PricingResult(PriceBreakdown breakdown, PriceAuditRecord auditRecord) {
        public PricingResult {
            Objects.requireNonNull(breakdown, "breakdown must not be null");
            Objects.requireNonNull(auditRecord, "auditRecord must not be null");
        }
    }

    private final RoundingMode roundingMode;
    private final RoundingContract roundingContract;
    private final String ruleVersion;
    private final DiscountAllocator discountAllocator;

    public NewPricingService() {
        this(RoundingMode.HALF_EVEN, RoundingContract.CART_LEVEL, "pricing-v1");
    }

    public NewPricingService(RoundingMode roundingMode, RoundingContract roundingContract,
            String ruleVersion) {
        this.roundingMode = Objects.requireNonNull(roundingMode, "roundingMode must not be null");
        this.roundingContract =
                Objects.requireNonNull(roundingContract, "roundingContract must not be null");
        this.ruleVersion = Objects.requireNonNull(ruleVersion, "ruleVersion must not be null");
        if (ruleVersion.isBlank()) {
            throw new IllegalArgumentException("ruleVersion must not be blank.");
        }
        this.discountAllocator = new DiscountAllocator();
    }

    public Money subtotal(OrderContext context) {
        Objects.requireNonNull(context, "context must not be null");
        if (context.fxQuote() != null) {
            throw new IllegalArgumentException("FX conversion is not implemented yet.");
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        for (OrderItem item : context.items()) {
            if (!item.unitPrice().currency().equals(context.targetCurrency())) {
                throw new IllegalArgumentException(
                        "Item currency must match target currency until FX is implemented.");
            }
            BigDecimal lineTotal =
                    item.unitPrice().amount().multiply(BigDecimal.valueOf(item.qty()));
            subtotal = subtotal.add(lineTotal);
        }

        return new Money(subtotal, context.targetCurrency());
    }

    public PricingResult price(OrderContext context) {
        Objects.requireNonNull(context, "context must not be null");
        validateInputs(context);

        Currency targetCurrency = context.targetCurrency();
        int scale = fractionDigits(targetCurrency);
        BigDecimal fxRate = effectiveFxRate(context);
        List<BigDecimal> lineBases = calculateLineBases(context, fxRate, scale);
        BigDecimal exactSubtotal = sum(lineBases);
        BigDecimal base = exactSubtotal.setScale(scale, roundingMode);
        if (roundingContract == RoundingContract.LINE_ITEM) {
            base = base.setScale(scale, RoundingMode.UNNECESSARY);
        }

        BigDecimal fixedDiscount =
                context.fixedDiscount() == null
                        ? BigDecimal.ZERO
                        : context.fixedDiscount().amount();
        List<BigDecimal> lineDiscounts =
                calculateLineDiscounts(
                        lineBases,
                        exactSubtotal,
                        context.promoPct(),
                        fixedDiscount,
                        targetCurrency,
                        scale);
        BigDecimal discount = sum(lineDiscounts).setScale(scale, RoundingMode.UNNECESSARY);

        List<BigDecimal> discountedLines = new ArrayList<>(lineBases.size());
        for (int index = 0; index < lineBases.size(); index++) {
            BigDecimal discountedLine = lineBases.get(index).subtract(lineDiscounts.get(index));
            if (roundingContract == RoundingContract.LINE_ITEM) {
                discountedLine = discountedLine.setScale(scale, roundingMode);
            }
            if (discountedLine.signum() < 0) {
                throw new IllegalStateException("Allocated discount exceeded a line amount.");
            }
            discountedLines.add(discountedLine);
        }

        BigDecimal tax = calculateTax(context, discountedLines, scale);
        BigDecimal discountedTotal = base.subtract(discount).setScale(scale, roundingMode);
        BigDecimal finalTotal =
                context.taxInclusive()
                        ? discountedTotal
                        : discountedTotal.add(tax).setScale(scale, roundingMode);
        Money finalMoney = new Money(finalTotal, targetCurrency, roundingMode);

        PriceBreakdown breakdown =
                new PriceBreakdown(base, discount, tax, fxRate, finalMoney.amount(), roundingMode,
                        ruleVersion);
        PriceAuditRecord auditRecord = createAuditRecord(context, breakdown, finalMoney);
        return new PricingResult(breakdown, auditRecord);
    }

    public PricingResult reproduce(PriceAuditRecord auditRecord) {
        Objects.requireNonNull(auditRecord, "auditRecord must not be null");
        NewPricingService recordedRules =
                new NewPricingService(auditRecord.roundingMode(), auditRecord.roundingContract(),
                        auditRecord.ruleVersion());
        return recordedRules.price(auditRecord.inputs());
    }

    private void validateInputs(OrderContext context) {
        if (context.promoPct() == null) {
            throw new IllegalArgumentException("promoPct must not be null in the new pricer.");
        }
        if (context.promoPct().signum() < 0 || context.promoPct().compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException("promoPct must be between 0 and 100.");
        }
        if (context.vatRate().signum() < 0) {
            throw new IllegalArgumentException("vatRate must not be negative.");
        }
        if (context.fixedDiscount() != null) {
            if (!context.fixedDiscount().currency().equals(context.targetCurrency())) {
                throw new IllegalArgumentException(
                        "fixedDiscount currency must match target currency.");
            }
            if (context.fixedDiscount().amount().signum() < 0) {
                throw new IllegalArgumentException("fixedDiscount must not be negative.");
            }
        }

        FxQuote fxQuote = context.fxQuote();
        for (OrderItem item : context.items()) {
            if (item.unitPrice().amount().signum() < 0) {
                throw new IllegalArgumentException("Unit price must not be negative.");
            }
            if (fxQuote == null) {
                if (!item.unitPrice().currency().equals(context.targetCurrency())) {
                    throw new IllegalArgumentException(
                            "An FX quote is required when item and target currencies differ.");
                }
            } else if (!item.unitPrice().currency().equals(fxQuote.from())
                    || !context.targetCurrency().equals(fxQuote.to())) {
                throw new IllegalArgumentException("FX quote currencies do not match the order.");
            }
        }
    }

    private BigDecimal effectiveFxRate(OrderContext context) {
        FxQuote fxQuote = context.fxQuote();
        if (fxQuote == null) {
            return ONE;
        }
        return fxQuote.rate().multiply(ONE.add(fxQuote.spread()), CALCULATION_CONTEXT);
    }

    private List<BigDecimal> calculateLineBases(
            OrderContext context,
            BigDecimal fxRate,
            int scale) {
        List<BigDecimal> lineBases = new ArrayList<>(context.items().size());
        for (OrderItem item : context.items()) {
            BigDecimal lineBase =
                    item.unitPrice().amount()
                            .multiply(BigDecimal.valueOf(item.qty()), CALCULATION_CONTEXT)
                            .multiply(fxRate, CALCULATION_CONTEXT);
            if (roundingContract == RoundingContract.LINE_ITEM) {
                lineBase = lineBase.setScale(scale, roundingMode);
            }
            lineBases.add(lineBase);
        }
        return lineBases;
    }

    private List<BigDecimal> allocateDiscounts(
            List<BigDecimal> lineBases,
            BigDecimal discount,
            Currency targetCurrency) {
        if (lineBases.isEmpty()) {
            return List.of();
        }
        List<BigDecimal> weights = lineBases.stream().map(BigDecimal::abs).toList();
        List<Money> allocations =
                discountAllocator
                        .splitByWeight(new Money(discount, targetCurrency, roundingMode), weights);
        return allocations.stream().map(Money::amount).toList();
    }

    private List<BigDecimal> calculateLineDiscounts(
            List<BigDecimal> lineBases,
            BigDecimal exactSubtotal,
            BigDecimal promoPct,
            BigDecimal fixedDiscount,
            Currency targetCurrency,
            int scale) {
        if (lineBases.isEmpty()) {
            return List.of();
        }

        if (roundingContract == RoundingContract.CART_LEVEL) {
            BigDecimal promoAmount =
                    exactSubtotal.multiply(promoPct).divide(ONE_HUNDRED, CALCULATION_CONTEXT);
            BigDecimal availableForFixed = exactSubtotal.subtract(promoAmount).max(BigDecimal.ZERO);
            BigDecimal appliedFixed = fixedDiscount.min(availableForFixed);
            BigDecimal totalDiscount =
                    promoAmount.add(appliedFixed).min(exactSubtotal).setScale(scale, roundingMode);
            BigDecimal roundedBase = exactSubtotal.setScale(scale, roundingMode);
            totalDiscount = totalDiscount.min(roundedBase);
            return allocateDiscounts(lineBases, totalDiscount, targetCurrency);
        }

        List<BigDecimal> promoAllocations = new ArrayList<>(lineBases.size());
        BigDecimal totalPromo = BigDecimal.ZERO.setScale(scale);
        for (BigDecimal lineBase : lineBases) {
            BigDecimal linePromo =
                    lineBase.multiply(promoPct).divide(ONE_HUNDRED, CALCULATION_CONTEXT)
                            .setScale(scale, roundingMode);
            promoAllocations.add(linePromo);
            totalPromo = totalPromo.add(linePromo);
        }

        BigDecimal availableForFixed = exactSubtotal.subtract(totalPromo).max(BigDecimal.ZERO);
        BigDecimal appliedFixed =
                fixedDiscount.min(availableForFixed).setScale(scale, roundingMode);
        List<BigDecimal> fixedAllocations =
                allocateDiscounts(lineBases, appliedFixed, targetCurrency);
        List<BigDecimal> lineDiscounts = new ArrayList<>(lineBases.size());
        for (int index = 0; index < lineBases.size(); index++) {
            BigDecimal lineDiscount = promoAllocations.get(index).add(fixedAllocations.get(index));
            lineDiscounts.add(lineDiscount.min(lineBases.get(index)));
        }
        return lineDiscounts;
    }

    private BigDecimal calculateTax(
            OrderContext context,
            List<BigDecimal> discountedLines,
            int scale) {
        BigDecimal exactTax = BigDecimal.ZERO;
        BigDecimal roundedLineTax = BigDecimal.ZERO.setScale(scale);
        BigDecimal denominator = context.taxInclusive() ? ONE.add(context.vatRate()) : ONE;

        for (int index = 0; index < discountedLines.size(); index++) {
            if (!context.items().get(index).taxable()) {
                continue;
            }
            BigDecimal lineTax =
                    discountedLines.get(index).multiply(context.vatRate(), CALCULATION_CONTEXT)
                            .divide(denominator, CALCULATION_CONTEXT);
            if (roundingContract == RoundingContract.LINE_ITEM) {
                roundedLineTax = roundedLineTax.add(lineTax.setScale(scale, roundingMode));
            } else {
                exactTax = exactTax.add(lineTax);
            }
        }

        if (roundingContract == RoundingContract.LINE_ITEM) {
            return roundedLineTax.setScale(scale, roundingMode);
        }
        return exactTax.setScale(scale, roundingMode);
    }

    private PriceAuditRecord createAuditRecord(
            OrderContext context,
            PriceBreakdown breakdown,
            Money finalMoney) {
        List<String> adjustments = new ArrayList<>();
        if (context.promoPct().signum() > 0) {
            adjustments.add("PROMO_PERCENT:" + context.promoPct().toPlainString());
        }
        if (context.fixedDiscount() != null) {
            adjustments.add(
                    "FIXED_DISCOUNT_REQUESTED:" + context.fixedDiscount().amount().toPlainString());
        }
        adjustments.add("TOTAL_DISCOUNT_APPLIED:" + breakdown.discount().toPlainString());
        if (context.fxQuote() != null) {
            adjustments
                    .add("FX_RATE_WITH_PROPORTIONAL_SPREAD:" + breakdown.fxRate().toPlainString());
        }
        adjustments.add(context.taxInclusive() ? "TAX_INCLUSIVE" : "TAX_EXCLUSIVE");

        return new PriceAuditRecord(context.orderId(), ruleVersion, context, context.fxQuote(),
                adjustments, context.taxInclusive() ? TaxMode.TAX_INCLUSIVE : TaxMode.TAX_EXCLUSIVE,
                roundingMode, roundingContract, finalMoney, Instant.now());
    }

    private int fractionDigits(Currency currency) {
        int scale = currency.getDefaultFractionDigits();
        if (scale < 0) {
            throw new IllegalArgumentException("Currency must define fraction digits.");
        }
        return scale;
    }

    private BigDecimal sum(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
