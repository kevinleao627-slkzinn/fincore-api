package com.kevin.fincore.account.controller;

import com.kevin.fincore.account.dto.AccountResponse;
import com.kevin.fincore.account.dto.DepositRequest;
import com.kevin.fincore.account.entity.Account;
import com.kevin.fincore.account.service.AccountService;
import com.kevin.fincore.transaction.dto.TransactionResponse;
import com.kevin.fincore.transaction.service.TransactionService;

import jakarta.validation.Valid;

import org.springframework.data.domain.PageRequest; // Importa a classe PageRequest para criar objetos Pageable com parâmetros de página e tamanho.
import org.springframework.data.web.PagedModel; // Importa a classe PagedModel para encapsular respostas paginadas, incluindo metadados de paginação e links de navegação.
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal; // Importa a anotação AuthenticationPrincipal para injetar o principal autenticado (usuário) no método do controlador.
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*; // Importa as anotações do Spring Web para definir controladores REST, mapeamento de URLs e manipulação de solicitações HTTP.
import org.springframework.data.domain.Pageable; // Importa a interface Pageable para representar informações de paginação, como número da página e tamanho da página.

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/accounts")
public class AccountController { // Controlador para gerenciar contas e transações relacionadas a contas.

    private final AccountService accountService;
    private final TransactionService transactionService; 

    public AccountController(AccountService accountService,
                             TransactionService transactionService) { 
        this.accountService = accountService;
        this.transactionService = transactionService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount( // Cria uma nova conta para o usuário autenticado.
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        Account account = accountService.createAccount(userId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(AccountResponse.fromEntity(account));
    }

    @GetMapping
    public ResponseEntity<List<AccountResponse>> getMyAccounts( // Retorna todas as contas do usuário autenticado.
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
    // Endpoint para obter transações de uma conta específica
    @GetMapping("/{id}/transactions")
    public ResponseEntity<PagedModel<TransactionResponse>> getAccountTransactions(
        @PathVariable UUID id,
        @RequestParam(defaultValue = "0") int page, // Página inicial (0-based)
        @RequestParam(defaultValue = "10") int size, // Tamanho da página (número de transações por página)
        @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());

        Pageable pageable = PageRequest.of( // Garante que os parâmetros de página e tamanho estejam dentro dos limites válidos.
            Math.max(page, 0),
            Math.min(Math.max(size, 1), 100));

        return ResponseEntity.ok(new PagedModel<>( // Retorna uma resposta paginada com as transações da conta.
            transactionService.getAccountTransactions(id, userId, pageable)));
}
}