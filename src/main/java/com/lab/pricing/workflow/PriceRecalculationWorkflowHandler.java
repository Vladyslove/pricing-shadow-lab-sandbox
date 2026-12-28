package com.lab.pricing.workflow;

import com.lab.pricing.api.PricingCalculationResult;
import com.lab.pricing.core.model.OrderContext;
import com.lab.pricing.persistence.PricingEngineClient;
import com.lab.pricing.persistence.PricingPersistenceService;
import java.util.Objects;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class PriceRecalculationWorkflowHandler implements WorkflowMessageHandler {

    private static final String WORKFLOW_TYPE = "PRICE_RECALCULATION";
    private static final int SUPPORTED_SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final PricingEngineClient pricingEngineClient;
    private final PricingPersistenceService persistenceService;

    public PriceRecalculationWorkflowHandler(ObjectMapper objectMapper,
            PricingEngineClient pricingEngineClient, PricingPersistenceService persistenceService) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.pricingEngineClient =
                Objects.requireNonNull(pricingEngineClient, "pricingEngineClient must not be null");
        this.persistenceService =
                Objects.requireNonNull(persistenceService, "persistenceService must not be null");
    }

    @Override
    public String workflowType() {
        return WORKFLOW_TYPE;
    }

    @Override
    public WorkflowHandlerResult prepare(WorkflowTransportEvent event) {
        if (event.schemaVersion() != SUPPORTED_SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported PRICE_RECALCULATION schema version.");
        }
        try {
            OrderContext order = objectMapper.treeToValue(event.payload(), OrderContext.class);
            PricingCalculationResult result = pricingEngineClient.calculate(order);
            return () -> persistenceService.persist(result).calculationId();
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("PRICE_RECALCULATION payload is invalid.",
                    exception);
        }
    }
}
