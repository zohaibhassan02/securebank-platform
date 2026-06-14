package com.securebank.auth.service;

import com.securebank.auth.security.PasswordEncoderConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordEncoderTest {

    private final PasswordEncoder encoder = new PasswordEncoderConfig().passwordEncoder();

    @Test
    void encodesToArgon2idHashThatIsNotThePlaintext() {
        String encoded = encoder.encode("correct horse battery staple");

        assertThat(encoded).startsWith("$argon2id$");
        assertThat(encoded).doesNotContain("correct horse battery staple");
    }

    @Test
    void matchesTheOriginalPasswordAndRejectsOthers() {
        String encoded = encoder.encode("correct horse battery staple");

        assertThat(encoder.matches("correct horse battery staple", encoded)).isTrue();
        assertThat(encoder.matches("wrong password", encoded)).isFalse();
    }

    @Test
    void producesDistinctHashesForTheSamePasswordDueToSalting() {
        String first = encoder.encode("correct horse battery staple");
        String second = encoder.encode("correct horse battery staple");

        assertThat(first).isNotEqualTo(second);
        assertThat(encoder.matches("correct horse battery staple", first)).isTrue();
        assertThat(encoder.matches("correct horse battery staple", second)).isTrue();
    }
}
