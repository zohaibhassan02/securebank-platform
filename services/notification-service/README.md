# notification-service

The one **Node.js** service. A Kafka consumer that turns authentication and transaction events into
(mock) notifications — demonstrating polyglot interop over the event bus. Invalid events are routed
to a dead-letter topic instead of crashing the consumer.

- **Health port:** `3000` (`GET /health`)
- **Stack:** Node 20, TypeScript, KafkaJS, Fastify (health), Zod (config + event validation), Pino
- **Consumes:** `auth.events`, `transaction.events`
- **Dead-letter:** `notification.dlq`

Events are validated with Zod on the way in; anything that fails validation is published to the DLQ
with context, so a single malformed message can't block the partition.

## Environment variables

| Variable | Default | Description |
|----------|---------|-------------|
| `KAFKA_BROKERS` | `localhost:29092` | Comma-separated brokers |
| `KAFKA_CLIENT_ID` | `notification-service` | Kafka client id |
| `KAFKA_GROUP_ID` | `notification-service` | Consumer group id |
| `AUTH_EVENTS_TOPIC` | `auth.events` | Auth events topic |
| `TRANSACTION_EVENTS_TOPIC` | `transaction.events` | Transaction events topic |
| `DLQ_TOPIC` | `notification.dlq` | Dead-letter topic |
| `KAFKA_FROM_BEGINNING` | `false` | Replay history on startup when `true` |
| `HEALTH_PORT` | `3000` | Health endpoint port |
| `LOG_LEVEL` | `info` | Pino log level |

Copy `.env.example` to `.env` for local overrides.

## Run locally

```bash
docker compose up -d                 # mongo + kafka + redis
cd services/notification-service
npm ci
npm run build
npm start
# health: curl http://localhost:3000/health
```

## Run tests

```bash
cd services/notification-service
npm test            # Jest unit + integration tests (integration uses Testcontainers / Docker)
npm run test:unit   # unit tests only (no Docker)
npm run lint        # ESLint
npm run typecheck   # tsc --noEmit
```
