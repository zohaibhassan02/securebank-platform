package com.securebank.wallet.service;

import com.securebank.wallet.config.WalletProperties;
import com.securebank.wallet.domain.TransactionType;
import com.securebank.wallet.domain.Wallet;
import com.securebank.wallet.domain.WalletEvent;
import com.securebank.wallet.domain.WalletEventType;
import com.securebank.wallet.domain.WalletStatus;
import com.securebank.wallet.domain.WalletTransaction;
import com.securebank.wallet.events.WalletEventPublisher;
import com.securebank.wallet.persistence.WalletDocument;
import com.securebank.wallet.persistence.WalletMapper;
import com.securebank.wallet.persistence.WalletTransactionDocument;
import com.securebank.wallet.repository.WalletRepository;
import com.securebank.wallet.repository.WalletTransactionRepository;
import com.securebank.wallet.service.WalletExceptions.ConcurrentUpdateException;
import com.securebank.wallet.service.WalletExceptions.CurrencyMismatchException;
import com.securebank.wallet.service.WalletExceptions.InsufficientFundsException;
import com.securebank.wallet.service.WalletExceptions.WalletNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;

/**
 * Wallet business logic. Balance mutations are protected by Mongo optimistic locking and retried a
 * bounded number of times on contention so concurrent deposits/withdrawals can't lose updates.
 */
@Service
public class WalletService {

    private static final Logger log = LoggerFactory.getLogger(WalletService.class);

    private final WalletRepository wallets;
    private final WalletTransactionRepository transactions;
    private final WalletEventPublisher eventPublisher;
    private final WalletProperties properties;
    private final Clock clock;

    public WalletService(WalletRepository wallets,
                         WalletTransactionRepository transactions,
                         WalletEventPublisher eventPublisher,
                         WalletProperties properties,
                         Clock clock) {
        this.wallets = wallets;
        this.transactions = transactions;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
        this.clock = clock;
    }

    public Wallet getByUserId(String userId) {
        return wallets.findByUserId(userId).map(WalletMapper::toDomain)
                .orElseThrow(() -> new WalletNotFoundException(userId));
    }

    /**
     * Create a wallet for a newly registered user. Idempotent: returns the existing wallet if one is
     * already present (or was created concurrently).
     */
    public Wallet createWalletForUser(String userId) {
        return wallets.findByUserId(userId).map(WalletMapper::toDomain).orElseGet(() -> {
            Instant now = Instant.now(clock);
            WalletDocument doc = new WalletDocument();
            doc.setUserId(userId);
            doc.setBalance(BigDecimal.ZERO);
            doc.setCurrency(properties.baseCurrency());
            doc.setStatus(WalletStatus.ACTIVE);
            doc.setCreatedAt(now);
            doc.setUpdatedAt(now);
            try {
                WalletDocument saved = wallets.save(doc);
                eventPublisher.publish(WalletEvent.of(
                        WalletEventType.WALLET_CREATED, saved.getId(), userId, null, null, now));
                log.info("Created wallet {} for user {}", saved.getId(), userId);
                return WalletMapper.toDomain(saved);
            } catch (DuplicateKeyException e) {
                // Lost a race with another consumer thread/instance — return the wallet they created.
                return wallets.findByUserId(userId).map(WalletMapper::toDomain)
                        .orElseThrow(() -> new WalletNotFoundException(userId));
            }
        });
    }

    public Wallet deposit(String userId, BigDecimal amount, String currency) {
        // Depositing into a not-yet-created wallet creates it first (idempotent). This unblocks users
        // whose wallet hasn't been provisioned by the registration event yet (or at all, e.g. seeded
        // accounts), so "make a deposit to get started" always works.
        createWalletForUser(userId);
        return applyBalanceChange(userId, currency, TransactionType.CREDIT, amount, "Deposit",
                WalletEventType.FUNDS_DEPOSITED);
    }

    public Wallet withdraw(String userId, BigDecimal amount, String currency) {
        return applyBalanceChange(userId, currency, TransactionType.DEBIT, amount, "Withdrawal",
                WalletEventType.FUNDS_WITHDRAWN);
    }

    public Page<WalletTransaction> listTransactions(String userId, Pageable pageable) {
        WalletDocument wallet = wallets.findByUserId(userId)
                .orElseThrow(() -> new WalletNotFoundException(userId));
        return transactions.findByWalletId(wallet.getId(), pageable).map(WalletMapper::toDomain);
    }

    /**
     * Debit a wallet as one leg of a transfer. Records a ledger entry but emits no {@code wallet.events}
     * event — the transfer audit trail lives on {@code transaction.events}. Throws the same domain
     * exceptions as {@link #withdraw} so the saga can decide failure/compensation.
     */
    public Wallet transferDebit(String userId, BigDecimal amount, String currency, String description) {
        return applyBalanceChange(userId, currency, TransactionType.DEBIT, amount, description, null);
    }

    /**
     * Credit a wallet as one leg of a transfer (or its compensation). See {@link #transferDebit}.
     */
    public Wallet transferCredit(String userId, BigDecimal amount, String currency, String description) {
        // The recipient may not have a wallet yet (e.g. they registered but never deposited, or are a
        // seeded account). Create it (idempotent) so receiving a transfer can't fail with 404.
        createWalletForUser(userId);
        return applyBalanceChange(userId, currency, TransactionType.CREDIT, amount, description, null);
    }

    private Wallet applyBalanceChange(String userId, String currency, TransactionType type,
                                      BigDecimal amount, String description, WalletEventType eventType) {
        String normalizedCurrency = currency == null ? null : currency.trim().toUpperCase();
        int maxAttempts = Math.max(1, properties.optimisticRetryAttempts());

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            WalletDocument wallet = wallets.findByUserId(userId)
                    .orElseThrow(() -> new WalletNotFoundException(userId));

            if (normalizedCurrency != null && !wallet.getCurrency().equalsIgnoreCase(normalizedCurrency)) {
                throw new CurrencyMismatchException(normalizedCurrency, wallet.getCurrency());
            }

            BigDecimal newBalance = type == TransactionType.CREDIT
                    ? wallet.getBalance().add(amount)
                    : wallet.getBalance().subtract(amount);
            if (newBalance.signum() < 0) {
                throw new InsufficientFundsException();
            }

            Instant now = Instant.now(clock);
            wallet.setBalance(newBalance);
            wallet.setUpdatedAt(now);
            try {
                WalletDocument saved = wallets.save(wallet);
                transactions.save(WalletMapper.toDocument(
                        WalletTransaction.of(saved.getId(), type, amount, description, now)));
                if (eventType != null) {
                    eventPublisher.publish(WalletEvent.of(
                            eventType, saved.getId(), userId, amount, saved.getCurrency(), now));
                }
                return WalletMapper.toDomain(saved);
            } catch (OptimisticLockingFailureException e) {
                log.debug("Optimistic lock clash on wallet for user {} (attempt {}/{})", userId, attempt, maxAttempts);
            }
        }
        throw new ConcurrentUpdateException();
    }
}
