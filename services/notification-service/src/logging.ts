import pino, { Logger } from 'pino';

/**
 * Structured JSON logger. Notification "deliveries" are emitted as log records (no real email),
 * tagged with a {@code notification} field so they can be filtered downstream.
 */
export function createLogger(level: string): Logger {
  return pino({
    level,
    base: { service: 'notification-service' },
    timestamp: pino.stdTimeFunctions.isoTime,
  });
}

export type { Logger };
