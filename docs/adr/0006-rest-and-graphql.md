# ADR 0006: Keep REST and GraphQL Contracts Distinct

- Status: Accepted

## Context

Different API styles serve different clients, and REST documentation should
not be mistaken for the GraphQL contract.

## Decision

Keep GraphQL SDL as its own schema-first contract. Describe the REST API with
generated OpenAPI rather than maintaining a second hand-written REST schema.
Expose persisted calculations through a REST controller and a DGS data
fetcher, both backed by a read-only transactional query service. Tests capture
the REST JSON shape, GraphQL response, and transaction boundary. Karate
configuration maps the test's base URL and calculation ID system properties.

## Consequences

- REST and GraphQL evolve through their respective contracts.
- API contract tests verify the public shape independently of persistence rules.
- Keep transaction boundaries in services, outside response serialization.
- Karate sends GraphQL queries as raw text rather than JavaScript expressions.
