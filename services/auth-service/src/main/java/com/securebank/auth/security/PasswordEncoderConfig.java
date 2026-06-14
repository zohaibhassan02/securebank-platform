package com.securebank.auth.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing uses Argon2id (security non-negotiable). The Spring Security defaults
 * ({@code v5_8}) select the Argon2id variant with sensible memory/iteration/parallelism parameters
 * and depend on Bouncy Castle being on the classpath.
 */
@Configuration
public class PasswordEncoderConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }
}
