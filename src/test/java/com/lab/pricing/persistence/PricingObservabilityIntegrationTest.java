package com.lab.pricing.persistence;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = PricingPersistenceApplication.class)
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PricingObservabilityIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void routingMetricUsesBoundedTagsAndRecordsAnObservation() throws Exception {
        mockMvc.perform(get("/api/pricing-routing/{bucket}/{orderId}", "TOURS", "metric-order"))
                .andExpect(status().isOk());
        mockMvc.perform(
                get("/api/pricing-routing/{bucket}/{orderId}", "TOURS", "another-metric-order"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/metrics/pricing.routing")).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("pricing.routing"))
                .andExpect(jsonPath("$.availableTags[*].tag").value(hasItem("bucket")))
                .andExpect(jsonPath("$.availableTags[*].tag").value(not(hasItem("orderId"))))
                .andExpect(
                        jsonPath("$.availableTags[?(@.tag == 'bucket')].values[0]")
                                .value(contains("TOURS")))
                .andExpect(jsonPath("$.measurements[0].value").value(greaterThan(0.0)));
    }
}
