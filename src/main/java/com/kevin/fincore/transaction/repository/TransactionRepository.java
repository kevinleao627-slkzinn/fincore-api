package com.kevin.fincore.transaction.repository;

import com.kevin.fincore.transaction.entity.Transaction;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    List<Transaction> findAllBySourceAccountId(UUID accountId);

    List<Transaction> findAllByDestinationAccountId(UUID accountId);

    @Query("""
            SELECT t FROM Transaction t
            WHERE (t.sourceAccount.id = :accountId
                   OR t.destinationAccount.id = :accountId)
              AND t.createdAt >= :start
              AND t.createdAt < :end
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findStatement(
            @Param("accountId") UUID accountId,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end,
            Pageable pageable);
}

