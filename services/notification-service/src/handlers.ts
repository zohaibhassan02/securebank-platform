import type { Logger } from 'pino';
import type { AuthEvent, TransferEvent } from './domain';

/**
 * Compile-time exhaustiveness guard: if a new event type is added to a union without a matching
 * switch case, this call fails to type-check (the argument is no longer `never`).
 */
export function assertNever(value: never): never {
  throw new Error(`Unhandled event type: ${String(value)}`);
}

function asString(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

export function handleUserRegistered(event: AuthEvent, logger: Logger): void {
  logger.info(
    {
      notification: 'welcome_email',
      channel: 'email',
      to: asString(event.metadata['email']),
      userId: event.userId ?? null,
      eventId: event.eventId,
    },
    'Sending welcome email',
  );
}

export function handleSuspiciousActivity(event: AuthEvent, logger: Logger): void {
  logger.warn(
    {
      notification: 'security_alert',
      channel: 'email',
      // SUSPICIOUS_ACTIVITY carries no email — alert is keyed by userId + reason.
      userId: event.userId ?? null,
      reason: asString(event.metadata['reason']),
      ipAddress: event.ipAddress ?? null,
      eventId: event.eventId,
    },
    'Sending security alert',
  );
}

export function handleTransferCompleted(event: TransferEvent, logger: Logger): void {
  for (const recipient of [event.fromUserId, event.toUserId]) {
    logger.info(
      {
        notification: 'transfer_confirmation',
        channel: 'email',
        to: recipient,
        transferId: event.transferId,
        amount: event.amount,
        currency: event.currency,
        eventId: event.eventId,
      },
      'Sending transfer confirmation',
    );
  }
}

/** Route a validated auth event. Unhandled-but-valid types are intentional no-ops. */
export function routeAuthEvent(event: AuthEvent, logger: Logger): void {
  switch (event.eventType) {
    case 'USER_REGISTERED':
      return handleUserRegistered(event, logger);
    case 'SUSPICIOUS_ACTIVITY':
      return handleSuspiciousActivity(event, logger);
    case 'LOGIN_SUCCESS':
    case 'LOGIN_FAILURE':
    case 'TOKEN_ISSUED':
    case 'TOKEN_REVOKED':
      return;
    default:
      return assertNever(event.eventType);
  }
}

/** Route a validated transfer event. Unhandled-but-valid types are intentional no-ops. */
export function routeTransferEvent(event: TransferEvent, logger: Logger): void {
  switch (event.eventType) {
    case 'TRANSFER_COMPLETED':
      return handleTransferCompleted(event, logger);
    case 'TRANSFER_REQUESTED':
    case 'TRANSFER_FAILED':
      return;
    default:
      return assertNever(event.eventType);
  }
}
