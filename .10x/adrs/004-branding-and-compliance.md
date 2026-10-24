# ADR-004: Productivity-first branding with honest disclosure
**Status:** Accepted · **Date:** 2026-10-22 · **Feature:** overtime-v1 · **Author:** 10x-Team (CTO + PM)

## Context
The game mechanic looks like gambling; the product is a wellbeing blocker. Stores classify by mechanics and declarations, not tone.

## Decision
Lead with the limiter; frame cards as an optional, separate twist; ban gambling vocabulary in UI/store copy; ship harm limits as headline features; and declare the simulated card game truthfully in content-rating questionnaires and listings (no real money, no cash value, nothing purchasable).

## Alternatives Considered
| Alternative | Pros | Cons | Why Not |
|---|---|---|---|
| Hide the game in listings | Lower rating | Policy violation, takedown risk | Dishonest and fragile |
| Drop the game | No classification risk | Removes the moat | User wants it |
| Real-money or purchasable minutes | Revenue | Real gambling regulation | Explicitly out |

## Consequences
+ Defensible with reviewers; copy matches product behaviour.
- Likely 17+ / simulated gambling rating limits the audience.
- Minutes must never be purchasable or transferable, ever (hard product rule).

## Risks
Reviewer disagreement on category; keep a one-page compliance note in `docs/` before submission (not built in v1).

## Dependencies
Copy rules apply to Android strings, server strings and future iOS.
