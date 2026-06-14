package com.securebank.wallet.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.securebank.wallet.config.KafkaTopicsConfig;
import com.securebank.wallet.persistence.ProcessedEventDocument;
import com.securebank.wallet.repository.ProcessedEventRepository;
import com.securebank.wallet.service.WalletService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;

/**
 * Consumes {@code auth.events}. On {@code USER_REGISTERED} it provisions a wallet for the new user.
 *
 * <p>Idempotency is enforced two ways so redelivery never creates a duplicate wallet: the event id is
 * recorded in {@code processed_events} (unique index), and wallet creation itself is keyed by a unique
 * {@code userId}. The handler exits cleanly (commits the offset) on already-seen events and on
 * malformed payloads, which would otherwise poison the partition.
 */
@Component
public class AuthEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(AuthEventConsumer.class);
    private static final String USER_REGISTERED = "USER_REGISTERED";

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEvents;
    private final WalletService walletService;
    private final Clock clock;

    public AuthEventConsumer(ObjectMapper objectMapper,
                             ProcessedEventRepository processedEvents,
                             WalletService walletService,
                             Clock clock) {
        this.objectMapper = objectMapper;
        this.processedEvents = processedEvents;
        this.walletService = walletService;
        this.clock = clock;
    }

    @KafkaListener(topics = KafkaTopicsConfig.AUTH_EVENTS_TOPIC, groupId = "wallet-service")
    public void onAuthEvent(String payload) {
        AuthEventMessage event;
        try {
            event = objectMapper.readValue(payload, AuthEventMessage.class);
        } catch (Exception e) {
            log.error("Discarding unparseable auth event payload: {}", payload, e);
            return;
        }

        if (!USER_REGISTERED.equals(event.eventType())) {
            return;
        }
        if (event.eventId() != null && processedEvents.existsByEventId(event.eventId())) {
            log.debug("Skipping already-processed event {}", event.eventId());
            return;
        }

        String email = event.email();
        if (!StringUtils.hasText(email)) {
            log.warn("USER_REGISTERED event {} has no email metadata; cannot create wallet", event.eventId());
            return;
        }

        walletService.createWalletForUser(email);
        recordProcessed(event);
    }

    private void recordProcessed(AuthEventMessage event) {
        if (event.eventId() == null) {
            return;
        }
        try {
            processedEvents.save(new ProcessedEventDocument(event.eventId(), event.eventType(), Instant.now(clock)));
        } catch (DuplicateKeyException ignored) {
            // Concurrent delivery already recorded it — safe to ignore.
        }
    }
}
