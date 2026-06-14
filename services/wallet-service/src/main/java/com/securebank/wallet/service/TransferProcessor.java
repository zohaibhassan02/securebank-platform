package com.securebank.wallet.service;

import com.securebank.wallet.events.TransferEventMessage;
import com.securebank.wallet.events.TransferResultPublisher;
import com.securebank.wallet.persistence.ProcessedTransferDocument;
import com.securebank.wallet.repository.ProcessedTransferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * Wallet-side handler for a {@code TRANSFER_REQUESTED}: debit the sender, credit the recipient, and
 * publish the outcome. If the credit leg fails after the debit succeeded, the debit is compensated
 * (re-credited) so no funds are lost.
 *
 * <p>Idempotency is claim-first: a {@code PROCESSING} marker (unique {@code transferId}) is written
 * before any balance change. Redelivery of a terminal transfer re-publishes its stored outcome;
 * redelivery while still {@code PROCESSING} is skipped, which favors never double-spending. The
 * residual risk is a crash between a persisted debit and the terminal update, which can leave a
 * transfer stuck — a production system would add a reconciliation sweep.
 */
@Service
public class TransferProcessor {

    private static final Logger log = LoggerFactory.getLogger(TransferProcessor.class);
    private static final String TRANSFER_COMPLETED = "TRANSFER_COMPLETED";
    private static final String TRANSFER_FAILED = "TRANSFER_FAILED";

    private final WalletService walletService;
    private final ProcessedTransferRepository processedTransfers;
    private final TransferResultPublisher resultPublisher;
    private final Clock clock;

    public TransferProcessor(WalletService walletService,
                             ProcessedTransferRepository processedTransfers,
                             TransferResultPublisher resultPublisher,
                             Clock clock) {
        this.walletService = walletService;
        this.processedTransfers = processedTransfers;
        this.resultPublisher = resultPublisher;
        this.clock = clock;
    }

    public void process(TransferEventMessage request) {
        ProcessedTransferDocument claim = new ProcessedTransferDocument(
                request.transferId(), ProcessedTransferDocument.PROCESSING, null, Instant.now(clock));
        try {
            processedTransfers.save(claim);
        } catch (DuplicateKeyException duplicate) {
            handleDuplicate(request);
            return;
        }

        boolean completed;
        String failureReason = null;
        try {
            walletService.transferDebit(request.fromUserId(), request.amount(), request.currency(),
                    "Transfer to " + request.toUserId());
            try {
                walletService.transferCredit(request.toUserId(), request.amount(), request.currency(),
                        "Transfer from " + request.fromUserId());
                completed = true;
            } catch (RuntimeException creditError) {
                compensate(request);
                completed = false;
                failureReason = "Credit to recipient failed: " + creditError.getMessage();
            }
        } catch (RuntimeException debitError) {
            completed = false;
            failureReason = debitError.getMessage();
        }

        claim.setStatus(completed ? ProcessedTransferDocument.COMPLETED : ProcessedTransferDocument.FAILED);
        claim.setFailureReason(failureReason);
        claim.setUpdatedAt(Instant.now(clock));
        processedTransfers.save(claim);

        resultPublisher.publish(TransferEventMessage.result(
                completed ? TRANSFER_COMPLETED : TRANSFER_FAILED, request, failureReason, Instant.now(clock)));
    }

    private void compensate(TransferEventMessage request) {
        try {
            walletService.transferCredit(request.fromUserId(), request.amount(), request.currency(),
                    "Transfer rollback (failed transfer " + request.transferId() + ")");
        } catch (RuntimeException compensationError) {
            // Sender was debited but the refund failed — needs operator/reconciliation attention.
            log.error("Compensation failed for transfer {}: sender {} debited without refund",
                    request.transferId(), request.fromUserId(), compensationError);
        }
    }

    private void handleDuplicate(TransferEventMessage request) {
        ProcessedTransferDocument existing = processedTransfers.findByTransferId(request.transferId()).orElse(null);
        if (existing != null && existing.isTerminal()) {
            boolean wasCompleted = ProcessedTransferDocument.COMPLETED.equals(existing.getStatus());
            resultPublisher.publish(TransferEventMessage.result(
                    wasCompleted ? TRANSFER_COMPLETED : TRANSFER_FAILED,
                    request, existing.getFailureReason(), Instant.now(clock)));
        } else {
            log.warn("Transfer {} is already being processed; skipping duplicate delivery", request.transferId());
        }
    }
}
