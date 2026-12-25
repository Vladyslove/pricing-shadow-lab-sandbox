package com.lab.pricing.engine;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lab.pricing.api.ShadowComparisonRequest;
import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.model.PriceBreakdown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(classes = PricingEngineApplication.class)
@AutoConfigureMockMvc
class PricingEngineHttpIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void calculatesAndReturnsTheImmutableAuditResult() throws Exception {
        mockMvc.perform(
                post("/internal/v1/prices").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(order())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breakdown.finalTotal").value(19.0))
                .andExpect(jsonPath("$.auditRecord.orderId").value("engine-order"))
                .andExpect(jsonPath("$.auditRecord.ruleVersion").value("pricing-v1"));
    }

    @Test
    void exposesTheShadowComparatorForPersistedBreakdowns() throws Exception {
        PriceBreakdown breakdown =
                new PriceBreakdown(new BigDecimal("19.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ONE, new BigDecimal("19.00"), RoundingMode.HALF_EVEN,
                        "pricing-v1");
        ShadowComparisonRequest request =
                new ShadowComparisonRequest(breakdown, breakdown, List.of());

        mockMvc.perform(
                post("/internal/v1/shadow-diffs").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.type").value("MATCH"))
                .andExpect(jsonPath("$.absDelta").value(0.0));
    }

    @Test
    void runsLegacyAndNewPricingTogetherForShadowMode() throws Exception {
        mockMvc.perform(
                post("/internal/v1/shadow-comparisons").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(order())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.diff.type").value("MATCH"))
                .andExpect(jsonPath("$.legacy.auditRecord.ruleVersion").value("legacy-v1"))
                .andExpect(jsonPath("$.next.auditRecord.ruleVersion").value("pricing-v1"));
    }

    @Test
    void returnsALegacyCalculationWithAnExplainableAuditRecord() throws Exception {
        mockMvc.perform(
                post("/internal/v1/legacy-prices").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(order())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.breakdown.finalTotal").value(19.0))
                .andExpect(jsonPath("$.auditRecord.ruleVersion").value("legacy-v1"));
    }

    @Test
    void preservesTaxInclusiveModeInLegacyAuditRecords() throws Exception {
        mockMvc.perform(
                post("/internal/v1/legacy-prices").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(orderWithTaxInclusive())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auditRecord.taxMode").value("TAX_INCLUSIVE"));
    }

    @Test
    void returnsBadRequestWhenPricingRulesRejectTheInput() throws Exception {
        OrderContext invalidOrder = orderWithPromo(new BigDecimal("101"));

        mockMvc.perform(
                post("/internal/v1/prices").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsBytes(invalidOrder)))
                .andExpect(status().isBadRequest());
    }

    private OrderContext order() {
        return orderWithPromo(BigDecimal.ZERO);
    }

    private OrderContext orderWithPromo(BigDecimal promoPct) {
        return order(promoPct, false);
    }

    private OrderContext orderWithTaxInclusive() {
        return order(BigDecimal.ZERO, true);
    }

    private OrderContext order(BigDecimal promoPct, boolean taxInclusive) {
        Currency eur = Currency.getInstance("EUR");
        return new OrderContext("engine-order", Bucket.TOURS, List
                .of(new OrderItem("engine-tour", new Money(new BigDecimal("19.00"), eur), 1, true)),
                promoPct, null, BigDecimal.ZERO, taxInclusive, null, eur);
    }
}
