# ADR 0004: Compare Shadow Results Without Changing the Served Price

- Status: Proposed — tests commit records expected behavior; implementation
  follows in the next milestone commit.

## Context

A new pricing path should be evaluated before it becomes authoritative for
requests.

## Decision

Run the new calculation as a comparison path and classify differences such as
data, FX, rounding, or logic mismatches. Keep route choice separate from
comparison and bound asynchronous work.
Tests define expected classifications, deterministic canary selection, summary
gates, and bounded asynchronous execution behavior.

## Consequences

- Shadow results do not replace the legacy response.
- A production divergence threshold must have an agreed formula and owner;
  sample thresholds in this lab are illustrative.
- The test-first commit is expected to fail until comparison and routing
  implementation is added.
