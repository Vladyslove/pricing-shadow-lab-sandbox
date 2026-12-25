package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.FxQuote;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.pricing.NewPricingService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class PriceCalculationMapperTest {

    @Test
    void mapsFxSourceAndTargetCurrenciesIntoThePersistenceEntity() {
        Currency eur = Currency.getInstance("EUR");
        Currency pln = Currency.getInstance("PLN");
        FxQuote quote =
                new FxQuote(eur, pln, new BigDecimal("4.20"), Instant.parse("2026-12-20T14:00:00Z"),
                        BigDecimal.ZERO);
        OrderContext order =
                new OrderContext("mapstruct-order", Bucket.TOURS,
                        List.of(
                                new OrderItem("tour-map", new Money(new BigDecimal("10.00"), eur),
                                        1, true)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, quote, pln);
        NewPricingService.PricingResult result = new NewPricingService().price(order);
        PriceCalculationMapper mapper = Mappers.getMapper(PriceCalculationMapper.class);

        PriceCalculationEntity entity =
                mapper.toEntity(
                        new PricingCalculationResult(result.breakdown(), result.auditRecord()));

        assertEquals("EUR", entity.getSourceCurrency());
        assertEquals("PLN", entity.getTargetCurrency());
        assertEquals(0, new BigDecimal("42.00").compareTo(entity.getFinalTotal()));
    }
}
