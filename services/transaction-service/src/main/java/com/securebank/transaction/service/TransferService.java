package com.securebank.transaction.service;

import com.securebank.transaction.client.UserLookupClient;
import com.securebank.transaction.domain.IdempotencyRecord;
import com.securebank.transaction.domain.Transfer;
import com.securebank.transaction.domain.TransferEvent;
import com.securebank.transaction.events.TransactionEventPublisher;
import com.securebank.transaction.repository.IdempotencyRepository;
import com.securebank.transaction.repository.TransferRepository;
import com.securebank.transaction.service.TransferExceptions.RecipientNotFoundException;
import com.securebank.transaction.service.TransferExceptions.SelfTransferException;
import com.securebank.transaction.service.TransferExceptions.TransferNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * Orchestrates the transfer saga from the initiator's side: validate the recipient, persist a PENDING
 * transfer, publish {@code TRANSFER_REQUESTED}, and later apply the result event from wallet-service.
 */
@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);

    private final TransferRepository transfers;
    private final IdempotencyRepository idempotencyRecords;
    private final UserLookupClient userLookupClient;
    private final TransactionEventPublisher eventPublisher;
    private final Clock clock;

    public TransferService(TransferRepository transfers,
                           IdempotencyRepository idempotencyRecords,
                           UserLookupClient userLookupClient,
                           TransactionEventPublisher eventPublisher,
                           Clock clock) {
        this.transfers = transfers;
        this.idempotencyRecords = idempotencyRecords;
        this.userLookupClient = userLookupClient;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public Transfer initiateTransfer(String senderEmail, String bearerToken, String toUserEmail,
                                     BigDecimal amount, String currency, String idempotencyKey) {
        String fromUserId = senderEmail.trim().toLowerCase();
        String toUserId = toUserEmail.trim().toLowerCase();

        // Idempotency: a previously-seen key returns its original transfer without re-running the saga.
        if (StringUtils.hasText(idempotencyKey)) {
            Optional<Transfer> existing = idempotencyRecords
                    .findByUserIdAndIdempotencyKey(fromUserId, idempotencyKey)
                    .flatMap(record -> transfers.findById(record.transferId()));
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        if (fromUserId.equals(toUserId)) {
            throw new SelfTransferException();
        }

        UserLookupClient.RecipientUser recipient = userLookupClient.lookupByEmail(toUserId, bearerToken)
                .orElseThrow(() -> new RecipientNotFoundException(toUserId));

        Instant now = Instant.now(clock);
        Transfer saved = transfers.save(Transfer.pending(
                fromUserId, recipient.email(), amount, currency.trim().toUpperCase(), now));

        if (StringUtils.hasText(idempotencyKey)) {
            try {
                idempotencyRecords.save(IdempotencyRecord.of(idempotencyKey, fromUserId, saved.id(), now));
            } catch (DuplicateKeyException raced) {
                // A concurrent request with the same key won; discard our transfer and return theirs.
                transfers.deleteById(saved.id());
                return idempotencyRecords.findByUserIdAndIdempotencyKey(fromUserId, idempotencyKey)
                        .flatMap(record -> transfers.findById(record.transferId()))
                        .orElseThrow(() -> new TransferNotFoundException("idempotent transfer"));
            }
        }

        eventPublisher.publish(TransferEvent.requested(saved, now));
        log.info("Initiated transfer {} {} {} -> {}", saved.id(), saved.amount(), fromUserId, recipient.email());
        return saved;
    }

    /**
     * Apply a result event from wallet-service. Idempotent: results for an already-terminal transfer
     * are ignored.
     */
    public void applyResult(String transferId, String eventType, String failureReason) {
        Transfer transfer = transfers.findById(transferId).orElse(null);
        if (transfer == null) {
            log.warn("Received {} for unknown transfer {}", eventType, transferId);
            return;
        }
        if (transfer.status() != com.securebank.transaction.domain.TransferStatus.PENDING) {
            return;
        }
        Instant now = Instant.now(clock);
        Transfer updated = TransferEvent.TRANSFER_COMPLETED.equals(eventType)
                ? transfer.completed(now)
                : transfer.failed(failureReason, now);
        transfers.save(updated);
        log.info("Transfer {} -> {}", transferId, updated.status());
    }

    public Transfer getById(String transferId) {
        return transfers.findById(transferId).orElseThrow(() -> new TransferNotFoundException(transferId));
    }
}
