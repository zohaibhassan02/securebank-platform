package com.securebank.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /**
     * A single injectable clock so time-dependent logic (token TTLs, rotation, lockout) is testable.
     */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
