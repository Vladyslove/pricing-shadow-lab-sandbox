package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.shadow.DiffType;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

class PricingEngineClientTest {

    @Test
    void postsOrderToPricingEngineAndReadsTheCalculationContract() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PricingEngineClient client =
                new PricingEngineClient(builder.baseUrl("http://pricing-engine:8081").build());

        server.expect(requestTo("http://pricing-engine:8081/internal/v1/prices"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(calculationResponse(), MediaType.APPLICATION_JSON));

        var result = client.calculate(order());

        assertEquals("engine-order", result.auditRecord().orderId());
        assertEquals("pricing-v1", result.auditRecord().ruleVersion());
        server.verify();
    }

    @Test
    void postsLegacyCalculationRequestsToTheEngine() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PricingEngineClient client =
                new PricingEngineClient(builder.baseUrl("http://pricing-engine:8081").build());

        server.expect(requestTo("http://pricing-engine:8081/internal/v1/legacy-prices"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(calculationResponse(), MediaType.APPLICATION_JSON));

        var result = client.calculateLegacy(order());

        assertEquals("engine-order", result.auditRecord().orderId());
        server.verify();
    }

    @Test
    void delegatesBreakdownComparisonToTheEngine() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PricingEngineClient client =
                new PricingEngineClient(builder.baseUrl("http://pricing-engine:8081").build());
        PriceBreakdown breakdown = newPricingBreakdown();

        server.expect(requestTo("http://pricing-engine:8081/internal/v1/shadow-diffs"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(shadowDiffResponse(), MediaType.APPLICATION_JSON));

        var result = client.compareBreakdowns(breakdown, breakdown, List.of());

        assertEquals(DiffType.MATCH, result.type());
        server.verify();
    }

    @Test
    void requestsAFullShadowComparisonFromTheEngine() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PricingEngineClient client =
                new PricingEngineClient(builder.baseUrl("http://pricing-engine:8081").build());
        String response = """
                {"legacy":%s,"next":%s,"diff":%s}
                """.formatted(calculationResponse(), calculationResponse(), shadowDiffResponse());

        server.expect(requestTo("http://pricing-engine:8081/internal/v1/shadow-comparisons"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        var result = client.compareOrder(order());

        assertEquals(DiffType.MATCH, result.diff().type());
        assertEquals("engine-order", result.legacy().auditRecord().orderId());
        server.verify();
    }

    @Test
    void preservesBadRequestWhenTheEngineRejectsInvalidInput() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        PricingEngineClient client =
                new PricingEngineClient(builder.baseUrl("http://pricing-engine:8081").build());

        server.expect(requestTo("http://pricing-engine:8081/internal/v1/prices"))
                .andExpect(method(HttpMethod.POST)).andRespond(
                        withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                                .body("{\"detail\":\"Invalid pricing request.\"}"));

        ResponseStatusException exception =
                assertThrows(ResponseStatusException.class, () -> client.calculate(order()));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
        server.verify();
    }

    private String shadowDiffResponse() {
        return """
                {
                  "type": "MATCH",
                  "absDelta": 0,
                  "relDelta": 0,
                  "legacy": {
                    "base": 19.00,
                    "discount": 0,
                    "tax": 0,
                    "fxRate": 1,
                    "finalTotal": 19.00,
                    "mode": "HALF_EVEN",
                    "ruleVersion": "pricing-v1"
                  },
                  "next": {
                    "base": 19.00,
                    "discount": 0,
                    "tax": 0,
                    "fxRate": 1,
                    "finalTotal": 19.00,
                    "mode": "HALF_EVEN",
                    "ruleVersion": "pricing-v1"
                  },
                  "note": "Final total and structured breakdown match."
                }
                """;
    }

    private String calculationResponse() {
        return """
                {
                  "breakdown": {
                    "base": 19.00,
                    "discount": 0,
                    "tax": 0,
                    "fxRate": 1,
                    "finalTotal": 19.00,
                    "mode": "HALF_EVEN",
                    "ruleVersion": "pricing-v1"
                  },
                  "auditRecord": {
                    "orderId": "engine-order",
                    "ruleVersion": "pricing-v1",
                    "inputs": {
                      "orderId": "engine-order",
                      "bucket": "TOURS",
                      "items": [{
                        "sku": "engine-tour",
                        "unitPrice": {"amount": 19.00, "currency": "EUR"},
                        "qty": 1,
                        "taxable": true
                      }],
                      "promoPct": 0,
                      "fixedDiscount": null,
                      "vatRate": 0,
                      "taxInclusive": false,
                      "fxQuote": null,
                      "targetCurrency": "EUR"
                    },
                    "fxQuote": null,
                    "appliedAdjustments": [],
                    "taxMode": "TAX_EXCLUSIVE",
                    "roundingMode": "HALF_EVEN",
                    "roundingContract": "CART_LEVEL",
                    "finalTotal": {"amount": 19.00, "currency": "EUR"},
                    "calculatedAt": "2026-12-25T20:00:00Z"
                  }
                }
                """;
    }

    private OrderContext order() {
        Currency eur = Currency.getInstance("EUR");
        return new OrderContext("engine-order", Bucket.TOURS, List
                .of(new OrderItem("engine-tour", new Money(new BigDecimal("19.00"), eur), 1, true)),
                BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, eur);
    }

    private PriceBreakdown newPricingBreakdown() {
        return new PriceBreakdown(new BigDecimal("19.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ONE, new BigDecimal("19.00"), RoundingMode.HALF_EVEN, "pricing-v1");
    }
}
