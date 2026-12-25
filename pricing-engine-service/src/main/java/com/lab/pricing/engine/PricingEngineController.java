package com.lab.pricing.engine;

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
import java.time.Instant;
import java.util.ArrayList;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1")
public class PricingEngineController {

    private final LegacyInventoryPricer legacyPricer;
    private final NewPricingService newPricingService;
    private final ShadowComparator shadowComparator;

    public PricingEngineController(LegacyInventoryPricer legacyPricer,
            NewPricingService newPricingService, ShadowComparator shadowComparator) {
        this.legacyPricer = legacyPricer;
        this.newPricingService = newPricingService;
        this.shadowComparator = shadowComparator;
    }

    @PostMapping("/prices")
    public PricingCalculationResult calculate(@RequestBody OrderContext inputs) {
        NewPricingService.PricingResult result = newPricingService.price(inputs);
        return new PricingCalculationResult(result.breakdown(), result.auditRecord());
    }

    @PostMapping("/legacy-prices")
    public PricingCalculationResult calculateLegacy(@RequestBody OrderContext inputs) {
        LegacyInventoryPricer.Result result = legacyPricer.price(inputs);
        return legacyResult(inputs, result);
    }

    @PostMapping("/shadow-diffs")
    public ShadowDiff compareBreakdowns(@RequestBody ShadowComparisonRequest request) {
        return shadowComparator
                .compareBreakdowns(request.legacy(), request.next(), request.legacyAnomalies());
    }

    @PostMapping("/shadow-comparisons")
    public ShadowComparisonResult compareOrder(@RequestBody OrderContext inputs) {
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
