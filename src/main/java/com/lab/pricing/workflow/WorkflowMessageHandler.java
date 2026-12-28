package com.lab.pricing.workflow;

public interface WorkflowMessageHandler {

    String workflowType();

    WorkflowHandlerResult prepare(WorkflowTransportEvent event);
}
