package com.kevin.fincore.account.controller;

import com.kevin.fincore.account.dto.AccountResponse;
import com.kevin.fincore.account.dto.DepositRequest;
import com.kevin.fincore.account.entity.Account;
import com.kevin.fincore.account.service.AccountService;
import com.kevin.fincore.transaction.dto.TransactionResponse;
import com.kevin.fincore.transaction.service.TransactionService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;
    private final TransactionService transactionService; 

    public AccountController(AccountService accountService,
                             TransactionService transactionService) { 
        this.accountService = accountService;
        this.transactionService = transactionService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        Account account = accountService.createAccount(userId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(AccountResponse.fromEntity(account));
    }

    @GetMapping
    public ResponseEntity<List<AccountResponse>> getMyAccounts(
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());

        List<AccountResponse> accounts = accountService
                .getMyAccounts(userId)
                .stream()
                .map(AccountResponse::fromEntity)
                .toList();

        return ResponseEntity.ok(accounts);
    }
    // Endpoint para obter detalhes de uma conta específica
    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getMyAccount(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        Account account = accountService.getMyAccount(id, userId);

        return ResponseEntity.ok(AccountResponse.fromEntity(account));
    }
    // Endpoint para depositar em uma conta
    @PostMapping("/{id}/deposit")
    public ResponseEntity<AccountResponse> deposit(
            @PathVariable UUID id,
            @Valid @RequestBody DepositRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        AccountResponse response = accountService.deposit(id, userId, request);

        return ResponseEntity.ok(response);
    }

    // Extrato da conta
    @GetMapping("/{id}/transactions")
    public ResponseEntity<List<TransactionResponse>> getAccountTransactions(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());

        return ResponseEntity.ok(
                transactionService.getAccountTransactions(id, userId));
    }
}