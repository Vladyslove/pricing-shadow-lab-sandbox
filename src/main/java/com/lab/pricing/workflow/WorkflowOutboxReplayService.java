package com.lab.pricing.workflow;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "pricing.workflow.sqs", name = "enabled", havingValue = "true")
public class WorkflowOutboxReplayService {

    private final WorkflowOutboxRepository outboxRepository;

    public WorkflowOutboxReplayService(WorkflowOutboxRepository outboxRepository) {
        this.outboxRepository =
                Objects.requireNonNull(outboxRepository, "outboxRepository must not be null");
    }

    public boolean replay(UUID eventId) {
        Objects.requireNonNull(eventId, "eventId must not be null");
        return outboxRepository.replayDeadLetter(eventId, Instant.now()) == 1;
    }
}
