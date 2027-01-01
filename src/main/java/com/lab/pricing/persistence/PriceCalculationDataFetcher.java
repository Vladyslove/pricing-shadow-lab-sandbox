package com.lab.pricing.persistence;

import com.netflix.graphql.dgs.DgsComponent;
import com.netflix.graphql.dgs.DgsQuery;
import com.netflix.graphql.dgs.InputArgument;
import java.util.UUID;

@DgsComponent
public class PriceCalculationDataFetcher {

    private final PriceCalculationQueryService queryService;

    public PriceCalculationDataFetcher(PriceCalculationQueryService queryService) {
        this.queryService = queryService;
    }

    @DgsQuery
    public PriceCalculationView priceCalculation(@InputArgument String id) {
        UUID calculationId;
        try {
            calculationId = UUID.fromString(id);
        } catch (IllegalArgumentException exception) {
            throw new InvalidPriceCalculationIdException();
        }
        return queryService.find(calculationId).orElse(null);
    }
}
