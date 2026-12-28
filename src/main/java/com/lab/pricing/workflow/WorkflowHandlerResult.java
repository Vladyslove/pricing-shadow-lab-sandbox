package com.lab.pricing.workflow;

import java.util.UUID;

@FunctionalInterface
public interface WorkflowHandlerResult {

    UUID persist();
}
