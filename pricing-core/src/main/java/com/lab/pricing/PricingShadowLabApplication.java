package com.lab.pricing;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.core.shadow.ShadowBatchRunner;
import com.lab.pricing.core.shadow.ShadowComparator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;

public final class PricingShadowLabApplication {

    private PricingShadowLabApplication() {
    }

    public static void main(String[] args) {
        Currency eur = Currency.getInstance("EUR");
        OrderContext sampleOrder =
                new OrderContext("demo-order-001", Bucket.TOURS,
                        List.of(
                                new OrderItem("berlin-tour-001",
                                        new Money(new BigDecimal("49.95"), eur), 2, true)),
                        BigDecimal.ZERO, null, new BigDecimal("0.19"), true, null, eur);
        LegacyInventoryPricer.Result legacy = new LegacyInventoryPricer().price(sampleOrder);
        NewPricingService.PricingResult next =
                new NewPricingService(RoundingMode.HALF_UP, RoundingContract.LINE_ITEM,
                        "pricing-demo-v1").price(sampleOrder);

        System.out.println("Pricing Shadow Lab - Phase 1");
        System.out.println("Order: " + sampleOrder.orderId());
        System.out.println("Bucket: " + sampleOrder.bucket());
        System.out.println("Items: " + sampleOrder.items().size());
        System.out.println("Currency: " + sampleOrder.targetCurrency().getCurrencyCode());
        System.out.println("Legacy total: " + legacy.breakdown().finalTotal());
        System.out.println("New total: " + next.breakdown().finalTotal());
        System.out.println("Comparison: " + new ShadowComparator().compare(legacy, next).type());
        new ShadowBatchRunner().run(
                List.of(new ShadowBatchRunner.Scenario(legacy, next, eur)),
                new BigDecimal("0.01"),
                System.out);
    }
}
