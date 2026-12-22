package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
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
class PricingRuntimeFlagsIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("pricing")
                    .withUsername("pricing").withPassword("pricing");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void routeReadsUpdatedBucketAndKillSwitchValuesWithoutRestart() throws Exception {
        assertEquals(
                1,
                jdbcTemplate.update(
                        "UPDATE pricing_bucket_configuration SET mode = ?, canary_percentage = ? "
                                + "WHERE bucket = ?",
                        "SHADOW",
                        0,
                        "TOURS"));
        assertEquals(
                1,
                jdbcTemplate.update(
                        "UPDATE pricing_runtime_settings SET kill_switch_enabled = ? "
                                + "WHERE id = ?",
                        false,
                        1));

        mockMvc.perform(get("/api/pricing-routing/{bucket}/{orderId}", "TOURS", "dynamic-order"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("SHADOW"))
                .andExpect(jsonPath("$.primaryRoute").value("LEGACY"))
                .andExpect(jsonPath("$.runShadow").value(true));

        assertEquals(
                1,
                jdbcTemplate.update(
                        "UPDATE pricing_bucket_configuration SET mode = ? WHERE bucket = ?",
                        "NEW_ONLY",
                        "TOURS"));
        assertEquals(
                1,
                jdbcTemplate.update(
                        "UPDATE pricing_runtime_settings SET kill_switch_enabled = ? "
                                + "WHERE id = ?",
                        true,
                        1));

        mockMvc.perform(get("/api/pricing-routing/{bucket}/{orderId}", "TOURS", "dynamic-order"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("NEW_ONLY"))
                .andExpect(jsonPath("$.primaryRoute").value("LEGACY"))
                .andExpect(jsonPath("$.runShadow").value(false));
    }

    @Test
    void routesEachBucketFromItsOwnConfiguration() throws Exception {
        jdbcTemplate.update(
                "UPDATE pricing_bucket_configuration SET mode = ?, canary_percentage = ? "
                        + "WHERE bucket = ?",
                "NEW_ONLY",
                100,
                "TOURS");
        jdbcTemplate.update(
                "UPDATE pricing_bucket_configuration SET mode = ?, canary_percentage = ? "
                        + "WHERE bucket = ?",
                "SHADOW",
                0,
                "TICKETS");

        mockMvc.perform(get("/api/pricing-routing/{bucket}/{orderId}", "TOURS", "isolated-order"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("NEW_ONLY"))
                .andExpect(jsonPath("$.primaryRoute").value("NEW"))
                .andExpect(jsonPath("$.runShadow").value(false));

        mockMvc.perform(get("/api/pricing-routing/{bucket}/{orderId}", "TICKETS", "isolated-order"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("SHADOW"))
                .andExpect(jsonPath("$.primaryRoute").value("LEGACY"))
                .andExpect(jsonPath("$.runShadow").value(true));
    }

    @Test
    void doesNotExposeUnauthenticatedRuntimeConfigurationWrites() throws Exception {
        mockMvc.perform(post("/api/pricing-routing/{bucket}/{orderId}", "TOURS", "untrusted-order"))
                .andExpect(status().isMethodNotAllowed());
    }
}
