# wallet-service

Holds each user's balance and applies money movements. A Spring Boot **resource server** (validates
JWTs from auth-service) backed by MongoDB; participates in the transfer saga by debiting/crediting
wallets in response to transaction events.

- **Port:** `9100`
- **Stack:** Spring Boot 3.3, Spring Security 6 resource server, MongoDB, Kafka
- **Persistence:** MongoDB (`wallet_db`) — wallets + wallet transaction ledger
- **Events:** publishes to `wallet.events`; consumes transfer commands from `transaction.events`

A wallet is **auto-created on first deposit**. Balances are stored as exact `BigDecimal` money
values; withdrawals are rejected when the balance is insufficient.

## Endpoints (`/api/v1/wallets`, Bearer required)

| Method | Path | Purpose |
|--------|------|---------|
| GET | `/me` | Get the caller's wallet (404 if not yet created) |
| POST | `/me/deposit` | Deposit funds (`{ "amount": 100.00, "currency": "USD" }`) |
| POST | `/me/withdraw` | Withdraw funds (rejected on insufficient balance) |
| GET | `/me/transactions?page=&size=` | Paginated wallet transaction history |

Identity comes from the JWT subject; there is no user-supplied wallet id, which closes off IDOR (see
[SECURITY.md](../../docs/SECURITY.md)).

## Environment variables

| Variable | Default | Description |
|----------|---------|-------------|
| `MONGODB_URI` | `mongodb://mongo:27017/wallet_db` | MongoDB connection |
| `KAFKA_BOOTSTRAP_SERVERS` | `kafka:9092` | Kafka brokers |
| `AUTH_JWK_SET_URI` | `http://localhost:9000/oauth2/jwks` | JWKS endpoint for token validation |
| `WALLET_BASE_CURRENCY` | `USD` | Default/base currency |

## Run locally

```bash
docker compose up -d
./mvnw spring-boot:run -pl services/wallet-service -Dspring-boot.run.profiles=local
```

## Run tests

```bash
./mvnw -pl services/wallet-service test
./mvnw -pl services/wallet-service verify    # integration tests (needs Docker)
```
