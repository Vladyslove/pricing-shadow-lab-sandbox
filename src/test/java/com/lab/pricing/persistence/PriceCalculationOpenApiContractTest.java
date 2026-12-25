package com.lab.pricing.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(classes = PriceCalculationOpenApiContractTest.TestApplication.class)
@AutoConfigureMockMvc
class PriceCalculationOpenApiContractTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @MockitoBean
    private PriceCalculationQueryService queryService;
    @MockitoBean
    private PricingEngineClient pricingEngineClient;
    @MockitoBean
    private PricingPersistenceService persistenceService;
    @MockitoBean
    private PricingRequestRouter pricingRequestRouter;

    @Test
    void publishesOpenApiContractForPriceCalculationLookup() throws Exception {
        String document =
                mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn()
                        .getResponse().getContentAsString();
        JsonNode openApi = objectMapper.readTree(document);
        JsonNode operation = openApi.path("paths").path("/api/price-calculations/{id}").path("get");

        assertEquals("findPriceCalculation", operation.path("operationId").asText());
        assertTrue(operation.path("responses").has("200"));
        assertTrue(operation.path("responses").has("404"));

        JsonNode idParameter = null;
        for (JsonNode parameter : operation.path("parameters")) {
            if ("id".equals(parameter.path("name").asText())) {
                idParameter = parameter;
            }
        }

        assertNotNull(idParameter, "The calculation ID must be an OpenAPI path parameter.");
        assertEquals("path", idParameter.path("in").asText());
        assertTrue(idParameter.path("required").asBoolean());
        assertEquals("uuid", idParameter.path("schema").path("format").asText());

        JsonNode responseSchema =
                operation.path("responses").path("200").path("content").path("application/json")
                        .path("schema");
        assertEquals(
                "#/components/schemas/PriceCalculationView",
                responseSchema.path("$ref").asText());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration(
            exclude = {
                    DataSourceAutoConfiguration.class,
                    FlywayAutoConfiguration.class,
                    HibernateJpaAutoConfiguration.class})
    @Import(PriceCalculationRestController.class)
    static class TestApplication {
    }
}
