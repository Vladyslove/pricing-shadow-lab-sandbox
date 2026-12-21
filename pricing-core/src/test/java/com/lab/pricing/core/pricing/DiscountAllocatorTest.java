package com.lab.pricing.core.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.lab.pricing.core.model.Money;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;

class DiscountAllocatorTest {

    private final DiscountAllocator allocator = new DiscountAllocator();

    @Test
    void splitsEqualEurDiscountWithDeterministicRemainder() {
        assertAmounts("EUR", "10.00", 3, "3.34", "3.33", "3.33");
        assertAmounts("EUR", "-10.00", 3, "-3.34", "-3.33", "-3.33");
    }

    @Test
    void splitsEqualZeroAndCurrenciesWithDifferentScales() {
        assertAmounts("EUR", "0.00", 3, "0.00", "0.00", "0.00");
        assertAmounts("JPY", "1000", 3, "334", "333", "333");
        assertAmounts("BHD", "1.000", 3, "0.334", "0.333", "0.333");
    }

    @Test
    void allocatesByWeightAndPreservesTheExactTotal() {
        Money total = money("EUR", "10.00");

        List<Money> result =
                allocator.splitByWeight(
                        total,
                        List.of(new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("3")));

        assertMoneyAmounts(result, "1.67", "3.33", "5.00");
        assertMoneyEquals(total.amount(), sum(result));
    }

    @Test
    void priceWeightedAllocationHonorsCurrencyMinorUnits() {
        assertWeightedAmounts("JPY", "1000", "167", "333", "500");
        assertWeightedAmounts("BHD", "1.000", "0.167", "0.333", "0.500");
        assertWeightedAmounts("EUR", "0.00", "0.00", "0.00", "0.00");
    }

    @Test
    void supportsNegativeWeightedDiscounts() {
        List<Money> result =
                allocator.splitByWeight(
                        money("EUR", "-10.00"),
                        List.of(new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("3")));

        assertMoneyAmounts(result, "-1.67", "-3.33", "-5.00");
    }

    @Test
    void zeroDiscountCanBeAllocatedAcrossZeroWeights() {
        List<Money> result =
                allocator.splitByWeight(
                        money("JPY", "0"),
                        List.of(BigDecimal.ZERO, BigDecimal.ZERO));

        assertMoneyAmounts(result, "0", "0");
    }

    @Test
    void rejectsInvalidPartCountsAndWeights() {
        Money total = money("EUR", "1.00");

        assertThrows(IllegalArgumentException.class, () -> allocator.splitEqually(total, 0));
        assertThrows(IllegalArgumentException.class, () -> allocator.splitEqually(total, -1));
        assertThrows(
                IllegalArgumentException.class,
                () -> allocator.splitByWeight(total, List.of(BigDecimal.ZERO)));
        assertThrows(
                IllegalArgumentException.class,
                () -> allocator.splitByWeight(total, List.of()));
        assertThrows(
                IllegalArgumentException.class,
                () -> allocator
                        .splitByWeight(total, List.of(new BigDecimal("-1"), BigDecimal.ONE)));
    }

    private void assertAmounts(String currencyCode, String total, int parts, String... expected) {
        List<Money> actual = allocator.splitEqually(money(currencyCode, total), parts);

        assertMoneyAmounts(actual, expected);
        assertMoneyEquals(money(currencyCode, total).amount(), sum(actual));
    }

    private void assertWeightedAmounts(String currencyCode, String total, String... expected) {
        Money money = money(currencyCode, total);
        List<Money> actual =
                allocator.splitByWeight(
                        money,
                        List.of(new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("3")));

        assertMoneyAmounts(actual, expected);
        assertMoneyEquals(money.amount(), sum(actual));
    }

    private void assertMoneyAmounts(List<Money> actual, String... expected) {
        assertEquals(expected.length, actual.size());
        for (int index = 0; index < expected.length; index++) {
            assertEquals(0, new BigDecimal(expected[index]).compareTo(actual.get(index).amount()));
        }
    }

    private void assertMoneyEquals(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    private BigDecimal sum(List<Money> values) {
        return values.stream().map(Money::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Money money(String currencyCode, String amount) {
        return new Money(new BigDecimal(amount), Currency.getInstance(currencyCode));
    }
}
