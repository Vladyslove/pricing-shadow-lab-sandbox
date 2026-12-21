package com.lab.pricing.core.pricing;

import com.lab.pricing.core.model.Money;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public final class DiscountAllocator {

    public List<Money> splitEqually(Money total, int parts) {
        Objects.requireNonNull(total, "total must not be null");
        if (parts <= 0) {
            throw new IllegalArgumentException("parts must be greater than zero.");
        }

        BigInteger minorUnits = toMinorUnits(total);
        BigInteger[] quotientAndRemainder =
                minorUnits.abs().divideAndRemainder(BigInteger.valueOf(parts));
        int sign = minorUnits.signum();
        List<BigDecimal> allocations = new ArrayList<>(parts);
        for (int index = 0; index < parts; index++) {
            BigInteger units = quotientAndRemainder[0];
            if (BigInteger.valueOf(index).compareTo(quotientAndRemainder[1]) < 0) {
                units = units.add(BigInteger.ONE);
            }
            allocations.add(fromMinorUnits(units.multiply(BigInteger.valueOf(sign)), total));
        }
        return toMoney(allocations, total);
    }

    public List<Money> splitByWeight(Money total, List<BigDecimal> weights) {
        Objects.requireNonNull(total, "total must not be null");
        Objects.requireNonNull(weights, "weights must not be null");
        if (weights.isEmpty()) {
            throw new IllegalArgumentException("weights must not be empty.");
        }

        List<BigDecimal> immutableWeights = List.copyOf(weights);
        BigDecimal weightSum = BigDecimal.ZERO;
        for (BigDecimal weight : immutableWeights) {
            Objects.requireNonNull(weight, "weight must not be null");
            if (weight.signum() < 0) {
                throw new IllegalArgumentException("weights must not be negative.");
            }
            weightSum = weightSum.add(weight);
        }

        BigInteger totalUnits = toMinorUnits(total);
        if (weightSum.signum() == 0) {
            if (totalUnits.signum() != 0) {
                throw new IllegalArgumentException(
                        "A non-zero total cannot be allocated across zero weights.");
            }
            return toMoney(
                    immutableWeights.stream().map(ignored -> BigDecimal.ZERO).toList(),
                    total);
        }

        BigInteger absoluteUnits = totalUnits.abs();
        List<AllocationRemainder> remainders = new ArrayList<>(immutableWeights.size());
        BigInteger allocatedUnits = BigInteger.ZERO;
        for (int index = 0; index < immutableWeights.size(); index++) {
            BigDecimal weightedUnits =
                    new BigDecimal(absoluteUnits).multiply(immutableWeights.get(index));
            BigInteger wholeUnits =
                    weightedUnits.divideToIntegralValue(weightSum).toBigIntegerExact();
            BigDecimal fractionalRemainder = weightedUnits.remainder(weightSum);
            remainders.add(new AllocationRemainder(index, wholeUnits, fractionalRemainder));
            allocatedUnits = allocatedUnits.add(wholeUnits);
        }

        int unallocatedUnits = absoluteUnits.subtract(allocatedUnits).intValueExact();
        List<AllocationRemainder> orderedRemainders =
                remainders.stream()
                        .sorted(
                                Comparator.comparing(AllocationRemainder::fractionalRemainder)
                                        .reversed().thenComparingInt(AllocationRemainder::index))
                        .toList();
        BigInteger[] finalUnits = new BigInteger[immutableWeights.size()];
        for (AllocationRemainder remainder : remainders) {
            finalUnits[remainder.index()] = remainder.wholeUnits();
        }
        for (int index = 0; index < unallocatedUnits; index++) {
            int targetIndex = orderedRemainders.get(index).index();
            finalUnits[targetIndex] = finalUnits[targetIndex].add(BigInteger.ONE);
        }

        int sign = totalUnits.signum();
        List<BigDecimal> allocations = new ArrayList<>(finalUnits.length);
        for (BigInteger units : finalUnits) {
            allocations.add(fromMinorUnits(units.multiply(BigInteger.valueOf(sign)), total));
        }
        return toMoney(allocations, total);
    }

    private BigInteger toMinorUnits(Money total) {
        return total.amount().movePointRight(total.currency().getDefaultFractionDigits())
                .toBigIntegerExact();
    }

    private BigDecimal fromMinorUnits(BigInteger minorUnits, Money total) {
        return new BigDecimal(minorUnits)
                .movePointLeft(total.currency().getDefaultFractionDigits());
    }

    private List<Money> toMoney(List<BigDecimal> allocations, Money total) {
        return allocations.stream()
                .map(amount -> new Money(amount, total.currency(), RoundingMode.UNNECESSARY))
                .toList();
    }

    private record AllocationRemainder(int index, BigInteger wholeUnits,
            BigDecimal fractionalRemainder) {
    }
}
