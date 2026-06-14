import { Kafka, type Consumer, type Producer, type EachMessagePayload } from 'kafkajs';
import type { Logger } from 'pino';
import type { Config } from './config';
import { authEventSchema, transferEventSchema } from './domain';
import { routeAuthEvent, routeTransferEvent } from './handlers';

/**
 * Subscribes to the auth and transaction topics, validates each message against the matching schema,
 * and routes valid events to handlers. Anything that fails to parse/validate (or throws while being
 * handled) is forwarded to the dead-letter topic so a single bad message can't poison the partition.
 */
export class NotificationConsumer {
  private readonly kafka: Kafka;
  private readonly consumer: Consumer;
  private readonly producer: Producer;
  private connected = false;

  constructor(
    private readonly config: Config,
    private readonly logger: Logger,
  ) {
    this.kafka = new Kafka({ clientId: config.clientId, brokers: config.brokers });
    this.consumer = this.kafka.consumer({ groupId: config.groupId });
    this.producer = this.kafka.producer({ allowAutoTopicCreation: false });
  }

  isConnected(): boolean {
    return this.connected;
  }

  async start(): Promise<void> {
    await this.ensureTopics();
    await this.producer.connect();
    await this.consumer.connect();
    await this.consumer.subscribe({
      topics: [this.config.authTopic, this.config.transactionTopic],
      fromBeginning: this.config.fromBeginning,
    });

    this.consumer.on(this.consumer.events.GROUP_JOIN, () => {
      this.connected = true;
    });
    this.consumer.on(this.consumer.events.CRASH, () => {
      this.connected = false;
    });
    this.consumer.on(this.consumer.events.STOP, () => {
      this.connected = false;
    });
    this.consumer.on(this.consumer.events.DISCONNECT, () => {
      this.connected = false;
    });

    await this.consumer.run({ eachMessage: (payload) => this.handleMessage(payload) });
  }

  async stop(): Promise<void> {
    this.connected = false;
    await this.consumer.disconnect();
    await this.producer.disconnect();
  }

  private async ensureTopics(): Promise<void> {
    const admin = this.kafka.admin();
    await admin.connect();
    try {
      // createTopics is a no-op when a topic already exists, so the owning service's definition wins.
      // The input topics must be declared with the SAME partition count their owners use (3); declaring
      // them with a different count would let a concurrent-boot rebalance assign newly-discovered
      // partitions at the latest offset and skip in-flight messages. We own only the DLQ.
      await admin.createTopics({
        waitForLeaders: true,
        topics: [
          { topic: this.config.authTopic, numPartitions: 3 },
          { topic: this.config.transactionTopic, numPartitions: 3 },
          { topic: this.config.dlqTopic, numPartitions: 1 },
        ],
      });
    } finally {
      await admin.disconnect();
    }
  }

  private async handleMessage({ topic, message }: EachMessagePayload): Promise<void> {
    const raw = message.value?.toString() ?? '';
    const key = message.key?.toString() ?? null;

    let parsed: unknown;
    try {
      parsed = JSON.parse(raw);
    } catch (error) {
      await this.deadLetter(topic, raw, key, `invalid_json: ${(error as Error).message}`);
      return;
    }

    try {
      if (topic === this.config.authTopic) {
        const result = authEventSchema.safeParse(parsed);
        if (!result.success) {
          await this.deadLetter(topic, raw, key, `schema_validation_failed: ${result.error.message}`);
          return;
        }
        routeAuthEvent(result.data, this.logger);
      } else if (topic === this.config.transactionTopic) {
        const result = transferEventSchema.safeParse(parsed);
        if (!result.success) {
          await this.deadLetter(topic, raw, key, `schema_validation_failed: ${result.error.message}`);
          return;
        }
        routeTransferEvent(result.data, this.logger);
      } else {
        await this.deadLetter(topic, raw, key, 'unexpected_topic');
      }
    } catch (error) {
      await this.deadLetter(topic, raw, key, `processing_error: ${(error as Error).message}`);
    }
  }

  private async deadLetter(sourceTopic: string, raw: string, key: string | null, reason: string): Promise<void> {
    this.logger.warn({ sourceTopic, reason, key }, 'Routing event to dead-letter topic');
    await this.producer.send({
      topic: this.config.dlqTopic,
      messages: [
        {
          key,
          value: raw,
          headers: {
            'x-source-topic': sourceTopic,
            'x-error-reason': reason,
            'x-failed-at': new Date().toISOString(),
          },
        },
      ],
    });
  }
}
