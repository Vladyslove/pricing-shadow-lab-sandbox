package com.lab.pricing.core.pricing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.RoundingContract;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class LineItemVsCartTaxTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    @ParameterizedTest
    @MethodSource("taxScenarios")
    void lineAndCartContractsCanDifferByOneCent(BigDecimal vatRate, boolean taxInclusive) {
        OrderContext order =
                new OrderContext("tax-rounding-order", Bucket.TICKETS,
                        List.of(
                                item("ticket-a"),
                                item("ticket-b"),
                                item("ticket-c"),
                                item("ticket-d"),
                                item("ticket-e")),
                        BigDecimal.ZERO, null, vatRate, taxInclusive, null, EUR);
        NewPricingService.PricingResult cartResult =
                service(RoundingContract.CART_LEVEL).price(order);
        NewPricingService.PricingResult lineResult =
                service(RoundingContract.LINE_ITEM).price(order);
        BigDecimal cartTax = cartResult.breakdown().tax();
        BigDecimal lineTax = lineResult.breakdown().tax();
        BigDecimal cartFinal = cartResult.breakdown().finalTotal();
        BigDecimal lineFinal = lineResult.breakdown().finalTotal();

        assertEquals(0, new BigDecimal("0.01").compareTo(cartTax.subtract(lineTax)));
        if (taxInclusive) {
            assertEquals(0, cartFinal.compareTo(lineFinal));
        } else {
            assertNotEquals(0, cartFinal.compareTo(lineFinal));
        }
    }

    private static Stream<Object[]> taxScenarios() {
        return Stream.of(
                new Object[]{new BigDecimal("0.19"), true},
                new Object[]{new BigDecimal("0.19"), false},
                new Object[]{new BigDecimal("0.23"), true},
                new Object[]{new BigDecimal("0.23"), false});
    }

    private static OrderItem item(String sku) {
        return new OrderItem(sku, new Money(new BigDecimal("0.01"), EUR), 1, true);
    }

    private static NewPricingService service(RoundingContract contract) {
        return new NewPricingService(RoundingMode.HALF_UP, contract, "tax-test-v1");
    }
}
