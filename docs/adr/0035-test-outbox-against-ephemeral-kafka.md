# ADR 0035: Test the Price Outbox Against an Ephemeral Kafka Broker

- Status: Accepted for local integration testing

## Context

The price-update outbox integration test previously used Spring's Embedded
Kafka. That is useful for fast consumer tests but does not exercise the outbox
publisher against a containerized Kafka broker. AWS access is currently
unavailable, and the roadmap calls for bounded Kafka reliability learning
without deploying a broker into EKS.

## Decision

- Run the existing price-update outbox integration test against a pinned Apache
  Kafka Testcontainers broker and PostgreSQL Testcontainers database.
- Verify the actual Kafka record key is the stable outbox event ID and decode
  the record payload using the existing Avro contract.
- Keep the broker ephemeral and test-scoped. Do not add a shared broker,
  Docker Compose service, Kubernetes manifest, Terraform resource, or AWS
  dependency.
- Keep the inbound price-update consumer test on Embedded Kafka; replacing its
  test broker is outside this bounded slice.

## Consequences

- Local and CI integration tests exercise the outgoing outbox publisher against
  an actual Kafka broker process with no AWS resources.
- The focused integration test now requires a working Docker-compatible
  Testcontainers runtime and takes longer than an Embedded Kafka test.
- This test does not provide persistent broker access, production retention,
  ACL validation, multiple-broker behavior, or cloud cost measurements.
- Kafka remains disabled by default in application configuration and no live
  broker or production workload was changed.

## Evidence

- `src/test/java/com/lab/pricing/events/PriceUpdateOutboxIntegrationTest.java`
- `docs/architecture-investigation-roadmap.md`
- `docs/runbooks/kafka-outbox-local.md`
