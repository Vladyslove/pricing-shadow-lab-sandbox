package com.lab.pricing.persistence;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/price-calculations")
public class PriceCalculationRestController {

    private final PriceCalculationQueryService queryService;

    public PriceCalculationRestController(PriceCalculationQueryService queryService) {
        this.queryService = queryService;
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
