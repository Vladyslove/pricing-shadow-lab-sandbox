package com.lab.pricing.workflow;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class WorkflowMessageHandlerRegistry {

    private final Map<String, WorkflowMessageHandler> handlers;

    public WorkflowMessageHandlerRegistry(List<WorkflowMessageHandler> handlers) {
        Objects.requireNonNull(handlers, "handlers must not be null");
        this.handlers =
                handlers.stream().collect(
                        Collectors.toUnmodifiableMap(
                                WorkflowMessageHandler::workflowType,
                                Function.identity()));
    }

    public WorkflowMessageHandler handlerFor(String workflowType) {
        WorkflowMessageHandler handler = handlers.get(workflowType);
        if (handler == null) {
            throw new IllegalArgumentException("No workflow handler is registered.");
        }
        return handler;
    }
}
