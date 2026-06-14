import { z } from 'zod';

const envSchema = z.object({
  KAFKA_BROKERS: z.string().default('localhost:29092'),
  KAFKA_CLIENT_ID: z.string().default('notification-service'),
  KAFKA_GROUP_ID: z.string().default('notification-service'),
  AUTH_EVENTS_TOPIC: z.string().default('auth.events'),
  TRANSACTION_EVENTS_TOPIC: z.string().default('transaction.events'),
  DLQ_TOPIC: z.string().default('notification.dlq'),
  HEALTH_PORT: z.coerce.number().int().positive().default(3000),
  LOG_LEVEL: z.string().default('info'),
  // Consume only new events by default; a notification service shouldn't replay history on deploy.
  KAFKA_FROM_BEGINNING: z.enum(['true', 'false']).default('false'),
});

export interface Config {
  brokers: string[];
  clientId: string;
  groupId: string;
  authTopic: string;
  transactionTopic: string;
  dlqTopic: string;
  healthPort: number;
  logLevel: string;
  fromBeginning: boolean;
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const parsed = envSchema.parse(env);
  return {
    brokers: parsed.KAFKA_BROKERS.split(',').map((broker) => broker.trim()).filter((broker) => broker.length > 0),
    clientId: parsed.KAFKA_CLIENT_ID,
    groupId: parsed.KAFKA_GROUP_ID,
    authTopic: parsed.AUTH_EVENTS_TOPIC,
    transactionTopic: parsed.TRANSACTION_EVENTS_TOPIC,
    dlqTopic: parsed.DLQ_TOPIC,
    healthPort: parsed.HEALTH_PORT,
    logLevel: parsed.LOG_LEVEL,
    fromBeginning: parsed.KAFKA_FROM_BEGINNING === 'true',
  };
}
