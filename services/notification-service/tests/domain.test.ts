import { authEventSchema, transferEventSchema } from '../src/domain';

describe('authEventSchema', () => {
  const valid = {
    eventId: 'evt-1',
    eventType: 'USER_REGISTERED',
    userId: 'user-123',
    occurredAt: '2026-01-01T00:00:00Z',
    metadata: { email: 'alice@example.com' },
  };

  it('accepts a well-formed auth event and defaults metadata', () => {
    const result = authEventSchema.safeParse({ ...valid, metadata: undefined });
    expect(result.success).toBe(true);
    if (result.success) {
      expect(result.data.metadata).toEqual({});
      expect(result.data.eventType).toBe('USER_REGISTERED');
    }
  });

  it('rejects an unknown event type', () => {
    const result = authEventSchema.safeParse({ ...valid, eventType: 'NOT_A_REAL_TYPE' });
    expect(result.success).toBe(false);
  });

  it('rejects a missing eventId', () => {
    const { eventId, ...withoutId } = valid;
    void eventId;
    expect(authEventSchema.safeParse(withoutId).success).toBe(false);
  });

  it('rejects a wrong-typed field', () => {
    expect(authEventSchema.safeParse({ ...valid, userId: 42 }).success).toBe(false);
  });
});

describe('transferEventSchema', () => {
  const valid = {
    eventId: 'evt-2',
    eventType: 'TRANSFER_COMPLETED',
    transferId: 'tr-1',
    fromUserId: 'alice@example.com',
    toUserId: 'bob@example.com',
    amount: 30,
    currency: 'USD',
    occurredAt: '2026-01-01T00:00:00Z',
  };

  it('accepts a well-formed transfer event', () => {
    expect(transferEventSchema.safeParse(valid).success).toBe(true);
  });

  it('rejects a missing amount', () => {
    const { amount, ...withoutAmount } = valid;
    void amount;
    expect(transferEventSchema.safeParse(withoutAmount).success).toBe(false);
  });

  it('rejects a non-numeric amount', () => {
    expect(transferEventSchema.safeParse({ ...valid, amount: '30' }).success).toBe(false);
  });

  it('rejects a malformed currency code', () => {
    expect(transferEventSchema.safeParse({ ...valid, currency: 'DOLLARS' }).success).toBe(false);
  });
});
