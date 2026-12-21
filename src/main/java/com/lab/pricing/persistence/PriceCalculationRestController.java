package com.lab.pricing.persistence;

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

    @GetMapping("/{id}")
    public ResponseEntity<PriceCalculationView> find(@PathVariable("id") UUID id) {
        return queryService.find(id).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
