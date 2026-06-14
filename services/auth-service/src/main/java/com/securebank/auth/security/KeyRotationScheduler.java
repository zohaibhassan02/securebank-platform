package com.securebank.auth.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically rotates the active signing key. The cadence is driven by
 * {@code securebank.auth.key-rotation.interval} (expressed in milliseconds to the scheduler).
 */
@Component
public class KeyRotationScheduler {

    private static final Logger log = LoggerFactory.getLogger(KeyRotationScheduler.class);

    private final JwkKeyService jwkKeyService;

    public KeyRotationScheduler(JwkKeyService jwkKeyService) {
        this.jwkKeyService = jwkKeyService;
    }

    @Scheduled(fixedRateString = "${securebank.auth.key-rotation.interval}",
            initialDelayString = "${securebank.auth.key-rotation.interval}")
    public void rotateSigningKey() {
        try {
            jwkKeyService.rotate();
        } catch (RuntimeException e) {
            log.error("Scheduled signing-key rotation failed", e);
        }
    }
}
