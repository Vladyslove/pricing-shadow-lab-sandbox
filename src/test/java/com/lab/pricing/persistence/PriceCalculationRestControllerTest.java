package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.api.ShadowComparisonResult;
import com.lab.pricing.core.model.PriceAuditRecord;
import com.lab.pricing.core.model.RoundingContract;
import com.lab.pricing.core.model.TaxMode;
import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.pricing.LegacyInventoryPricer;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.core.shadow.ShadowComparator;
import com.lab.pricing.core.shadow.ShadowDiff;
import com.lab.pricing.workflow.routing.PricingMigrationRouter.RouteDecision;
import com.lab.pricing.workflow.routing.PricingMode;
import com.lab.pricing.workflow.routing.PricingRoute;
import java.math.BigDecimal;
import java.time.Instant;
import java.net.URI;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class PriceCalculationRestControllerTest {

    @Test
    void calculatesRemotelyThenPersistsAndReturnsTheCreatedView() {
        PriceCalculationQueryService queryService = mock(PriceCalculationQueryService.class);
        PricingEngineClient engineClient = mock(PricingEngineClient.class);
        PricingPersistenceService persistenceService = mock(PricingPersistenceService.class);
        PricingRequestRouter pricingRequestRouter = mock(PricingRequestRouter.class);
        PriceCalculationRestController controller =
                new PriceCalculationRestController(queryService, engineClient, persistenceService,
                        pricingRequestRouter);
        OrderContext inputs = order();
        NewPricingService.PricingResult coreResult = new NewPricingService().price(inputs);
        PricingCalculationResult result =
                new PricingCalculationResult(coreResult.breakdown(), coreResult.auditRecord());
        RouteDecision route = new RouteDecision(PricingMode.NEW_ONLY, PricingRoute.NEW, false);
        UUID calculationId = UUID.fromString("6c9e92d2-f85f-4db4-a62e-4314286d85d3");
        UUID snapshotId = UUID.randomUUID();
        PriceCalculationView view = view(calculationId);

        when(pricingRequestRouter.route(inputs.orderId(), inputs.bucket())).thenReturn(route);
        when(engineClient.calculate(inputs)).thenReturn(result);
        when(persistenceService.persist(result)).thenReturn(
                new PricingPersistenceService.PersistenceReceipt(calculationId, snapshotId));
        when(queryService.find(calculationId)).thenReturn(Optional.of(view));

        ResponseEntity<PriceCalculationCommandResponse> response = controller.calculate(inputs);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(
                URI.create("/api/price-calculations/" + calculationId),
                response.getHeaders().getLocation());
        assertEquals(view, response.getBody().calculation());
        assertEquals(route, response.getBody().route());
        assertNull(response.getBody().shadowDiff());
        verify(pricingRequestRouter).route(inputs.orderId(), inputs.bucket());
        verify(engineClient).calculate(inputs);
        verify(persistenceService).persist(result);
    }

    @Test
    void shadowRouteServesLegacyPriceAndReturnsTheDiff() {
        PriceCalculationQueryService queryService = mock(PriceCalculationQueryService.class);
        PricingEngineClient engineClient = mock(PricingEngineClient.class);
        PricingPersistenceService persistenceService = mock(PricingPersistenceService.class);
        PricingRequestRouter pricingRequestRouter = mock(PricingRequestRouter.class);
        PriceCalculationRestController controller =
                new PriceCalculationRestController(queryService, engineClient, persistenceService,
                        pricingRequestRouter);
        OrderContext inputs = order();
        NewPricingService.PricingResult coreResult = new NewPricingService().price(inputs);
        PricingCalculationResult servedResult = legacyResult(inputs);
        RouteDecision route = new RouteDecision(PricingMode.SHADOW, PricingRoute.LEGACY, true);
        LegacyInventoryPricer.Result legacy = new LegacyInventoryPricer().price(inputs);
        ShadowDiff diff = new ShadowComparator().compare(legacy, coreResult);
        ShadowComparisonResult comparison =
                new ShadowComparisonResult(servedResult, new PricingCalculationResult(
                        coreResult.breakdown(), coreResult.auditRecord()), diff);
        UUID calculationId = UUID.fromString("6c9e92d2-f85f-4db4-a62e-4314286d85d3");
        UUID snapshotId = UUID.randomUUID();

        when(pricingRequestRouter.route(inputs.orderId(), inputs.bucket())).thenReturn(route);
        when(engineClient.compareOrder(inputs)).thenReturn(comparison);
        when(persistenceService.persist(servedResult)).thenReturn(
                new PricingPersistenceService.PersistenceReceipt(calculationId, snapshotId));
        when(queryService.find(calculationId)).thenReturn(Optional.of(view(calculationId)));

        ResponseEntity<PriceCalculationCommandResponse> response = controller.calculate(inputs);

        assertEquals(route, response.getBody().route());
        assertEquals(diff, response.getBody().shadowDiff());
        verify(engineClient).compareOrder(inputs);
        verify(persistenceService).persist(servedResult);
    }

    @Test
    void killSwitchRouteCallsLegacyPricingInsteadOfNewPricing() {
        PriceCalculationQueryService queryService = mock(PriceCalculationQueryService.class);
        PricingEngineClient engineClient = mock(PricingEngineClient.class);
        PricingPersistenceService persistenceService = mock(PricingPersistenceService.class);
        PricingRequestRouter pricingRequestRouter = mock(PricingRequestRouter.class);
        PriceCalculationRestController controller =
                new PriceCalculationRestController(queryService, engineClient, persistenceService,
                        pricingRequestRouter);
        OrderContext inputs = order();
        PricingCalculationResult legacyResult = legacyResult(inputs);
        RouteDecision route = new RouteDecision(PricingMode.NEW_ONLY, PricingRoute.LEGACY, false);
        UUID calculationId = UUID.fromString("6c9e92d2-f85f-4db4-a62e-4314286d85d3");
        UUID snapshotId = UUID.randomUUID();

        when(pricingRequestRouter.route(inputs.orderId(), inputs.bucket())).thenReturn(route);
        when(engineClient.calculateLegacy(inputs)).thenReturn(legacyResult);
        when(persistenceService.persist(legacyResult)).thenReturn(
                new PricingPersistenceService.PersistenceReceipt(calculationId, snapshotId));
        when(queryService.find(calculationId)).thenReturn(Optional.of(view(calculationId)));

        ResponseEntity<PriceCalculationCommandResponse> response = controller.calculate(inputs);

        assertEquals(route, response.getBody().route());
        verify(engineClient).calculateLegacy(inputs);
        verify(persistenceService).persist(legacyResult);
    }

    private OrderContext order() {
        Currency eur = Currency.getInstance("EUR");
        return new OrderContext("api-order", Bucket.TOURS, List
                .of(new OrderItem("api-tour", new Money(new BigDecimal("19.00"), eur), 1, true)),
                BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, eur);
    }

    private PricingCalculationResult legacyResult(OrderContext inputs) {
        LegacyInventoryPricer.Result result = new LegacyInventoryPricer().price(inputs);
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

    private PriceCalculationView view(UUID id) {
        PriceCalculationView.MoneyValue money = new PriceCalculationView.MoneyValue("19.00", "EUR");
        return new PriceCalculationView(id.toString(), "api-order", "TOURS", money,
                new PriceCalculationView.MoneyValue("0.00", "EUR"),
                new PriceCalculationView.MoneyValue("0.00", "EUR"), "1", money, "EXCLUSIVE",
                "HALF_EVEN", "CART_LEVEL", "pricing-v1", "2026-12-25T20:00:00Z");
    }

}
