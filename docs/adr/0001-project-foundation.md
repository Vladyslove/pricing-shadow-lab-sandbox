# ADR 0001: Keep the Learning Lab Self-Contained

- Status: Accepted

## Context

The repository is a personal learning project and should be understandable
without external company systems, customer data, or credentials.

## Decision

Use synthetic examples, local development defaults, public technical
documentation, and explicit statements about unverified cloud deployment.

## Consequences

- The project can be reviewed and built independently.
- Cloud examples remain opt-in and must not provision resources automatically.
