package com.kevin.fincore.transaction.service;

import com.kevin.fincore.account.entity.Account;
import com.kevin.fincore.account.entity.AccountStatus;
import com.kevin.fincore.account.exception.AccountNotFoundException;
import com.kevin.fincore.account.repository.AccountRepository;
import com.kevin.fincore.common.exception.BusinessRuleException;
import com.kevin.fincore.transaction.dto.TransactionRequest;
import com.kevin.fincore.transaction.dto.TransactionResponse;
import com.kevin.fincore.transaction.entity.Transaction;
import com.kevin.fincore.transaction.entity.TransactionStatus;
import com.kevin.fincore.transaction.repository.TransactionRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;

    public TransactionService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
    }

    @Transactional
    public TransactionResponse createTransaction(
            TransactionRequest request,
            UUID userId) {

        UUID sourceId = request.sourceAccountId();
        UUID destinationId = request.destinationAccountId();

        if (request.amount() == null || request.amount().signum() <= 0) {
            throw new BusinessRuleException(
                "O valor da transferência deve ser maior que zero.");
        }

        if (sourceId.equals(destinationId)) {
            throw new BusinessRuleException(
                "A conta de origem e destino não podem ser iguais.");
        }

        // Bloqueia as contas sempre na mesma ordem para reduzir deadlocks.
        UUID firstId = sourceId.compareTo(destinationId) < 0
                ? sourceId : destinationId;
        UUID secondId = sourceId.compareTo(destinationId) < 0
                ? destinationId : sourceId;

        Account firstAccount = accountRepository
                .findByIdWithLock(firstId)
                .orElseThrow(AccountNotFoundException::new);

        Account secondAccount = accountRepository
                .findByIdWithLock(secondId)
                .orElseThrow(AccountNotFoundException::new);

        Account sourceAccount = sourceId.equals(firstId)
                ? firstAccount : secondAccount;
        Account destinationAccount = destinationId.equals(firstId)
                ? firstAccount : secondAccount;

        // Conta de origem de outro usuário responde como "não encontrada".
        if (!sourceAccount.getUser().getId().equals(userId)) {
            throw new AccountNotFoundException();
        }

        if (sourceAccount.getStatus() != AccountStatus.ACTIVE
                || destinationAccount.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessRuleException(
                "As duas contas precisam estar ativas.");
        }

        if (sourceAccount.getBalance().compareTo(request.amount()) < 0) {
            throw new BusinessRuleException(
                "Saldo insuficiente para realizar a transferência.");
        }

        sourceAccount.debit(request.amount());
        destinationAccount.credit(request.amount());

        Transaction transaction = new Transaction();
        transaction.setSourceAccount(sourceAccount);
        transaction.setDestinationAccount(destinationAccount);
        transaction.setAmount(request.amount());
        transaction.setStatus(TransactionStatus.COMPLETED);

        return TransactionResponse.fromEntity(
                transactionRepository.save(transaction));
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> getAccountTransactions(
            UUID accountId,
            UUID userId,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable) {

        accountRepository
                .findByIdAndUserId(accountId, userId)
                .orElseThrow(AccountNotFoundException::new);

        // Sem data informada, usa um intervalo bem amplo.
        LocalDateTime start = (startDate != null ? startDate : LocalDate.of(1970, 1, 1))
                .atStartOfDay();

        // Soma um dia para incluir todo o dia final.
        LocalDateTime end = (endDate != null ? endDate : LocalDate.of(2999, 12, 31))
                .plusDays(1)
                .atStartOfDay();

        return transactionRepository
                .findStatement(accountId, start, end, pageable)
                .map(transaction ->
                        TransactionResponse.fromEntity(transaction, accountId));
    }
}