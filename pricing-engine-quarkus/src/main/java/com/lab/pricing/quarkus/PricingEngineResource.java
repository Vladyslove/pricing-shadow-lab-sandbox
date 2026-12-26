package com.lab.pricing.quarkus;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.api.ShadowComparisonRequest;
import com.lab.pricing.api.ShadowComparisonResult;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.core.shadow.ShadowComparator;
import com.lab.pricing.core.shadow.ShadowDiff;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import java.time.Instant;
import java.util.ArrayList;

@Path("/internal/v1")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PricingEngineResource {
    private final LegacyInventoryPricer legacyPricer;
    private final NewPricingService newPricingService;
    private final ShadowComparator shadowComparator;

    @Inject
    public PricingEngineResource(LegacyInventoryPricer legacyPricer,
            NewPricingService newPricingService, ShadowComparator shadowComparator) {
        this.legacyPricer = legacyPricer;
        this.newPricingService = newPricingService;
        this.shadowComparator = shadowComparator;
    }

    @POST
    @Path("/prices")
    public PricingCalculationResult calculate(OrderContext inputs) {
        NewPricingService.PricingResult result = newPricingService.price(inputs);
        return new PricingCalculationResult(result.breakdown(), result.auditRecord());
    }

    @POST
    @Path("/legacy-prices")
    public PricingCalculationResult calculateLegacy(OrderContext inputs) {
        LegacyInventoryPricer.Result result = legacyPricer.price(inputs);
        return legacyResult(inputs, result);
    }

    @POST
    @Path("/shadow-diffs")
    public ShadowDiff compareBreakdowns(ShadowComparisonRequest request) {
        return shadowComparator
                .compareBreakdowns(request.legacy(), request.next(), request.legacyAnomalies());
    }

    @POST
    @Path("/shadow-comparisons")
    public ShadowComparisonResult compareOrder(OrderContext inputs) {
        LegacyInventoryPricer.Result legacy = legacyPricer.price(inputs);
        NewPricingService.PricingResult next = newPricingService.price(inputs);
        return new ShadowComparisonResult(legacyResult(inputs, legacy),
                new PricingCalculationResult(next.breakdown(), next.auditRecord()),
                shadowComparator.compare(legacy, next));
    }

    private PricingCalculationResult legacyResult(
            OrderContext inputs,
            LegacyInventoryPricer.Result result) {
        var breakdown = result.breakdown();
        var adjustments = new ArrayList<>(result.anomalies());
        adjustments.add("Legacy rounding contract: HALF_UP per line.");
        PriceAuditRecord auditRecord =
                new PriceAuditRecord(inputs.orderId(), breakdown.ruleVersion(), inputs,
                        result.fxQuoteUsed(), adjustments,
                        inputs.taxInclusive() ? TaxMode.TAX_INCLUSIVE : TaxMode.TAX_EXCLUSIVE,
                        breakdown.mode(), RoundingContract.LINE_ITEM,
                        new Money(breakdown.finalTotal(), inputs.targetCurrency(),
                                breakdown.mode()),
                        Instant.now());
        return new PricingCalculationResult(breakdown, auditRecord);
    }
}
