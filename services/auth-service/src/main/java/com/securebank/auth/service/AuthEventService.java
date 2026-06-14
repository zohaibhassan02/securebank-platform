package com.securebank.auth.service;

import com.securebank.auth.domain.AuthEvent;
import com.securebank.auth.domain.AuthEventType;
import com.securebank.auth.events.AuthEventPublisher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * Builds {@link AuthEvent}s, enriching them with the caller's IP address and User-Agent when a
 * servlet request is in scope, and hands them to the Kafka publisher.
 */
@Service
public class AuthEventService {

    private final AuthEventPublisher publisher;
    private final Clock clock;

    public AuthEventService(AuthEventPublisher publisher, Clock clock) {
        this.publisher = publisher;
        this.clock = clock;
    }

    public void record(AuthEventType type, String userId, String clientId, Map<String, Object> metadata) {
        HttpServletRequest request = currentRequest();
        String ip = request != null ? clientIp(request) : null;
        String userAgent = request != null ? request.getHeader("User-Agent") : null;
        publisher.publish(AuthEvent.of(type, userId, clientId, ip, userAgent, Instant.now(clock), metadata));
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
