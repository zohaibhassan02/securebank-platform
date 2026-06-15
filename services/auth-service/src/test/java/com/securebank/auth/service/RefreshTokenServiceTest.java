package com.securebank.auth.service;

import com.securebank.auth.domain.AuthEventType;
import com.securebank.auth.domain.OAuth2Client;
import com.securebank.auth.domain.RefreshToken;
import com.securebank.auth.domain.User;
import com.securebank.auth.repository.OAuth2ClientRepository;
import com.securebank.auth.repository.RefreshTokenRepository;
import com.securebank.auth.repository.UserRepository;
import com.securebank.auth.security.OAuth2AuthorizationDocumentRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final String FAMILY_ID = "auth-123";
    private static final String PRINCIPAL = "user@example.com";

    @Mock
    private RefreshTokenRepository refreshTokens;
    @Mock
    private OAuth2AuthorizationDocumentRepository authorizations;
    @Mock
    private UserRepository users;
    @Mock
    private OAuth2ClientRepository clients;
    @Mock
    private AuthEventService authEvents;

    @InjectMocks
    private RefreshTokenService service;

    @Captor
    private ArgumentCaptor<RefreshToken> tokenCaptor;

    private final Instant now = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach
    void resolveUserAndClient() {
        lenientUser();
    }

    private void lenientUser() {
        org.mockito.Mockito.lenient().when(users.findByEmail(PRINCIPAL))
                .thenReturn(Optional.of(new User(new ObjectId(), PRINCIPAL, "hash", java.util.Set.of("USER"),
                        com.securebank.auth.domain.UserStatus.ACTIVE, now, null, 0)));
        org.mockito.Mockito.lenient().when(clients.findById(anyString()))
                .thenReturn(Optional.of(new OAuth2Client("cid", "spa-client", null, java.util.Set.of(),
                        java.util.Set.of(), java.util.Set.of(), java.util.Set.of(), Duration.ofMinutes(15), Duration.ofDays(7), now)));
    }

    @Test
    void recordIssuance_marksActivePredecessorUsedAndInsertsNewToken() {
        RefreshToken predecessor = new RefreshToken("old-id", "uid", "spa-client", "old-hash", FAMILY_ID,
                now, now.plus(Duration.ofDays(7)), false, false);
        when(refreshTokens.findByTokenHash(anyString())).thenReturn(Optional.empty());
        when(refreshTokens.findByFamilyId(FAMILY_ID)).thenReturn(List.of(predecessor));

        service.recordIssuance(authorizationWithRefreshToken("NEW-RAW-TOKEN"));

        verify(refreshTokens, times(2)).save(tokenCaptor.capture());
        List<RefreshToken> saved = tokenCaptor.getAllValues();
        assertThat(saved.get(0).used()).isTrue();              // predecessor invalidated
        assertThat(saved.get(0).id()).isEqualTo("old-id");
        assertThat(saved.get(1).used()).isFalse();             // new token active
        assertThat(saved.get(1).familyId()).isEqualTo(FAMILY_ID);
        assertThat(saved.get(1).tokenHash()).isNotEqualTo("old-hash");
    }

    @Test
    void recordIssuance_isIdempotentWhenTokenAlreadyLedgered() {
        when(refreshTokens.findByTokenHash(anyString()))
                .thenReturn(Optional.of(new RefreshToken("x", "uid", "spa-client", "h", FAMILY_ID,
                        now, now.plus(Duration.ofDays(7)), false, false)));

        service.recordIssuance(authorizationWithRefreshToken("NEW-RAW-TOKEN"));

        verify(refreshTokens, never()).save(any());
    }

    @Test
    void verifyNotReplayed_passesForAnActiveToken() {
        when(refreshTokens.findByTokenHash(anyString()))
                .thenReturn(Optional.of(new RefreshToken("id", "uid", "spa-client", "h", FAMILY_ID,
                        now, now.plus(Duration.ofDays(7)), false, false)));

        service.verifyNotReplayed("ACTIVE-TOKEN");

        verify(authEvents, never()).record(any(), anyString(), anyString(), any());
        verify(authorizations, never()).deleteById(anyString());
    }

    @Test
    void verifyNotReplayed_detectsReuseRevokesFamilyAndRaisesSuspiciousActivity() {
        RefreshToken used = new RefreshToken("id", "uid", "spa-client", "h", FAMILY_ID,
                now, now.plus(Duration.ofDays(7)), true, false);
        when(refreshTokens.findByTokenHash(anyString())).thenReturn(Optional.of(used));
        when(refreshTokens.findByFamilyId(FAMILY_ID)).thenReturn(List.of(used));

        assertThatThrownBy(() -> service.verifyNotReplayed("STOLEN-TOKEN"))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .hasMessageContaining("already been used");

        verify(refreshTokens).save(tokenCaptor.capture());
        assertThat(tokenCaptor.getValue().revoked()).isTrue();
        verify(authorizations).deleteById(FAMILY_ID);
        verify(authEvents).record(eq(AuthEventType.SUSPICIOUS_ACTIVITY), eq("uid"), eq("spa-client"), any());
    }

    private OAuth2Authorization authorizationWithRefreshToken(String rawToken) {
        RegisteredClient registeredClient = RegisteredClient.withId("cid")
                .clientId("spa-client")
                .clientAuthenticationMethod(org.springframework.security.oauth2.core.ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri("https://app.example.com/callback")
                .scope("openid")
                .build();

        return OAuth2Authorization.withRegisteredClient(registeredClient)
                .id(FAMILY_ID)
                .principalName(PRINCIPAL)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .token(new OAuth2RefreshToken(rawToken, now, now.plus(Duration.ofDays(7))))
                .build();
    }
}
