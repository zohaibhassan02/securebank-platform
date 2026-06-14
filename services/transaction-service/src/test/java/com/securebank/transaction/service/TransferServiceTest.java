package com.securebank.transaction.service;

import com.securebank.transaction.client.UserLookupClient;
import com.securebank.transaction.client.UserLookupClient.RecipientUser;
import com.securebank.transaction.domain.IdempotencyRecord;
import com.securebank.transaction.domain.Transfer;
import com.securebank.transaction.domain.TransferEvent;
import com.securebank.transaction.domain.TransferStatus;
import com.securebank.transaction.events.TransactionEventPublisher;
import com.securebank.transaction.repository.IdempotencyRepository;
import com.securebank.transaction.repository.TransferRepository;
import com.securebank.transaction.service.TransferExceptions.RecipientNotFoundException;
import com.securebank.transaction.service.TransferExceptions.SelfTransferException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final String SENDER = "alice@example.com";
    private static final String TOKEN = "jwt-token";
    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @Mock
    private TransferRepository transfers;
    @Mock
    private IdempotencyRepository idempotencyRecords;
    @Mock
    private UserLookupClient userLookupClient;
    @Mock
    private TransactionEventPublisher eventPublisher;

    private TransferService service;

    @BeforeEach
    void setUp() {
        service = new TransferService(transfers, idempotencyRecords, userLookupClient, eventPublisher,
                Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    void initiateTransfer_validatesRecipientPersistsPendingAndPublishesRequested() {
        when(userLookupClient.lookupByEmail(eq("bob@example.com"), eq(TOKEN)))
                .thenReturn(Optional.of(new RecipientUser("id-bob", "bob@example.com")));
        when(transfers.save(any())).thenAnswer(inv -> withId((Transfer) inv.getArgument(0), "t1"));

        Transfer result = service.initiateTransfer(SENDER, TOKEN, "bob@example.com",
                new BigDecimal("30.00"), "usd", null);

        assertThat(result.status()).isEqualTo(TransferStatus.PENDING);
        assertThat(result.fromUserId()).isEqualTo(SENDER);
        assertThat(result.toUserId()).isEqualTo("bob@example.com");
        assertThat(result.currency()).isEqualTo("USD");

        ArgumentCaptor<TransferEvent> event = ArgumentCaptor.forClass(TransferEvent.class);
        verify(eventPublisher).publish(event.capture());
        assertThat(event.getValue().eventType()).isEqualTo(TransferEvent.TRANSFER_REQUESTED);
        assertThat(event.getValue().transferId()).isEqualTo("t1");
    }

    @Test
    void initiateTransfer_toSelf_isRejected() {
        assertThatThrownBy(() -> service.initiateTransfer(SENDER, TOKEN, SENDER,
                new BigDecimal("10.00"), "USD", null))
                .isInstanceOf(SelfTransferException.class);
        verify(transfers, never()).save(any());
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void initiateTransfer_unknownRecipient_isRejected() {
        when(userLookupClient.lookupByEmail(eq("ghost@example.com"), anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initiateTransfer(SENDER, TOKEN, "ghost@example.com",
                new BigDecimal("10.00"), "USD", null))
                .isInstanceOf(RecipientNotFoundException.class);
        verify(transfers, never()).save(any());
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void initiateTransfer_withSeenIdempotencyKey_returnsOriginalWithoutReprocessing() {
        Transfer original = withId(Transfer.pending(SENDER, "bob@example.com",
                new BigDecimal("30.00"), "USD", now), "t1");
        when(idempotencyRecords.findByUserIdAndIdempotencyKey(SENDER, "key-1"))
                .thenReturn(Optional.of(IdempotencyRecord.of("key-1", SENDER, "t1", now)));
        when(transfers.findById("t1")).thenReturn(Optional.of(original));

        Transfer result = service.initiateTransfer(SENDER, TOKEN, "bob@example.com",
                new BigDecimal("30.00"), "USD", "key-1");

        assertThat(result).isEqualTo(original);
        verify(userLookupClient, never()).lookupByEmail(anyString(), anyString());
        verify(transfers, never()).save(any());
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void applyResult_completed_marksTransferCompleted() {
        Transfer pending = withId(Transfer.pending(SENDER, "bob@example.com",
                new BigDecimal("30.00"), "USD", now), "t1");
        when(transfers.findById("t1")).thenReturn(Optional.of(pending));

        service.applyResult("t1", TransferEvent.TRANSFER_COMPLETED, null);

        ArgumentCaptor<Transfer> saved = ArgumentCaptor.forClass(Transfer.class);
        verify(transfers).save(saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(TransferStatus.COMPLETED);
    }

    @Test
    void applyResult_failed_marksTransferFailedWithReason() {
        Transfer pending = withId(Transfer.pending(SENDER, "bob@example.com",
                new BigDecimal("30.00"), "USD", now), "t1");
        when(transfers.findById("t1")).thenReturn(Optional.of(pending));

        service.applyResult("t1", TransferEvent.TRANSFER_FAILED, "Insufficient funds for this withdrawal");

        ArgumentCaptor<Transfer> saved = ArgumentCaptor.forClass(Transfer.class);
        verify(transfers).save(saved.capture());
        assertThat(saved.getValue().status()).isEqualTo(TransferStatus.FAILED);
        assertThat(saved.getValue().failureReason()).contains("Insufficient funds");
    }

    @Test
    void applyResult_forAlreadyTerminalTransfer_isIgnored() {
        Transfer completed = withId(Transfer.pending(SENDER, "bob@example.com",
                new BigDecimal("30.00"), "USD", now), "t1").completed(now);
        when(transfers.findById("t1")).thenReturn(Optional.of(completed));

        service.applyResult("t1", TransferEvent.TRANSFER_FAILED, "late failure");

        verify(transfers, never()).save(any());
    }

    private static Transfer withId(Transfer t, String id) {
        return new Transfer(id, t.fromUserId(), t.toUserId(), t.amount(), t.currency(),
                t.status(), t.failureReason(), t.initiatedAt(), t.completedAt());
    }
}
