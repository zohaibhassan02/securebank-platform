import { KafkaContainer, type StartedKafkaContainer } from '@testcontainers/kafka';
import { Kafka, type Producer } from 'kafkajs';
import type { Logger } from 'pino';
import { NotificationConsumer } from '../src/consumers';
import type { Config } from '../src/config';

interface Captured {
  level: 'info' | 'warn' | 'error';
  obj: Record<string, unknown>;
  msg?: string;
}

function capturingLogger(): { logger: Logger; records: Captured[] } {
  const records: Captured[] = [];
  const make = (level: Captured['level']) => (obj: Record<string, unknown>, msg?: string): void => {
    records.push({ level, obj, msg });
  };
  const logger = { info: make('info'), warn: make('warn'), error: make('error') } as unknown as Logger;
  return { logger, records };
}

async function waitFor(predicate: () => boolean, timeoutMs = 30000): Promise<void> {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    if (predicate()) {
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 250));
  }
  throw new Error('Timed out waiting for condition');
}

describe('notification-service integration', () => {
  let container: StartedKafkaContainer;
  let kafka: Kafka;
  let producer: Producer;
  let consumer: NotificationConsumer;
  let brokers: string[];

  beforeAll(async () => {
    container = await new KafkaContainer('confluentinc/cp-kafka:7.7.1').withKraft().start();
    brokers = [`${container.getHost()}:${container.getMappedPort(9093)}`];
    kafka = new Kafka({ clientId: 'integration-test', brokers });
    producer = kafka.producer();
    await producer.connect();
  }, 180000);

  afterAll(async () => {
    await consumer?.stop().catch(() => undefined);
    await producer?.disconnect().catch(() => undefined);
    await container?.stop().catch(() => undefined);
  });

  it('handles valid events and dead-letters invalid ones', async () => {
    const config: Config = {
      brokers,
      clientId: 'notification-it',
      groupId: `notification-it-${Date.now()}`,
      authTopic: 'auth.events',
      transactionTopic: 'transaction.events',
      dlqTopic: 'notification.dlq',
      healthPort: 0,
      logLevel: 'silent',
      fromBeginning: true,
    };
    const { logger, records } = capturingLogger();
    consumer = new NotificationConsumer(config, logger);
    await consumer.start();
    await waitFor(() => consumer.isConnected(), 60000);

    await producer.send({
      topic: 'auth.events',
      messages: [
        {
          value: JSON.stringify({
            eventId: 'a1',
            eventType: 'USER_REGISTERED',
            userId: 'u1',
            occurredAt: '2026-01-01T00:00:00Z',
            metadata: { email: 'alice@example.com' },
          }),
        },
      ],
    });
    await producer.send({
      topic: 'transaction.events',
      messages: [
        {
          value: JSON.stringify({
            eventId: 't1',
            eventType: 'TRANSFER_COMPLETED',
            transferId: 'tr1',
            fromUserId: 'alice@example.com',
            toUserId: 'bob@example.com',
            amount: 30,
            currency: 'USD',
            occurredAt: '2026-01-01T00:00:00Z',
          }),
        },
      ],
    });
    // Malformed JSON -> dead-letter.
    await producer.send({ topic: 'auth.events', messages: [{ value: '{ not valid json' }] });

    await waitFor(
      () =>
        records.some((r) => r.obj['notification'] === 'welcome_email') &&
        records.filter((r) => r.obj['notification'] === 'transfer_confirmation').length >= 2,
      60000,
    );

    const dlq = await collectMessages('notification.dlq', 1, 30000);
    expect(dlq.length).toBeGreaterThanOrEqual(1);
    expect(dlq[0]).toContain('not valid json');
  }, 150000);

  async function collectMessages(topic: string, minCount: number, timeoutMs: number): Promise<string[]> {
    const checkConsumer = kafka.consumer({ groupId: `dlq-check-${Date.now()}` });
    await checkConsumer.connect();
    await checkConsumer.subscribe({ topic, fromBeginning: true });
    const out: string[] = [];
    await checkConsumer.run({
      eachMessage: async ({ message }) => {
        out.push(message.value?.toString() ?? '');
      },
    });
    try {
      await waitFor(() => out.length >= minCount, timeoutMs);
    } finally {
      await checkConsumer.disconnect();
    }
    return out;
  }
});
