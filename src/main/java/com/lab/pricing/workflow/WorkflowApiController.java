package com.lab.pricing.workflow;

import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workflows")
public class WorkflowApiController {

    private final WorkflowSubmissionService submissionService;

    public WorkflowApiController(WorkflowSubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping
    public ResponseEntity<WorkflowExecutionResponse> submit(
            @RequestBody WorkflowSubmissionRequest request) {
        return ResponseEntity.accepted().body(submissionService.submit(request));
    }

    @GetMapping("/{executionId}")
    public ResponseEntity<WorkflowExecutionResponse> find(
            @PathVariable("executionId") UUID executionId,
            @RequestParam("tenantId") String tenantId) {
        return submissionService.find(tenantId, executionId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
