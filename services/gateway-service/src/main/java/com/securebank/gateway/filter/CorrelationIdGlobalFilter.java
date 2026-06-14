package com.securebank.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Ensures every request carries an {@code X-Correlation-Id}. If the client did not supply one a UUID
 * is generated; the value is propagated downstream and echoed back on the response so a single id can
 * be followed across the gateway and all backing services.
 *
 * <p>Downstream propagation uses a {@link ServerHttpRequestDecorator} with a fresh, writable header
 * map rather than the request builder, because the inbound gateway request exposes read-only headers.
 */
@Component
public class CorrelationIdGlobalFilter implements GlobalFilter, Ordered {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String existing = exchange.getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER);
        String correlationId = (existing != null && !existing.isBlank()) ? existing : UUID.randomUUID().toString();

        HttpHeaders mutableHeaders = new HttpHeaders();
        mutableHeaders.addAll(exchange.getRequest().getHeaders());
        mutableHeaders.set(CORRELATION_ID_HEADER, correlationId);

        ServerHttpRequest decoratedRequest = new ServerHttpRequestDecorator(exchange.getRequest()) {
            @Override
            public HttpHeaders getHeaders() {
                return mutableHeaders;
            }
        };

        exchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, correlationId);
        return chain.filter(exchange.mutate().request(decoratedRequest).build());
    }

    @Override
    public int getOrder() {
        // Run early so the id is present for downstream filters and logging.
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
