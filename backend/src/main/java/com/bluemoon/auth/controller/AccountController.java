package com.bluemoon.auth.controller;

import com.bluemoon.auth.dto.AuthDtos.AccountResponse;
import com.bluemoon.auth.service.AccountService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Account review. Like every endpoint outside /api/v1/auth, it needs an APPROVED account (SecurityConfig). */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public ResponseEntity<List<AccountResponse>> list(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(accountService.list(status));
    }

    @GetMapping("/pending-count")
    public ResponseEntity<Map<String, Long>> pendingCount() {
        return ResponseEntity.ok(Map.of("count", accountService.pendingCount()));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<AccountResponse> approve(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(accountService.approve(id, authentication.getName()));
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<AccountResponse> reject(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(accountService.reject(id, authentication.getName()));
    }
}
