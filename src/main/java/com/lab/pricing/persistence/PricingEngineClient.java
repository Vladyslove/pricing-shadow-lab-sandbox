package com.lab.pricing.persistence;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.api.ShadowComparisonRequest;
import com.lab.pricing.api.ShadowComparisonResult;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.core.model.PriceBreakdown;
import com.lab.pricing.core.shadow.ShadowDiff;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class PricingEngineClient {

    private final RestClient restClient;

    public PricingEngineClient(RestClient restClient) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
    }

    public PricingCalculationResult calculate(OrderContext inputs) {
        Objects.requireNonNull(inputs, "inputs must not be null");
        return post("/internal/v1/prices", inputs, PricingCalculationResult.class);
    }

    public PricingCalculationResult calculateLegacy(OrderContext inputs) {
        Objects.requireNonNull(inputs, "inputs must not be null");
        return post("/internal/v1/legacy-prices", inputs, PricingCalculationResult.class);
    }

    public ShadowComparisonResult compareOrder(OrderContext inputs) {
        Objects.requireNonNull(inputs, "inputs must not be null");
        return post("/internal/v1/shadow-comparisons", inputs, ShadowComparisonResult.class);
    }

    public ShadowDiff compareBreakdowns(
            PriceBreakdown legacy,
            PriceBreakdown next,
            List<String> legacyAnomalies) {
        ShadowComparisonRequest request =
                new ShadowComparisonRequest(legacy, next, legacyAnomalies);
        return post("/internal/v1/shadow-diffs", request, ShadowDiff.class);
    }

    private <T> T post(String path, Object request, Class<T> responseType) {
        try {
            T result = restClient.post().uri(path).body(request).retrieve().body(responseType);
            return requireResponse(result);
        } catch (ResourceAccessException exception) {
            throw unavailable(exception);
        } catch (RestClientResponseException exception) {
            throw badGateway(exception);
        }
    }

    private <T> T requireResponse(T response) {
        if (response == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Pricing engine returned an empty response.");
        }
        return response;
    }

    private ResponseStatusException unavailable(Exception cause) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Pricing engine is unavailable.", cause);
    }

    private ResponseStatusException badGateway(Exception cause) {
        if (cause instanceof RestClientResponseException response
                && response.getStatusCode().value() == HttpStatus.BAD_REQUEST.value()) {
            return new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Pricing engine rejected the price request.", cause);
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Pricing engine rejected or failed the request.", cause);
    }
}
