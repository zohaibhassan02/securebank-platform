# ADR-003: MongoDB over PostgreSQL for the auth domain

- **Status:** Accepted
- **Date:** 2025
- **Context tags:** persistence

## Context

Each service needs a primary datastore. The auth domain holds users, OAuth clients, and refresh-token
families; wallet/transaction hold balances, ledgers and transfers. PostgreSQL would be the default
"safe" relational choice; the alternative considered is MongoDB 7.

The deciding factors for *this* project:

- The dominant access patterns are **document-shaped, single-aggregate** lookups: load a user by
  email, a wallet by user id, a transfer by id. There are no rich cross-entity relational queries or
  reporting joins in scope.
- Refresh-token families and audit-style records are naturally nested/append-shaped documents.
- The stack brief calls for demonstrating MongoDB; it also keeps one database engine across services.

## Decision

Use **MongoDB 7** as the primary datastore for all stateful services (`auth_db`, `wallet_db`,
`transaction_db`), via Spring Data MongoDB. Redis is used separately for rate-limiting (not as a
primary store).

Money is stored as exact `BigDecimal` (Mongo `Decimal128`), never floating point.

## Consequences

**Positive**
- Aggregate-per-document maps cleanly to the domain; no ORM/relational-impedance overhead.
- One datastore technology to run, back up and reason about across services.
- Schema flexibility suited a fast-moving portfolio build.

**Negative / trade-offs**
- **No multi-document ACID transaction is used for transfers.** This is the main reason transfers are
  a saga rather than a single DB transaction ([ADR-004](ADR-004-saga-transfers.md)). MongoDB *does*
  support multi-document transactions on a replica set, but coordinating a debit and credit that live
  in different *services* needs a saga regardless of engine.
- Relational integrity (foreign keys, joins) is enforced in application code, not the database.
- For a real bank ledger, a strongly-consistent relational store (or an append-only event-sourced
  ledger) would deserve serious consideration.
