# ADR 0002: Model Money and Rounding Explicitly

- Status: Proposed — tests commit records expected behavior; implementation
  follows in the next milestone commit.

## Context

Binary floating-point is unsuitable as the source of truth for decimal prices.
Currency precision and the point of rounding can change a final amount.
This milestone first records these expectations as executable core tests.

## Decision

Represent monetary values with `BigDecimal` plus `Currency`. Keep rounding
mode and line-item-versus-cart rounding contract explicit in the pricing input.
The tests cover currency scale, amount normalization, and both rounding modes.

## Consequences

- Callers cannot silently mix amounts from different currencies.
- The test-first commit is expected to fail until the domain and calculation
  types are implemented.
