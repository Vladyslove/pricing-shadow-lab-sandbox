# ADR 0011: Keep a Modular Monolith With a Pure Pricing Core

- Status: Superseded for pricing execution by [ADR 0023](0023-pricing-engine-service.md)
- Date: 2026-12-20

## Context

The lab includes pricing rules alongside persistence, REST/GraphQL, Kafka, and
batch examples. Splitting these into independently deployed services would add
network failures, deployment overhead, and distributed consistency concerns
before the boundaries have demonstrated independent operational value.

## Decision

Keep one Spring Boot deployable. Place framework-independent pricing models,
calculations, migration routing, and shadow comparison in the `pricing-core`
Gradle subproject. Infrastructure adapters may depend on the core; the core may
not depend on those adapters.

## Consequences

- Pricing logic can be compiled and tested without Spring or a database.
- ArchUnit protects the explicit core package set, forbids adapter/framework
  dependencies, and checks for cycles.
- API DTOs, JPA entities, and event schemas remain in their owning adapters.
- A future service extraction requires a concrete scaling, release, ownership,
  security, or reliability need.
