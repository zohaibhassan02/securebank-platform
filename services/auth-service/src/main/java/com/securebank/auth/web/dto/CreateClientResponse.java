package com.securebank.auth.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.securebank.auth.service.ClientService;

/**
 * Response to client registration. {@code clientSecret} is present only for confidential clients and
 * is shown exactly once — it is never retrievable again.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CreateClientResponse(
        String id,
        String clientId,
        String clientSecret,
        boolean publicClient
) {
    public static CreateClientResponse from(ClientService.RegisteredClientResult result) {
        return new CreateClientResponse(result.id(), result.clientId(), result.clientSecret(), result.publicClient());
    }
}
