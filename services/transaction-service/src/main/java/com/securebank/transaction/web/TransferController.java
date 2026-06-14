package com.securebank.transaction.web;

import com.securebank.transaction.domain.Transfer;
import com.securebank.transaction.service.TransferService;
import com.securebank.transaction.web.dto.CreateTransferRequest;
import com.securebank.transaction.web.dto.TransferResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transfers", description = "Peer-to-peer transfers")
public class TransferController {

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    @PostMapping("/transfers")
    @Operation(summary = "Initiate a transfer to another user (asynchronous; starts PENDING)")
    public ResponseEntity<TransferResponse> createTransfer(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request) {
        Transfer transfer = transferService.initiateTransfer(
                jwt.getSubject(), jwt.getTokenValue(),
                request.toUserEmail(), request.amount(), request.currency(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(TransferResponse.from(transfer));
    }

    @GetMapping("/transfers/{id}")
    @Operation(summary = "Get a transfer (only the sender or recipient may view it)")
    public TransferResponse getTransfer(@AuthenticationPrincipal Jwt jwt, @PathVariable String id) {
        Transfer transfer = transferService.getById(id);
        String caller = jwt.getSubject();
        if (!caller.equals(transfer.fromUserId()) && !caller.equals(transfer.toUserId())) {
            throw new AccessDeniedException("Not a participant of this transfer");
        }
        return TransferResponse.from(transfer);
    }
}
