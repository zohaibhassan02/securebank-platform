import type { Logger } from 'pino';
import {
  handleSuspiciousActivity,
  handleTransferCompleted,
  handleUserRegistered,
  routeAuthEvent,
  routeTransferEvent,
} from '../src/handlers';
import type { AuthEvent, TransferEvent } from '../src/domain';

function fakeLogger() {
  const info = jest.fn();
  const warn = jest.fn();
  const error = jest.fn();
  const logger = { info, warn, error } as unknown as Logger;
  return { logger, info, warn, error };
}

const authEvent = (overrides: Partial<AuthEvent>): AuthEvent => ({
  eventId: 'evt-1',
  eventType: 'USER_REGISTERED',
  userId: 'user-123',
  occurredAt: '2026-01-01T00:00:00Z',
  metadata: {},
  ...overrides,
});

const transferEvent = (overrides: Partial<TransferEvent>): TransferEvent => ({
  eventId: 'evt-2',
  eventType: 'TRANSFER_COMPLETED',
  transferId: 'tr-1',
  fromUserId: 'alice@example.com',
  toUserId: 'bob@example.com',
  amount: 30,
  currency: 'USD',
  occurredAt: '2026-01-01T00:00:00Z',
  ...overrides,
});

describe('handlers', () => {
  it('USER_REGISTERED logs a welcome notification to the user email', () => {
    const { logger, info } = fakeLogger();
    handleUserRegistered(authEvent({ metadata: { email: 'alice@example.com' } }), logger);

    expect(info).toHaveBeenCalledTimes(1);
    expect(info).toHaveBeenCalledWith(
      expect.objectContaining({ notification: 'welcome_email', to: 'alice@example.com', userId: 'user-123' }),
      'Sending welcome email',
    );
  });

  it('USER_REGISTERED tolerates missing email metadata', () => {
    const { logger, info } = fakeLogger();
    handleUserRegistered(authEvent({ metadata: {} }), logger);
    expect(info).toHaveBeenCalledWith(expect.objectContaining({ notification: 'welcome_email', to: null }), expect.any(String));
  });

  it('SUSPICIOUS_ACTIVITY logs a security alert keyed by userId and reason', () => {
    const { logger, warn } = fakeLogger();
    handleSuspiciousActivity(
      authEvent({ eventType: 'SUSPICIOUS_ACTIVITY', metadata: { reason: 'refresh_token_reuse' } }),
      logger,
    );
    expect(warn).toHaveBeenCalledWith(
      expect.objectContaining({ notification: 'security_alert', userId: 'user-123', reason: 'refresh_token_reuse' }),
      'Sending security alert',
    );
  });

  it('TRANSFER_COMPLETED sends a confirmation to both sender and receiver', () => {
    const { logger, info } = fakeLogger();
    handleTransferCompleted(transferEvent({}), logger);

    expect(info).toHaveBeenCalledTimes(2);
    const recipients = info.mock.calls.map((call) => (call[0] as { to: string }).to);
    expect(recipients).toEqual(['alice@example.com', 'bob@example.com']);
    expect(info).toHaveBeenCalledWith(
      expect.objectContaining({ notification: 'transfer_confirmation', amount: 30, currency: 'USD' }),
      'Sending transfer confirmation',
    );
  });

  it('routeAuthEvent ignores valid-but-unhandled event types without logging', () => {
    const { logger, info, warn } = fakeLogger();
    routeAuthEvent(authEvent({ eventType: 'LOGIN_SUCCESS' }), logger);
    expect(info).not.toHaveBeenCalled();
    expect(warn).not.toHaveBeenCalled();
  });

  it('routeTransferEvent ignores valid-but-unhandled event types', () => {
    const { logger, info } = fakeLogger();
    routeTransferEvent(transferEvent({ eventType: 'TRANSFER_FAILED', failureReason: 'x' }), logger);
    expect(info).not.toHaveBeenCalled();
  });
});
