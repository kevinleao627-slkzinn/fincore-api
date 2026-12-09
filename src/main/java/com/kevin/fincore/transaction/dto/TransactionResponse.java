package com.kevin.fincore.transaction.dto;

import com.kevin.fincore.transaction.entity.Transaction;
import com.kevin.fincore.transaction.entity.TransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record TransactionResponse(
    UUID id,
    UUID sourceAccountId,
    UUID destinationAccountId,
    BigDecimal amount,
    TransactionType type,
    TransactionStatus status,
    LocalDateTime createdAt
) {

    // Usado ao criar uma transferência: quem faz é sempre a origem.
    public static TransactionResponse fromEntity(Transaction transaction) {
        return fromEntity(transaction, transaction.getSourceAccount().getId());
    }

    // Usado no extrato: a direção depende da conta consultada.
    public static TransactionResponse fromEntity(
            Transaction transaction,
            UUID accountId) {

        TransactionType type =
            transaction.getSourceAccount().getId().equals(accountId)
                ? TransactionType.OUTGOING
                : TransactionType.INCOMING;

        return new TransactionResponse(
            transaction.getId(),
            transaction.getSourceAccount().getId(),
            transaction.getDestinationAccount().getId(),
            transaction.getAmount(),
            type,
            transaction.getStatus(),
            transaction.getCreatedAt()
        );
    }
}