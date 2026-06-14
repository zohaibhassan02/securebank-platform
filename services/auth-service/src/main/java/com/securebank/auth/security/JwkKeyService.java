package com.securebank.auth.security;

import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSelector;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.securebank.auth.config.AuthProperties;
import com.securebank.auth.domain.SigningKey;
import com.securebank.auth.repository.SigningKeyRepository;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Source of truth for RS256 signing keys, persisted in MongoDB (never on disk / JKS).
 *
 * <p>On startup an active key is generated if none exists. Keys are rotated by {@code rotate()}:
 * a fresh key becomes active, the previous one is retained (for verification of tokens it already
 * signed) until it falls outside the retention window, after which it is pruned. Private key PEMs
 * are encrypted at rest via {@link KeyEncryptionService}.
 *
 * <p>Implements {@link JWKSource} so Spring Authorization Server uses it for both signing and the
 * published JWK set. Token signing selects a unique key by {@code kid} (set on the JWS header by the
 * token customizer), while the published set exposes every retained public key.
 */
@Service
public class JwkKeyService implements JWKSource<SecurityContext> {

    private static final Logger log = LoggerFactory.getLogger(JwkKeyService.class);
    private static final String ALGORITHM = "RS256";
    private static final int RSA_KEY_SIZE = 2048;

    private final SigningKeyRepository repository;
    private final KeyEncryptionService keyEncryption;
    private final AuthProperties properties;
    private final Clock clock;

    /** Cached JWK set (active key first), rebuilt on init and rotation. */
    private final AtomicReference<JWKSet> cachedJwks = new AtomicReference<>(new JWKSet(List.of()));
    private volatile String activeKid;

    public JwkKeyService(SigningKeyRepository repository,
                         KeyEncryptionService keyEncryption,
                         AuthProperties properties,
                         Clock clock) {
        this.repository = repository;
        this.keyEncryption = keyEncryption;
        this.properties = properties;
        this.clock = clock;
    }

    @PostConstruct
    public synchronized void init() {
        if (repository.findByActiveTrue().isEmpty()) {
            generateAndActivate();
            log.info("No active signing key found — generated initial key");
        }
        refreshCache();
    }

    /** The key id of the currently active signing key. */
    public String activeKid() {
        return activeKid;
    }

    /**
     * Rotate the signing key: mint a new active key, demote the previous active key, and prune any
     * retained keys older than the configured retention window.
     */
    public synchronized void rotate() {
        repository.findByActiveTrue().ifPresent(current -> repository.save(current.withActive(false)));
        generateAndActivate();
        pruneExpired();
        refreshCache();
        log.info("Rotated signing key; active kid is now {}", activeKid);
    }

    private void generateAndActivate() {
        KeyPair keyPair = generateRsaKeyPair();
        String kid = UUID.randomUUID().toString();
        String publicPem = toPem("PUBLIC KEY", keyPair.getPublic().getEncoded());
        String privatePem = toPem("PRIVATE KEY", keyPair.getPrivate().getEncoded());

        SigningKey key = new SigningKey(
                null,
                kid,
                ALGORITHM,
                publicPem,
                keyEncryption.encrypt(privatePem),
                Instant.now(clock),
                true);
        repository.save(key);
    }

    private void pruneExpired() {
        Instant cutoff = Instant.now(clock).minus(properties.keyRotation().retention());
        for (SigningKey key : repository.findAllByOrderByCreatedAtDesc()) {
            if (!key.active() && key.createdAt().isBefore(cutoff)) {
                repository.deleteById(key.id());
                log.info("Pruned expired signing key kid={}", key.kid());
            }
        }
    }

    private void refreshCache() {
        List<JWK> jwks = new ArrayList<>();
        SigningKey active = repository.findByActiveTrue().orElseThrow(
                () -> new IllegalStateException("No active signing key available"));
        this.activeKid = active.kid();

        // Active key first so it is the default selection; retained keys follow for verification.
        jwks.add(toRsaKey(active));
        repository.findAllByOrderByCreatedAtDesc().stream()
                .filter(k -> !k.active())
                .map(this::toRsaKey)
                .forEach(jwks::add);

        cachedJwks.set(new JWKSet(jwks));
    }

    private RSAKey toRsaKey(SigningKey key) {
        try {
            RSAPublicKey publicKey = parsePublicKey(key.publicKeyPem());
            RSAPrivateKey privateKey = parsePrivateKey(keyEncryption.decrypt(key.privateKeyPem()));
            return new RSAKey.Builder(publicKey)
                    .privateKey(privateKey)
                    .keyID(key.kid())
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(com.nimbusds.jose.JWSAlgorithm.RS256)
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to materialize signing key kid=" + key.kid(), e);
        }
    }

    @Override
    public List<JWK> get(JWKSelector jwkSelector, SecurityContext context) {
        return jwkSelector.select(cachedJwks.get());
    }

    private static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(RSA_KEY_SIZE);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate RSA key pair", e);
        }
    }

    private static String toPem(String type, byte[] der) {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }

    private static RSAPublicKey parsePublicKey(String pem) throws Exception {
        byte[] der = pemBody(pem);
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private static RSAPrivateKey parsePrivateKey(String pem) throws Exception {
        byte[] der = pemBody(pem);
        return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static byte[] pemBody(String pem) {
        String body = pem.replaceAll("-----BEGIN [A-Z ]+-----", "")
                .replaceAll("-----END [A-Z ]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
