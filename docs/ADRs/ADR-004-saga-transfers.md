# ADR-004: Orchestration-style saga for transfers

- **Status:** Accepted
- **Date:** 2025
- **Context tags:** transactions, consistency, messaging

## Context

A transfer moves money from one user's wallet to another's. Crucially, **the sender's and recipient's
balances are owned by a different service (wallet-service) than the one initiating the transfer
(transaction-service)**, and each service has its own MongoDB. There is no shared database transaction
that can atomically debit one wallet and credit another.

Options considered:

1. **Two-phase commit (2PC)** across services — strong consistency but heavy, blocking, poorly
   supported across MongoDB + service boundaries, and a single point of coordination failure.
2. **Choreography saga** — services react to each other's events with no central coordinator. Simple
   to start but the end-to-end flow becomes implicit and hard to follow/observe.
3. **Orchestration saga** — one service owns the transfer's lifecycle and drives the steps.

## Decision

Use an **orchestration-style saga** with `transaction-service` as the orchestrator:

1. Persist the transfer as `PENDING`, then emit `TRANSFER_REQUESTED` to `transaction.events`.
2. wallet-service performs the debit/credit and emits a `TRANSFER_COMPLETED` / `TRANSFER_FAILED`
   result.
3. transaction-service consumes the result and transitions the transfer to its terminal state.

Supporting properties:

- **Idempotency** — `POST /transfers` honours an `Idempotency-Key`, so client retries don't double-spend.
- **Eventual consistency** — the API returns `PENDING` immediately; the terminal state is reconciled
  from the result event.

## Consequences

**Positive**
- No distributed locks or 2PC; services stay loosely coupled over Kafka.
- The transfer lifecycle lives in one place (the orchestrator), which is easy to reason about, observe
  and extend with compensation.
- Idempotency makes the initiating call safe to retry.

**Negative / trade-offs**
- **Eventual, not immediate, consistency** — a just-initiated transfer reads as `PENDING` until the
  saga settles (visible in the end-to-end test, where the sender balance updates a moment after the
  request returns).
- Failure handling/compensation logic is the saga's responsibility; more moving parts than a single
  ACID transaction.
- Requires the message bus to be available and partitions sized for ordering guarantees.
