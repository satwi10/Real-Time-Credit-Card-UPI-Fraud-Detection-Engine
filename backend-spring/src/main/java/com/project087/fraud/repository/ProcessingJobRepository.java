package com.project087.fraud.repository;

import com.project087.fraud.entity.ProcessingJobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ProcessingJobRepository extends JpaRepository<ProcessingJobEntity, Long> {
    Optional<ProcessingJobEntity> findTopByTxnIdOrderByIdDesc(String txnId);
}
