# ADR 0005: Persist Calculation History Separately From Entity Revisions

- Status: Proposed — tests commit records the persistence/audit contract

## Context

Pricing needs both mutable current-state persistence and an explanation of the
inputs/rules that produced a calculation.

## Decision

Use PostgreSQL and Flyway for schema ownership, Envers for entity revisions,
and an immutable audit snapshot for the original calculation inputs.
Tests define the expected snapshot serialization and persisted calculation
behavior before the adapter/schema implementation is committed.

## Consequences

- Database changes are versioned and reproducible.
- Entity revision history and calculation explanation remain separate concepts.
- The tests-first commit is expected to fail until persistence entities,
  repositories, and initial migrations are implemented.
