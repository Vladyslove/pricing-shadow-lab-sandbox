# ADR 0002: Model Money and Rounding Explicitly

- Status: Accepted

## Context

Binary floating-point is unsuitable as the source of truth for decimal prices.
Currency precision and the point of rounding can change a final amount.
This milestone first records these expectations as executable core tests.

## Decision

Represent monetary values with `BigDecimal` plus `Currency`. Keep rounding
mode and line-item-versus-cart rounding contract explicit in the pricing input.
Tests cover currency scale, amount normalization, and both rounding modes.

## Consequences

- Callers cannot silently mix amounts from different currencies.
- Currency-specific scale is normalized at the `Money` boundary.
- Intermediate calculations retain decimal precision; the selected rounding
  contract controls monetary rounding.
