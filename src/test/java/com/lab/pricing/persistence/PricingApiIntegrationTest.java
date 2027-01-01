package com.lab.pricing.persistence;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lab.pricing.core.model.Bucket;
import com.lab.pricing.core.model.Money;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.OrderItem;
import com.lab.pricing.core.pricing.NewPricingService;
import com.lab.pricing.api.PricingCalculationResult;
import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = PricingPersistenceApplication.class)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PricingApiIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private PricingPersistenceService persistenceService;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void restAndDgsExposeMoneyAsAmountAndCurrency() throws Exception {
        String calculationId = persistExamplePrice();

        mockMvc.perform(get("/api/price-calculations/{id}", calculationId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.orderId").value("api-order"))
                .andExpect(jsonPath("$.base.amount").value("19.00"))
                .andExpect(jsonPath("$.base.currency").value("EUR"))
                .andExpect(jsonPath("$.finalTotal.amount").value("19.00"));

        String query =
                "{ priceCalculation(id: \"" + calculationId
                        + "\") { orderId base { amount currency }"
                        + " finalTotal { amount currency } } }";
        String requestBody = objectMapper.writeValueAsString(Map.of("query", query));

        mockMvc.perform(
                post("/graphql").contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isOk()).andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.data.priceCalculation.orderId").value("api-order"))
                .andExpect(jsonPath("$.data.priceCalculation.base.amount").value("19.00"))
                .andExpect(jsonPath("$.data.priceCalculation.base.currency").value("EUR"));
    }

    @Test
    void malformedGraphQlCalculationIdReturnsSafeClientError() throws Exception {
        String query = "{ priceCalculation(id: \"not-a-uuid\") { id } }";
        String requestBody = objectMapper.writeValueAsString(Map.of("query", query));

        mockMvc.perform(
                post("/graphql").contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].message").value("Invalid price calculation ID."))
                .andExpect(jsonPath("$.errors[0].extensions.classification").value("BAD_REQUEST"));
    }

    @Test
    void rejectsGraphQlOperationsAboveTheComplexityLimit() throws Exception {
        String calculationId = "00000000-0000-0000-0000-000000000001";
        StringBuilder query = new StringBuilder("{");
        for (int alias = 0; alias < 60; alias++) {
            query.append(" calculation").append(alias).append(": priceCalculation(id: \"")
                    .append(calculationId).append("\") { id }");
        }
        query.append('}');
        String requestBody = objectMapper.writeValueAsString(Map.of("query", query.toString()));

        mockMvc.perform(
                post("/graphql").contentType(MediaType.APPLICATION_JSON).content(requestBody))
                .andExpect(status().isOk()).andExpect(
                        jsonPath("$.errors[0].message").value(
                                Matchers.containsString("maximum query complexity exceeded")));
    }

    private String persistExamplePrice() {
        Currency eur = Currency.getInstance("EUR");
        OrderContext order =
                new OrderContext("api-order", Bucket.TOURS,
                        List.of(
                                new OrderItem("tour-api", new Money(new BigDecimal("19.00"), eur),
                                        1, true)),
                        BigDecimal.ZERO, null, BigDecimal.ZERO, false, null, eur);
        NewPricingService.PricingResult result = new NewPricingService().price(order);
        PricingCalculationResult apiResult =
                new PricingCalculationResult(result.breakdown(), result.auditRecord());
        return persistenceService.persist(apiResult).calculationId().toString();
    }
}
