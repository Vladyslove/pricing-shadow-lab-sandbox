package com.lab.pricing.persistence;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.api.ShadowComparisonResult;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.shadow.ShadowDiff;
import com.lab.pricing.workflow.routing.PricingMigrationRouter.RouteDecision;
import com.lab.pricing.workflow.routing.PricingRoute;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/price-calculations")
public class PriceCalculationRestController {

    private final PriceCalculationQueryService queryService;
    private final PricingEngineClient pricingEngineClient;
    private final PricingPersistenceService persistenceService;
    private final PricingRequestRouter pricingRequestRouter;

    public PriceCalculationRestController(PriceCalculationQueryService queryService,
            PricingEngineClient pricingEngineClient, PricingPersistenceService persistenceService,
            PricingRequestRouter pricingRequestRouter) {
        this.queryService = queryService;
        this.pricingEngineClient = pricingEngineClient;
        this.persistenceService = persistenceService;
        this.pricingRequestRouter = pricingRequestRouter;
    }

    @Operation(
            operationId = "createPriceCalculation",
            summary = "Route, calculate using the pricing engine, and persist the result")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Price calculated and persisted",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(
                                    implementation = PriceCalculationCommandResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid pricing request"),
            @ApiResponse(responseCode = "502", description = "Pricing engine failed"),
            @ApiResponse(responseCode = "503", description = "Pricing engine is unavailable")})
    @PostMapping
    public ResponseEntity<PriceCalculationCommandResponse> calculate(
            @RequestBody OrderContext inputs) {
        RouteDecision route = pricingRequestRouter.route(inputs.orderId(), inputs.bucket());
        PricingCalculationResult result;
        ShadowDiff shadowDiff = null;
        if (route.runShadow()) {
            ShadowComparisonResult comparison = pricingEngineClient.compareOrder(inputs);
            result = comparison.legacy();
            shadowDiff = comparison.diff();
        } else if (route.primaryRoute() == PricingRoute.NEW) {
            result = pricingEngineClient.calculate(inputs);
        } else {
            result = pricingEngineClient.calculateLegacy(inputs);
        }
        PricingPersistenceService.PersistenceReceipt receipt = persistenceService.persist(result);
        PriceCalculationView view =
                queryService.find(receipt.calculationId()).orElseThrow(
                        () -> new IllegalStateException(
                                "Persisted calculation was not queryable."));
        URI location = URI.create("/api/price-calculations/" + receipt.calculationId());
        return ResponseEntity.created(location)
                .body(new PriceCalculationCommandResponse(view, route, shadowDiff));
    }

    @Operation(
            operationId = "findPriceCalculation",
            summary = "Retrieve a price calculation by its identifier")
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "Calculation found",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = PriceCalculationView.class))),
            @ApiResponse(responseCode = "404", description = "Calculation not found")})
    @GetMapping("/{id}")
    public ResponseEntity<PriceCalculationView> find(@PathVariable("id") UUID id) {
        return queryService.find(id).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
