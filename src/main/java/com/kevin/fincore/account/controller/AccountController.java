package com.kevin.fincore.account.controller;

import com.kevin.fincore.account.dto.AccountResponse;
import com.kevin.fincore.account.dto.DepositRequest;
import com.kevin.fincore.account.entity.Account;
import com.kevin.fincore.account.service.AccountService;
import com.kevin.fincore.config.OpenApiConfig;
import com.kevin.fincore.transaction.dto.TransactionResponse;
import com.kevin.fincore.transaction.service.TransactionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Tag(name = "Contas", description = "Contas, depósitos e extrato do usuário autenticado")
@SecurityRequirement(name = OpenApiConfig.BEARER)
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

    // Cria uma nova conta para o usuário autenticado.
    @Operation(
        summary = "Criar conta",
        description = "Cria uma conta com saldo zero para o usuário autenticado.")
    @ApiResponse(responseCode = "201", description = "Conta criada")
    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        Account account = accountService.createAccount(userId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(AccountResponse.fromEntity(account));
    }

    // Retorna todas as contas do usuário autenticado.
    @Operation(summary = "Listar minhas contas")
    @ApiResponse(responseCode = "200", description = "Contas retornadas")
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

    // Obtém os detalhes de uma conta específica.
    @Operation(summary = "Consultar uma conta")
    @ApiResponse(responseCode = "200", description = "Conta retornada")
    @ApiResponse(responseCode = "404", description = "Conta inexistente ou de outro usuário")
    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getMyAccount(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        Account account = accountService.getMyAccount(id, userId);

        return ResponseEntity.ok(AccountResponse.fromEntity(account));
    }

    // Deposita um valor em uma conta.
    @Operation(summary = "Depositar na conta")
    @ApiResponse(responseCode = "200", description = "Depósito realizado")
    @ApiResponse(responseCode = "400", description = "Valor inválido ou conta inativa")
    @ApiResponse(responseCode = "404", description = "Conta inexistente ou de outro usuário")
    @PostMapping("/{id}/deposit")
    public ResponseEntity<AccountResponse> deposit(
            @PathVariable UUID id,
            @Valid @RequestBody DepositRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());
        AccountResponse response = accountService.deposit(id, userId, request);

        return ResponseEntity.ok(response);
    }

    // Extrato paginado da conta, com filtro opcional por período.
    @Operation(
        summary = "Extrato da conta",
        description = "Lista entradas e saídas da conta, da mais recente para a mais antiga, com paginação e filtro por período.")
    @ApiResponse(responseCode = "200", description = "Extrato retornado")
    @ApiResponse(responseCode = "400", description = "Período invertido ou parâmetro inválido")
    @ApiResponse(responseCode = "404", description = "Conta inexistente ou de outro usuário")
    @GetMapping("/{id}/transactions")
    public ResponseEntity<PagedModel<TransactionResponse>> getAccountTransactions(
            @PathVariable UUID id,
            @Parameter(description = "Página, começando em 0")
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Itens por página (1 a 100)")
            @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "Data inicial (yyyy-MM-dd)")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @Parameter(description = "Data final, inclusive (yyyy-MM-dd)")
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @AuthenticationPrincipal Jwt jwt) {

        // Rejeita período invertido.
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            return ResponseEntity.badRequest().build();
        }

        UUID userId = UUID.fromString(jwt.getSubject());

        // Mantém página e tamanho dentro de limites válidos.
        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), 100));

        return ResponseEntity.ok(new PagedModel<>(
                transactionService.getAccountTransactions(
                        id, userId, startDate, endDate, pageable)));
    }
}