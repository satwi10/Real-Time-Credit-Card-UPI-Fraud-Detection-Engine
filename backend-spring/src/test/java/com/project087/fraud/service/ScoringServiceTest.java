package com.project087.fraud.service;

import com.project087.fraud.dto.ScoreResponse;
import com.project087.fraud.entity.ProcessingJobEntity;
import com.project087.fraud.entity.TransactionEntity;
import com.project087.fraud.repository.FraudPredictionRepository;
import com.project087.fraud.repository.ProcessingJobRepository;
import com.project087.fraud.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScoringServiceTest {

    @Mock TransactionRepository transactionRepository;
    @Mock ProcessingJobRepository jobRepository;
    @Mock FraudPredictionRepository predictionRepository;
    @Mock MlClientService mlClientService;
    @Mock ConfigCacheService configCacheService;
    @Mock AuditService auditService;
    @Mock StringRedisTemplate redisTemplate;

    private TransactionEntity sampleTxn() {
        TransactionEntity t = new TransactionEntity();
        t.setTxnId("TXN-100");
        t.setChannel("UPI");
        t.setSenderId("USR01");
        t.setReceiverId("new@upi");
        t.setAmount(new BigDecimal("18000.00"));
        t.setMerchantCategory("P2P_TRANSFER");
        t.setHourOfDay(2);
        t.setIsNight(1);
        t.setTxnVelocity1h(2);
        t.setSmallTxnCount10m(0);
        t.setAvgAmount30d(new BigDecimal("1000.00"));
        t.setIsNewPayee(1);
        t.setOldBalance(new BigDecimal("20000.00"));
        return t;
    }

    @Test
    void fallsBackToRulesOnlyWhenMlTimesOut() {
        ScoringService service = new ScoringService(
                transactionRepository, jobRepository, predictionRepository,
                new RulesEngineService(), mlClientService, configCacheService, auditService, redisTemplate
        );

        TransactionEntity txn = sampleTxn();
        when(transactionRepository.findByTxnId("TXN-100")).thenReturn(Optional.of(txn));
        when(jobRepository.findTopByTxnIdOrderByIdDesc("TXN-100")).thenReturn(Optional.of(new ProcessingJobEntity()));
        when(configCacheService.getConfig(anyString(), anyMap())).thenAnswer(inv -> inv.getArgument(1));
        when(mlClientService.predict(any(), anyString())).thenThrow(new RuntimeException("Read timed out"));
        when(auditService.record(anyString(), anyString(), anyString(), anyString(), anyString(), anyMap()))
                .thenReturn("aud-123456");

        ScoreResponse resp = service.scoreExistingOrNew(null, "TXN-100", 1L, "user@test", "req-1");
        assertEquals("RULES_ONLY_FALLBACK", resp.scoringMode());
        assertEquals("FALLBACK", resp.jobStatus());
        assertNull(resp.mlProbability());
        assertEquals("HOLD_HIGH_RISK", resp.decision());
        assertEquals("HIGH", resp.severity());
        assertEquals("HOLD_AND_ESCALATE", resp.policy());
        assertTrue(resp.requiresHumanReview());
    }

    @Test
    void blendsHybridScoreAndMapsSeverityAndPolicy() {
        ScoringService service = new ScoringService(
                transactionRepository, jobRepository, predictionRepository,
                new RulesEngineService(), mlClientService, configCacheService, auditService, redisTemplate
        );

        TransactionEntity txn = sampleTxn();
        when(transactionRepository.findByTxnId("TXN-100")).thenReturn(Optional.of(txn));
        when(jobRepository.findTopByTxnIdOrderByIdDesc("TXN-100")).thenReturn(Optional.of(new ProcessingJobEntity()));
        when(configCacheService.getConfig(anyString(), anyMap())).thenAnswer(inv -> inv.getArgument(1));
        when(mlClientService.predict(any(), anyString()))
                .thenReturn(new MlClientService.MlPredictResponse("xgb-v1.0", 0.92, List.of("Outbound transfer to new payee")));
        when(auditService.record(anyString(), anyString(), anyString(), anyString(), anyString(), anyMap()))
                .thenReturn("aud-654321");

        ScoreResponse resp = service.scoreExistingOrNew(null, "TXN-100", 1L, "user@test", "req-2");
        assertEquals("HYBRID_RULES_ML", resp.scoringMode());
        assertEquals("COMPLETED", resp.jobStatus());
        assertEquals("xgb-v1.0", resp.modelVersion());
        assertEquals(0.92, resp.mlProbability());
        assertEquals(0.92, resp.confidence());
        assertTrue(resp.finalRiskScore() >= 75);
        assertEquals("HOLD_HIGH_RISK", resp.decision());
        assertEquals("HIGH", resp.severity());
        assertEquals("HOLD_AND_ESCALATE", resp.policy());
    }
}
