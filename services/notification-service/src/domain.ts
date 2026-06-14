import { z } from 'zod';

/**
 * Zod schemas mirroring the JSON contracts emitted by auth-service (`auth.events`) and
 * transaction-service (`transaction.events`). These are the validation source of truth for inbound
 * messages; anything that fails to parse is dead-lettered.
 *
 * NB: there is no shared schema across services — these restate the producers' contracts. In a larger
 * system this would be a shared definition (e.g. a schema registry).
 */

export const AUTH_EVENT_TYPES = [
  'USER_REGISTERED',
  'LOGIN_SUCCESS',
  'LOGIN_FAILURE',
  'TOKEN_ISSUED',
  'TOKEN_REVOKED',
  'SUSPICIOUS_ACTIVITY',
] as const;

export const TRANSFER_EVENT_TYPES = [
  'TRANSFER_REQUESTED',
  'TRANSFER_COMPLETED',
  'TRANSFER_FAILED',
] as const;

export const authEventSchema = z.object({
  eventId: z.string().min(1),
  eventType: z.enum(AUTH_EVENT_TYPES),
  userId: z.string().min(1).nullable().optional(),
  clientId: z.string().nullable().optional(),
  ipAddress: z.string().nullable().optional(),
  userAgent: z.string().nullable().optional(),
  occurredAt: z.string().min(1),
  metadata: z.record(z.string(), z.unknown()).default({}),
});

export const transferEventSchema = z.object({
  eventId: z.string().min(1),
  eventType: z.enum(TRANSFER_EVENT_TYPES),
  transferId: z.string().min(1),
  fromUserId: z.string().min(1),
  toUserId: z.string().min(1),
  amount: z.number(),
  currency: z.string().length(3),
  failureReason: z.string().nullable().optional(),
  occurredAt: z.string().min(1),
});

export type AuthEvent = z.infer<typeof authEventSchema>;
export type TransferEvent = z.infer<typeof transferEventSchema>;
export type AuthEventType = AuthEvent['eventType'];
export type TransferEventType = TransferEvent['eventType'];
