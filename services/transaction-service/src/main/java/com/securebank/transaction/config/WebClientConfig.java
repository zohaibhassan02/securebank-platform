package com.securebank.transaction.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

/**
 * WebClient pointed at auth-service, with a bounded response timeout so a slow/hung auth-service
 * can't block transfer requests indefinitely.
 */
@Configuration
public class WebClientConfig {

    @Bean
    public WebClient authServiceWebClient(WebClient.Builder builder, TransactionProperties properties) {
        HttpClient httpClient = HttpClient.create().responseTimeout(properties.lookupTimeout());
        return builder
                .baseUrl(properties.authServiceBaseUri())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}
