# ADR 0010: Generate OpenAPI From the REST Implementation

- Status: Proposed — generated API metadata is verified before annotation changes

## Context

A manually maintained REST JSON contract can drift from the Spring controller.

## Decision

Generate OpenAPI 3 from Spring annotations with Springdoc and verify the
price-lookup path, UUID parameter, response codes, and response schema in a
test. The REST method has an explicit operation ID and documents both success
and not-found responses.

## Consequences

- `/v3/api-docs` is the machine-readable REST contract.
- GraphQL SDL and the Kafka Avro schema remain independent contracts.
- The tests-first commit is expected to fail until the operation metadata exists.
