package com.lab.pricing.quarkus;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import io.quarkus.test.junit.QuarkusTest;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;

@QuarkusTest
class PricingEngineResourceTest {
    private static final String ORDER = """
            {"orderId":"engine-order","bucket":"TOURS","items":[{"sku":"engine-tour",\
            "unitPrice":{"amount":19.00,"currency":"EUR"},"qty":1,"taxable":true}],\
            "promoPct":0,"fixedDiscount":null,"vatRate":0,"taxInclusive":false,\
            "fxQuote":null,"targetCurrency":"EUR"}
            """;

    private static final String BREAKDOWNS = """
            {"legacy":{"base":19.00,"discount":0,"tax":0,"fxRate":1,\
            "finalTotal":19.00,"mode":"HALF_EVEN","ruleVersion":"pricing-v1"},\
            "next":{"base":19.00,"discount":0,"tax":0,"fxRate":1,\
            "finalTotal":19.00,"mode":"HALF_EVEN","ruleVersion":"pricing-v1"},\
            "legacyAnomalies":[]}
            """;

    @Test
    void calculatesAndReturnsTheAuditResult() {
        given().contentType(ContentType.JSON).body(ORDER).when().post("/internal/v1/prices").then()
                .statusCode(200).body("breakdown.finalTotal", equalTo(19.0F))
                .body("auditRecord.orderId", equalTo("engine-order"))
                .body("auditRecord.ruleVersion", equalTo("pricing-v1"));
    }

    @Test
    void returnsLegacyCalculationWithItsRuleVersion() {
        given().contentType(ContentType.JSON).body(ORDER).when().post("/internal/v1/legacy-prices")
                .then().statusCode(200).body("breakdown.finalTotal", equalTo(19.0F))
                .body("auditRecord.ruleVersion", equalTo("legacy-v1"));
    }

    @Test
    void preservesTaxInclusiveModeInLegacyAudit() {
        String taxInclusiveOrder = ORDER.replace("\"taxInclusive\":false", "\"taxInclusive\":true");

        given().contentType(ContentType.JSON).body(taxInclusiveOrder).when()
                .post("/internal/v1/legacy-prices").then().statusCode(200)
                .body("auditRecord.taxMode", equalTo("TAX_INCLUSIVE"));
    }

    @Test
    void runsNewAndLegacyCalculationsForShadowComparison() {
        given().contentType(ContentType.JSON).body(ORDER).when()
                .post("/internal/v1/shadow-comparisons").then().statusCode(200)
                .body("diff.type", equalTo("MATCH"))
                .body("next.auditRecord.ruleVersion", equalTo("pricing-v1"));
    }

    @Test
    void comparesPersistedBreakdowns() {
        given().contentType(ContentType.JSON).body(BREAKDOWNS).when()
                .post("/internal/v1/shadow-diffs").then().statusCode(200)
                .body("type", equalTo("MATCH")).body("absDelta", equalTo(0.0F));
    }

    @Test
    void exposesHealthAndPrometheusMetrics() {
        given().when().get("/q/health/live").then().statusCode(200).body("status", equalTo("UP"));
        given().when().get("/q/health/ready").then().statusCode(200).body("status", equalTo("UP"));
        given().when().get("/q/metrics").then().statusCode(200);
    }

    @Test
    void rejectsInputsOutsideThePricingContract() {
        String invalidOrder = ORDER.replace("\"promoPct\":0", "\"promoPct\":101");

        given().contentType(ContentType.JSON).body(invalidOrder).when().post("/internal/v1/prices")
                .then().statusCode(400).contentType("application/problem+json")
                .body("type", equalTo("about:blank")).body("title", equalTo("Bad Request"))
                .body("status", equalTo(400));
    }
}
