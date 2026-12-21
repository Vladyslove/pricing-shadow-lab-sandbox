# ADR 0003: Preserve and Replace Pricing Behavior Deliberately

- Status: Proposed — tests commit records expected behavior; implementation
  follows in the next milestone commit.

## Context

Replacing legacy pricing risks changing undocumented edge-case behavior.
Equivalent output must be distinguished from intentional rule corrections.

## Decision

Model a legacy reference calculator and a new calculator. Characterization
tests record the reference behavior before pricing rules are changed.
Tests also cover tax modes, FX input, discount allocation, and rounding
boundaries before adding the production implementation.

## Consequences

- Rule changes have focused examples and explicit rounding/tax decisions.
- The legacy calculator is a synthetic lab implementation, not client code.
- The test-first commit is expected to fail until the pricing calculators and
  supporting models are added.
