package com.securebank.transaction.domain;

/**
 * Lifecycle of a transfer. {@code REVERSED} is part of the domain model but reached only by an
 * explicit reversal flow, which is out of scope for this phase.
 */
public enum TransferStatus {
    PENDING,
    COMPLETED,
    FAILED,
    REVERSED
}
