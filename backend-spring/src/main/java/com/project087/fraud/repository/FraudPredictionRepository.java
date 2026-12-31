package com.project087.fraud.repository;

import com.project087.fraud.entity.FraudPredictionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface FraudPredictionRepository extends JpaRepository<FraudPredictionEntity, Long> {
    Optional<FraudPredictionEntity> findByTxnId(String txnId);
    Page<FraudPredictionEntity> findByDecisionIn(List<String> decisions, Pageable pageable);
    long countByDecision(String decision);
    long countByScoringMode(String scoringMode);
}
