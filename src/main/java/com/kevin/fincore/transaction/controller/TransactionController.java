package com.kevin.fincore.transaction.controller;

import com.kevin.fincore.config.OpenApiConfig;
import com.kevin.fincore.transaction.dto.TransactionRequest;
import com.kevin.fincore.transaction.dto.TransactionResponse;
import com.kevin.fincore.transaction.service.TransactionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Transferências", description = "Transferências entre contas")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    // Realiza uma transferência a partir de uma conta do usuário autenticado.
    @Operation(
        summary = "Realizar transferência",
        description = "Debita a conta de origem (que deve pertencer ao usuário autenticado) e credita a de destino, de forma atômica e com bloqueio das contas.")
    @ApiResponse(responseCode = "201", description = "Transferência realizada")
    @ApiResponse(responseCode = "400", description = "Dados inválidos")
    @ApiResponse(responseCode = "401", description = "Token ausente ou inválido")
    @ApiResponse(responseCode = "404", description = "Conta inexistente ou de origem de outro usuário")
    @ApiResponse(responseCode = "422", description = "Regra de negócio violada: saldo insuficiente, mesma conta ou conta inativa")
    @PostMapping
    public ResponseEntity<TransactionResponse> createTransaction(
            @Valid @RequestBody TransactionRequest request,
            @AuthenticationPrincipal Jwt jwt) {

        UUID userId = UUID.fromString(jwt.getSubject());

        TransactionResponse response =
                transactionService.createTransaction(request, userId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}