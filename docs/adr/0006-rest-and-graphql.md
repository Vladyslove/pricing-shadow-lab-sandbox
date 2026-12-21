# ADR 0006: Keep REST and GraphQL Contracts Distinct

- Status: Proposed — API contract tests precede endpoint implementation

## Context

Different API styles serve different clients, and REST documentation should
not be mistaken for the GraphQL contract.

## Decision

Keep GraphQL SDL as its own schema-first contract. Describe the REST API with
generated OpenAPI rather than maintaining a second hand-written REST schema.
Tests capture the existing REST JSON shape, GraphQL response, and transaction
boundary before adding the endpoint/data-fetcher implementation.

## Consequences

- REST and GraphQL evolve through their respective contracts.
- API contract tests verify the public shape independently of persistence rules.
- The tests-first commit is expected to fail until the API adapters are added.
