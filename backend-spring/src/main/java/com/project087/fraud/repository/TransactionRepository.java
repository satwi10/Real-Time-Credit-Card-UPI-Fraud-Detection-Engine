package com.project087.fraud.repository;

import com.project087.fraud.entity.TransactionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface TransactionRepository extends JpaRepository<TransactionEntity, Long> {
    Optional<TransactionEntity> findByTxnId(String txnId);
    boolean existsByTxnId(String txnId);
    Page<TransactionEntity> findBySubmittedByUserId(Long userId, Pageable pageable);
    Page<TransactionEntity> findByChannel(String channel, Pageable pageable);
    long countByChannel(String channel);
}
