package com.securebank.wallet.service;

import com.securebank.wallet.config.WalletProperties;
import com.securebank.wallet.domain.TransactionType;
import com.securebank.wallet.domain.Wallet;
import com.securebank.wallet.domain.WalletStatus;
import com.securebank.wallet.events.WalletEventPublisher;
import com.securebank.wallet.persistence.WalletDocument;
import com.securebank.wallet.persistence.WalletTransactionDocument;
import com.securebank.wallet.repository.WalletRepository;
import com.securebank.wallet.repository.WalletTransactionRepository;
import com.securebank.wallet.service.WalletExceptions.ConcurrentUpdateException;
import com.securebank.wallet.service.WalletExceptions.CurrencyMismatchException;
import com.securebank.wallet.service.WalletExceptions.InsufficientFundsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WalletServiceTest {

    private static final String USER = "alice@example.com";
    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @Mock
    private WalletRepository wallets;
    @Mock
    private WalletTransactionRepository transactions;
    @Mock
    private WalletEventPublisher eventPublisher;

    private WalletService service;

    @BeforeEach
    void setUp() {
        service = new WalletService(wallets, transactions, eventPublisher,
                new WalletProperties("USD", 3), Clock.fixed(now, ZoneOffset.UTC));
    }

    private WalletDocument wallet(BigDecimal balance) {
        WalletDocument doc = new WalletDocument();
        doc.setId("w1");
        doc.setUserId(USER);
        doc.setBalance(balance);
        doc.setCurrency("USD");
        doc.setStatus(WalletStatus.ACTIVE);
        doc.setVersion(0L);
        doc.setCreatedAt(now);
        doc.setUpdatedAt(now);
        return doc;
    }

    @Test
    void deposit_increasesBalanceRecordsCreditAndPublishes() {
        when(wallets.findByUserId(USER)).thenReturn(Optional.of(wallet(new BigDecimal("100.00"))));
        when(wallets.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Wallet result = service.deposit(USER, new BigDecimal("50.00"), "USD");

        assertThat(result.balance()).isEqualByComparingTo("150.00");
        ArgumentCaptor<WalletTransactionDocument> txn = ArgumentCaptor.forClass(WalletTransactionDocument.class);
        verify(transactions).save(txn.capture());
        assertThat(txn.getValue().getType()).isEqualTo(TransactionType.CREDIT);
        assertThat(txn.getValue().getAmount()).isEqualByComparingTo("50.00");
        verify(eventPublisher).publish(any());
    }

    @Test
    void withdraw_decreasesBalanceRecordsDebit() {
        when(wallets.findByUserId(USER)).thenReturn(Optional.of(wallet(new BigDecimal("100.00"))));
        when(wallets.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Wallet result = service.withdraw(USER, new BigDecimal("30.00"), "USD");

        assertThat(result.balance()).isEqualByComparingTo("70.00");
        ArgumentCaptor<WalletTransactionDocument> txn = ArgumentCaptor.forClass(WalletTransactionDocument.class);
        verify(transactions).save(txn.capture());
        assertThat(txn.getValue().getType()).isEqualTo(TransactionType.DEBIT);
    }

    @Test
    void withdraw_insufficientFunds_throwsAndDoesNotPersist() {
        when(wallets.findByUserId(USER)).thenReturn(Optional.of(wallet(new BigDecimal("20.00"))));

        assertThatThrownBy(() -> service.withdraw(USER, new BigDecimal("50.00"), "USD"))
                .isInstanceOf(InsufficientFundsException.class);

        verify(wallets, never()).save(any());
        verify(transactions, never()).save(any());
        verify(eventPublisher, never()).publish(any());
    }

    @Test
    void deposit_currencyMismatch_throws() {
        when(wallets.findByUserId(USER)).thenReturn(Optional.of(wallet(new BigDecimal("100.00"))));

        assertThatThrownBy(() -> service.deposit(USER, new BigDecimal("10.00"), "EUR"))
                .isInstanceOf(CurrencyMismatchException.class);
        verify(wallets, never()).save(any());
    }

    @Test
    void deposit_retriesOnOptimisticLockClashThenSucceeds() {
        // Fresh document each fetch so a retry re-reads the latest balance rather than re-mutating.
        when(wallets.findByUserId(USER)).thenAnswer(inv -> Optional.of(wallet(new BigDecimal("100.00"))));
        when(wallets.save(any()))
                .thenThrow(new OptimisticLockingFailureException("conflict"))
                .thenAnswer(inv -> inv.getArgument(0));

        Wallet result = service.deposit(USER, new BigDecimal("25.00"), "USD");

        assertThat(result.balance()).isEqualByComparingTo("125.00");
        verify(wallets, times(2)).save(any());
        verify(transactions, times(1)).save(any());
        verify(eventPublisher, times(1)).publish(any());
    }

    @Test
    void deposit_exhaustsRetries_throwsConcurrentUpdate() {
        when(wallets.findByUserId(USER)).thenAnswer(inv -> Optional.of(wallet(new BigDecimal("100.00"))));
        when(wallets.save(any())).thenThrow(new OptimisticLockingFailureException("conflict"));

        assertThatThrownBy(() -> service.deposit(USER, new BigDecimal("25.00"), "USD"))
                .isInstanceOf(ConcurrentUpdateException.class);

        verify(wallets, times(3)).save(any()); // optimisticRetryAttempts = 3
        verify(transactions, never()).save(any());
    }
}
