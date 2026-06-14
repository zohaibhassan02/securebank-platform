package com.securebank.wallet.web;

import com.securebank.wallet.service.WalletService;
import com.securebank.wallet.web.dto.AmountRequest;
import com.securebank.wallet.web.dto.PagedResponse;
import com.securebank.wallet.web.dto.TransactionResponse;
import com.securebank.wallet.web.dto.WalletResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/wallets")
@Tag(name = "Wallets", description = "Self-service wallet operations for the authenticated user")
public class WalletController {

    private static final int MAX_PAGE_SIZE = 100;

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get the authenticated user's wallet")
    public WalletResponse myWallet(@AuthenticationPrincipal Jwt jwt) {
        return WalletResponse.from(walletService.getByUserId(jwt.getSubject()));
    }

    @PostMapping("/me/deposit")
    @Operation(summary = "Deposit funds into the authenticated user's wallet")
    public WalletResponse deposit(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AmountRequest request) {
        return WalletResponse.from(walletService.deposit(jwt.getSubject(), request.amount(), request.currency()));
    }

    @PostMapping("/me/withdraw")
    @Operation(summary = "Withdraw funds (rejected when the balance is insufficient)")
    public WalletResponse withdraw(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AmountRequest request) {
        return WalletResponse.from(walletService.withdraw(jwt.getSubject(), request.amount(), request.currency()));
    }

    @GetMapping("/me/transactions")
    @Operation(summary = "List the authenticated user's wallet transactions (paginated)")
    public PagedResponse<TransactionResponse> transactions(@AuthenticationPrincipal Jwt jwt,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<com.securebank.wallet.domain.WalletTransaction> result = walletService.listTransactions(
                jwt.getSubject(), PageRequest.of(Math.max(page, 0), boundedSize, Sort.by("createdAt").descending()));
        return PagedResponse.from(result, TransactionResponse::from);
    }
}
