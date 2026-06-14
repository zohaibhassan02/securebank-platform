package com.securebank.gateway.filter;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static com.securebank.gateway.filter.CorrelationIdGlobalFilter.CORRELATION_ID_HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CorrelationIdGlobalFilterTest {

    private final CorrelationIdGlobalFilter filter = new CorrelationIdGlobalFilter();

    @Test
    void generatesCorrelationIdWhenAbsentAndEchoesItOnTheResponse() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/auth/x").build());
        ArgumentCaptor<ServerWebExchange> forwarded = ArgumentCaptor.forClass(ServerWebExchange.class);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(forwarded.capture())).thenReturn(Mono.empty());

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        String generated = forwarded.getValue().getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER);
        assertThat(generated).isNotBlank();
        // The same id is propagated downstream and echoed back to the caller.
        assertThat(exchange.getResponse().getHeaders().getFirst(CORRELATION_ID_HEADER)).isEqualTo(generated);
    }

    @Test
    void preservesACorrelationIdSuppliedByTheCaller() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/auth/x").header(CORRELATION_ID_HEADER, "client-supplied-123").build());
        ArgumentCaptor<ServerWebExchange> forwarded = ArgumentCaptor.forClass(ServerWebExchange.class);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);
        when(chain.filter(forwarded.capture())).thenReturn(Mono.empty());

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(forwarded.getValue().getRequest().getHeaders().getFirst(CORRELATION_ID_HEADER))
                .isEqualTo("client-supplied-123");
        assertThat(exchange.getResponse().getHeaders().getFirst(CORRELATION_ID_HEADER))
                .isEqualTo("client-supplied-123");
    }

    @Test
    void runsWithHighPrecedenceSoTheIdIsAvailableEarly() {
        assertThat(filter.getOrder()).isLessThan(0);
    }
}
