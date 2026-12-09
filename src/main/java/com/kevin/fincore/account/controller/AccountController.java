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
import org.springframework.format.annotation.DateTimeFormat; // Importa a anotação DateTimeFormat para formatar parâmetros de data na solicitação HTTP, permitindo que datas sejam passadas como strings e convertidas para objetos LocalDate.
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity; // Importa a classe ResponseEntity para construir respostas HTTP com status e corpo personalizados.
import org.springframework.security.core.annotation.AuthenticationPrincipal; // Importa a anotação AuthenticationPrincipal para injetar o principal autenticado (usuário) no método do controlador.
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*; // Importa as anotações do Spring Web para definir controladores REST, mapeamento de URLs e manipulação de solicitações HTTP.
import org.springframework.data.domain.Pageable; // Importa a interface Pageable para representar informações de paginação, como número da página e tamanho da página.

import java.time.LocalDate; // Importa a classe LocalDate para representar datas sem informações de hora, útil para filtrar transações por data.
import java.util.List; // Importa a classe List para trabalhar com coleções de objetos, como listas de contas ou transações.
import java.util.UUID; // Importa a classe UUID para representar identificadores únicos universais, usados para identificar contas e transações de forma única.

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
        public ResponseEntity<PagedModel<TransactionResponse>> getAccountTransactions( // Retorna uma lista paginada de transações para uma conta específica, filtrando por período de datas, se fornecido.
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @AuthenticationPrincipal Jwt jwt) {

        // Rejeita período invertido.
            if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            return ResponseEntity.badRequest().build();
            }

        UUID userId = UUID.fromString(jwt.getSubject()); // Obtém o ID do usuário autenticado a partir do token JWT.

        Pageable pageable = PageRequest.of( // Cria um objeto Pageable com base nos parâmetros de página e tamanho fornecidos na solicitação, garantindo que os valores estejam dentro dos limites aceitáveis.
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100));

        return ResponseEntity.ok(new PagedModel<>( // Retorna uma resposta paginada contendo as transações da conta especificada, encapsuladas em um PagedModel que inclui metadados de paginação e links de navegação.
                transactionService.getAccountTransactions(
                        id, userId, startDate, endDate, pageable)));
    }
}