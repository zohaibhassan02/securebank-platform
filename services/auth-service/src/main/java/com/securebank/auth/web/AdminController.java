package com.securebank.auth.web;

import com.securebank.auth.service.ClientService;
import com.securebank.auth.service.UserService;
import com.securebank.auth.web.dto.CreateClientRequest;
import com.securebank.auth.web.dto.CreateClientResponse;
import com.securebank.auth.web.dto.PagedResponse;
import com.securebank.auth.web.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrative operations (ROLE_ADMIN)")
public class AdminController {

    private static final int MAX_PAGE_SIZE = 100;

    private final UserService userService;
    private final ClientService clientService;

    public AdminController(UserService userService, ClientService clientService) {
        this.userService = userService;
        this.clientService = clientService;
    }

    @GetMapping("/users")
    @Operation(summary = "List users (paginated)")
    public PagedResponse<UserResponse> listUsers(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        int boundedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<com.securebank.auth.domain.User> users = userService.listUsers(
                PageRequest.of(Math.max(page, 0), boundedSize, Sort.by("createdAt").descending()));
        return PagedResponse.from(users, UserResponse::from);
    }

    @PostMapping("/clients")
    @Operation(summary = "Register a new OAuth2 client")
    public ResponseEntity<CreateClientResponse> registerClient(@Valid @RequestBody CreateClientRequest request) {
        ClientService.RegisteredClientResult result = clientService.register(new ClientService.RegisterCommand(
                request.clientId(),
                request.publicClient(),
                request.allowedGrantTypes(),
                request.allowedScopes() == null ? java.util.Set.of() : request.allowedScopes(),
                request.redirectUris(),
                request.postLogoutRedirectUris(),
                request.accessTokenTtl(),
                request.refreshTokenTtl()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CreateClientResponse.from(result));
    }
}
