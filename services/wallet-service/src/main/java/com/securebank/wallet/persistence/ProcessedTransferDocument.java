package com.securebank.wallet.persistence;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Tracks the wallet-side processing of a transfer, keyed uniquely by {@code transferId}. The record
 * is claimed ({@code PROCESSING}) before the balance legs run, then updated to a terminal outcome.
 * This makes redelivery safe: a terminal record is re-published, a {@code PROCESSING} one is skipped.
 */
@Document("processed_transfers")
public class ProcessedTransferDocument {

    public static final String PROCESSING = "PROCESSING";
    public static final String COMPLETED = "COMPLETED";
    public static final String FAILED = "FAILED";

    @Id
    private String id;
    @Indexed(unique = true)
    private String transferId;
    private String status;
    private String failureReason;
    private Instant updatedAt;

    public ProcessedTransferDocument() {
    }

    public ProcessedTransferDocument(String transferId, String status, String failureReason, Instant updatedAt) {
        this.transferId = transferId;
        this.status = status;
        this.failureReason = failureReason;
        this.updatedAt = updatedAt;
    }

    public boolean isTerminal() {
        return COMPLETED.equals(status) || FAILED.equals(status);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getTransferId() {
        return transferId;
    }

    public void setTransferId(String transferId) {
        this.transferId = transferId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
