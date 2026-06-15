# transaction-service

Orchestrates money transfers between users as a **saga**. A Spring Boot resource server backed by
MongoDB; it records a transfer, resolves the recipient via auth-service, and drives debit/credit
through Kafka events, reconciling the final state from the result event.

- **Port:** `9200`
- **Stack:** Spring Boot 3.3, Spring Security 6 resource server, MongoDB, Kafka, WebClient
- **Persistence:** MongoDB (`transaction_db`) — transfers + idempotency keys
- **Events:** publishes `TRANSFER_REQUESTED` to `transaction.events`; consumes the
  `TRANSFER_COMPLETED` / `TRANSFER_FAILED` result events

See [ADR-004](../../docs/ADRs/ADR-004-saga-transfers.md) for why this is an orchestration-style saga
rather than a distributed transaction.

## Flow

1. `POST /transfers` validates the request and resolves the recipient via auth-service
   `GET /api/v1/users/lookup` (recipient email is form-encoded so `+` addresses resolve correctly).
2. A `PENDING` transfer is persisted and `TRANSFER_REQUESTED` is emitted.
3. wallet-service debits the sender and credits the recipient, emitting a result event.
4. transaction-service consumes the result and flips the transfer to `COMPLETED` / `FAILED`.

An `Idempotency-Key` header makes `POST /transfers` safe to retry — the same key returns the original
transfer instead of creating a duplicate.

## Endpoints (`/api/v1/transactions`, Bearer required)

| Method | Path | Purpose |
|--------|------|---------|
| POST | `/transfers` | Initiate a transfer (`{ "toUserEmail", "amount", "currency" }`); returns `PENDING` |
| GET | `/transfers/{id}` | Fetch a transfer's current status |

## Environment variables

| Variable | Default | Description |
|----------|---------|-------------|
| `MONGODB_URI` | `mongodb://mongo:27017/transaction_db` | MongoDB connection |
| `KAFKA_BOOTSTRAP_SERVERS` | `kafka:9092` | Kafka brokers |
| `AUTH_JWK_SET_URI` | `http://localhost:9000/oauth2/jwks` | JWKS endpoint for token validation |
| `AUTH_SERVICE_URI` | `http://localhost:9000` | auth-service base URI (recipient lookup) |

## Run locally

```bash
docker compose up -d
./mvnw spring-boot:run -pl services/transaction-service -Dspring-boot.run.profiles=local
```

## Run tests

```bash
./mvnw -pl services/transaction-service test
./mvnw -pl services/transaction-service verify    # integration tests (needs Docker)
```
