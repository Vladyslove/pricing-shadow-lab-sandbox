# ADR 0028: Keep DGS for the Current GraphQL Contract

- Status: Accepted

## Context

The API exposes a schema-first GraphQL endpoint through DGS alongside its
separate REST/OpenAPI contract (ADR 0006). The current SDL contains one
read-only calculation lookup and a small nested `Money` value; it has no
collections, entity relationships, mutations, or subscriptions.

The fetcher delegates to a read-only query service. Missing IDs return `null`;
malformed UUIDs are parsed in the fetcher and have no application-specific
GraphQL error mapping. The application has no Spring Security dependency or
explicit authorization layer. Current Kubernetes manifests expose the API
through a `ClusterIP` Service, not a public ingress.

At the initial review, GraphQL tests covered only the successful response
shape. Phases 57 and 59 subsequently added malformed-ID error mapping and an
operation-complexity limit, respectively. Authentication and schema
compatibility are still absent. No representative GraphQL workload or
performance baseline exists.

## Decision

- Keep DGS and the existing schema-first GraphQL contract. There is no
  demonstrated limitation or measured benefit that justifies replacing the
  current implementation or adding another API stack.
- Keep GraphQL and REST contracts distinct, as recorded in ADR 0006.
- Phase 59 applies a GraphQL Java operation-complexity ceiling of 100. This is
  a request bound, not an authenticated user quota or a production SLO; revisit
  it if the schema or representative workload grows.
- This decision does not authorize public exposure or a production rollout.
  Phase 57 maps malformed calculation IDs to a stable `BAD_REQUEST` error
  without returning parser details or the submitted ID. Before public exposure
  or adding collections/relationships, define and test authentication and
  authorization and schema compatibility checks.
- Add DataLoader only if future resolver paths introduce repeated
  relationship lookups; it is not needed for the current DTO-only query.

## Consequences

- The current small read-only endpoint keeps its existing implementation and
  has no migration or runtime cost.
- Internal network placement is not a substitute for application-level
  authorization if the endpoint becomes reachable from untrusted clients.
- Error semantics, query resource limits, and schema evolution remain explicit
  follow-up requirements before the API surface grows or becomes public.

## Evidence

- `src/main/resources/schema/pricing.graphqls`
- `src/main/java/com/lab/pricing/persistence/PriceCalculationDataFetcher.java`
- `src/main/java/com/lab/pricing/persistence/PriceCalculationQueryService.java`
- `src/test/java/com/lab/pricing/persistence/PricingApiIntegrationTest.java`
- `src/test/java/com/lab/pricing/persistence/KaratePriceApiContractTest.java`
- `src/main/resources/application.yml`
- `k8s/base/application/pricing-shadow-lab-service.yaml`
