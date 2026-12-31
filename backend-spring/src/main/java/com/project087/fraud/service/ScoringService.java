package com.project087.fraud.service;

import com.project087.fraud.dto.ScoreResponse;
import com.project087.fraud.dto.TransactionEventRequest;
import com.project087.fraud.entity.FraudPredictionEntity;
import com.project087.fraud.entity.ProcessingJobEntity;
import com.project087.fraud.entity.TransactionEntity;
import com.project087.fraud.exception.DuplicateTransactionException;
import com.project087.fraud.exception.ResourceNotFoundException;
import com.project087.fraud.repository.FraudPredictionRepository;
import com.project087.fraud.repository.ProcessingJobRepository;
import com.project087.fraud.repository.TransactionRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ScoringService {

    private static final Map<String, Object> DEFAULT_THRESHOLDS = Map.of("flagMin", 35, "holdMin", 75);
    private static final Map<String, Object> DEFAULT_WEIGHTS = Map.of("ruleWeight", 0.40, "mlWeight", 0.60);
    private static final Map<String, Object> DEFAULT_RULE_LIMITS = Map.of(
            "nightAmountMax", 15000.0,
            "velocity1hMax", 5,
            "avgMultiplier", 5.0,
            "avgMinAmount", 5000.0,
            "upiDrainRatio", 0.85,
            "smallTxn10mMax", 3,
            "smallTxnAmountMax", 100.0,
            "locationMismatchMinAmount", 3000.0,
            "riskyCategoryMinAmount", 5000.0
    );

    private final TransactionRepository transactionRepository;
    private final ProcessingJobRepository jobRepository;
    private final FraudPredictionRepository predictionRepository;
    private final RulesEngineService rulesEngineService;
    private final MlClientService mlClientService;
    private final ConfigCacheService configCacheService;
    private final AuditService auditService;
    private final StringRedisTemplate redisTemplate;

    public ScoringService(TransactionRepository transactionRepository,
                          ProcessingJobRepository jobRepository,
                          FraudPredictionRepository predictionRepository,
                          RulesEngineService rulesEngineService,
                          MlClientService mlClientService,
                          ConfigCacheService configCacheService,
                          AuditService auditService,
                          StringRedisTemplate redisTemplate) {
        this.transactionRepository = transactionRepository;
        this.jobRepository = jobRepository;
        this.predictionRepository = predictionRepository;
        this.rulesEngineService = rulesEngineService;
        this.mlClientService = mlClientService;
        this.configCacheService = configCacheService;
        this.auditService = auditService;
        this.redisTemplate = redisTemplate;
    }

    @Transactional
    public Map<String, Object> ingestEvent(TransactionEventRequest req,
                                           Long userId,
                                           String actorEmail,
                                           String requestId) {
        checkDuplicate(req.txnId());

        TransactionEntity txn = toEntity(req, userId);
        txn = transactionRepository.save(txn);

        ProcessingJobEntity job = new ProcessingJobEntity();
        job.setTxnId(txn.getTxnId());
        job.setRequestId(requestId);
        job.setStatus("PENDING");
        jobRepository.save(job);

        String auditId = auditService.record(
                requestId,
                actorEmail,
                "EVENT_INGESTED",
                "TRANSACTION",
                txn.getTxnId(),
                Map.of("channel", txn.getChannel(), "amount", txn.getAmount())
        );

        return Map.of(
                "eventId", txn.getId(),
                "txnId", txn.getTxnId(),
                "status", "PENDING",
                "auditId", auditId
        );
    }

    @Transactional
    public ScoreResponse scoreExistingOrNew(TransactionEventRequest req,
                                            String existingTxnId,
                                            Long userId,
                                            String actorEmail,
                                            String requestId) {
        long startNs = System.nanoTime();
        TransactionEntity txn;
        if (existingTxnId != null && !existingTxnId.isBlank()) {
            txn = transactionRepository.findByTxnId(existingTxnId)
                    .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + existingTxnId));
        } else {
            checkDuplicate(req.txnId());
            txn = transactionRepository.save(toEntity(req, userId));
        }

        ProcessingJobEntity job = jobRepository.findTopByTxnIdOrderByIdDesc(txn.getTxnId())
                .orElseGet(() -> {
                    ProcessingJobEntity j = new ProcessingJobEntity();
                    j.setTxnId(txn.getTxnId());
                    j.setRequestId(requestId);
                    return j;
                });
        job.setStatus("PROCESSING");
        jobRepository.save(job);

        Map<String, Object> ruleLimits = configCacheService.getConfig("rule_limits", DEFAULT_RULE_LIMITS);
        Map<String, Object> thresholds = configCacheService.getConfig("decision_thresholds", DEFAULT_THRESHOLDS);
        Map<String, Object> weights = configCacheService.getConfig("scoring_weights", DEFAULT_WEIGHTS);

        RulesEngineService.RulesResult rulesResult = rulesEngineService.evaluate(txn, ruleLimits, thresholds);

        String scoringMode;
        String modelVersion = null;
        Double mlProbability = null;
        List<String> mlReasons = List.of();
        String jobStatus;

        try {
            MlClientService.MlPredictResponse mlResp = mlClientService.predict(txn, requestId);
            if (mlResp != null) {
                scoringMode = "HYBRID_RULES_ML";
                modelVersion = mlResp.modelVersion();
                mlProbability = mlResp.mlProbability();
                mlReasons = mlResp.topReasons() != null ? mlResp.topReasons() : List.of();
                jobStatus = "COMPLETED";
            } else {
                scoringMode = "RULES_ONLY_FALLBACK";
                jobStatus = "FALLBACK";
                job.setErrorDetail("Empty response from ML service");
            }
        } catch (Exception ex) {
            scoringMode = "RULES_ONLY_FALLBACK";
            jobStatus = "FALLBACK";
            job.setErrorDetail(ex.getMessage());
        }

        int finalRiskScore = computeFinalScore(rulesResult.score(), mlProbability, scoringMode, weights);
        int flagMin = ConfigCacheService.asInt(thresholds, "flagMin", 35);
        int holdMin = ConfigCacheService.asInt(thresholds, "holdMin", 75);

        String decision = mapDecision(finalRiskScore, flagMin, holdMin);
        String severity = mapSeverity(decision);
        String policy = mapPolicy(decision);
        double confidence = computeConfidence(scoringMode, mlProbability, finalRiskScore);
        boolean requiresHumanReview = !"APPROVE".equals(decision);

        Set<String> evidenceSet = new LinkedHashSet<>(rulesResult.reasons());
        evidenceSet.addAll(mlReasons);
        List<String> evidence = new ArrayList<>(evidenceSet);

        long latencyMs = (System.nanoTime() - startNs) / 1_000_000L;

        job.setStatus(jobStatus);
        job.setFinishedAt(Instant.now());
        jobRepository.save(job);

        String auditId = auditService.record(
                requestId,
                actorEmail,
                "TRANSACTION_SCORED",
                "FRAUD_PREDICTION",
                txn.getTxnId(),
                Map.of(
                        "scoringMode", scoringMode,
                        "decision", decision,
                        "severity", severity,
                        "finalRiskScore", finalRiskScore
                )
        );

        FraudPredictionEntity pred = new FraudPredictionEntity();
        pred.setTxnId(txn.getTxnId());
        pred.setRequestId(requestId);
        pred.setAuditId(auditId);
        pred.setScoringMode(scoringMode);
        pred.setRulesVersion(RulesEngineService.RULES_VERSION);
        pred.setModelVersion(modelVersion);
        pred.setRuleScore(rulesResult.score());
        pred.setMlProbability(mlProbability);
        pred.setFinalRiskScore(finalRiskScore);
        pred.setDecision(decision);
        pred.setSeverity(severity);
        pred.setConfidence(confidence);
        pred.setPolicy(policy);
        pred.setEvidenceJson(evidence);
        pred.setRequiresHumanReview(requiresHumanReview);
        pred.setLatencyMs(latencyMs);
        predictionRepository.save(pred);

        return new ScoreResponse(
                requestId,
                auditId,
                txn.getTxnId(),
                jobStatus,
                scoringMode,
                RulesEngineService.RULES_VERSION,
                modelVersion,
                rulesResult.score(),
                mlProbability,
                finalRiskScore,
                decision,
                severity,
                evidence,
                confidence,
                policy,
                requiresHumanReview,
                latencyMs
        );
    }

    public int computeFinalScore(int ruleScore,
                                 Double mlProbability,
                                 String scoringMode,
                                 Map<String, Object> weights) {
        if (!"HYBRID_RULES_ML".equals(scoringMode) || mlProbability == null) {
            return Math.min(100, Math.max(0, ruleScore));
        }
        double rw = ConfigCacheService.asDouble(weights, "ruleWeight", 0.40);
        double mw = ConfigCacheService.asDouble(weights, "mlWeight", 0.60);
        long blended = Math.round(rw * ruleScore + mw * (mlProbability * 100.0));
        return (int) Math.min(100, Math.max(0, blended));
    }

    public String mapDecision(int finalRiskScore, int flagMin, int holdMin) {
        if (finalRiskScore < flagMin) {
            return "APPROVE";
        }
        if (finalRiskScore < holdMin) {
            return "FLAG_FOR_REVIEW";
        }
        return "HOLD_HIGH_RISK";
    }

    public String mapSeverity(String decision) {
        return switch (decision) {
            case "HOLD_HIGH_RISK" -> "HIGH";
            case "FLAG_FOR_REVIEW" -> "MEDIUM";
            default -> "LOW";
        };
    }

    public String mapPolicy(String decision) {
        return switch (decision) {
            case "HOLD_HIGH_RISK" -> "HOLD_AND_ESCALATE";
            case "FLAG_FOR_REVIEW" -> "MANUAL_REVIEW_REQUIRED";
            default -> "AUTO_APPROVE_V1";
        };
    }

    public double computeConfidence(String scoringMode, Double mlProbability, int finalRiskScore) {
        if ("HYBRID_RULES_ML".equals(scoringMode) && mlProbability != null) {
            double conf = Math.max(mlProbability, 1.0 - mlProbability);
            return Math.round(conf * 1000.0) / 1000.0;
        }
        double fallbackConf = Math.min(0.85, 0.55 + (finalRiskScore / 200.0));
        return Math.round(fallbackConf * 1000.0) / 1000.0;
    }

    private void checkDuplicate(String txnId) {
        try {
            Boolean set = redisTemplate.opsForValue().setIfAbsent("idem:" + txnId, "1", Duration.ofMinutes(15));
            if (Boolean.FALSE.equals(set)) {
                throw new DuplicateTransactionException("Duplicate txnId: " + txnId);
            }
        } catch (DuplicateTransactionException e) {
            throw e;
        } catch (Exception ignored) {
            // Redis unavailable; DB unique check still enforces idempotency
        }
        if (transactionRepository.existsByTxnId(txnId)) {
            throw new DuplicateTransactionException("Duplicate txnId: " + txnId);
        }
    }

    private TransactionEntity toEntity(TransactionEventRequest req, Long userId) {
        TransactionEntity t = new TransactionEntity();
        t.setTxnId(req.txnId().trim());
        t.setSubmittedByUserId(userId);
        t.setChannel(req.channel().trim().toUpperCase());
        t.setSenderId(req.senderId().trim());
        t.setReceiverId(req.receiverId().trim());
        t.setAmount(req.amount());
        t.setMerchantCategory(req.merchantCategory().trim().toUpperCase());
        t.setHourOfDay(req.hourOfDay());
        t.setIsNight(req.isNight() != null ? req.isNight() : (req.hourOfDay() <= 5 ? 1 : 0));
        t.setTxnVelocity1h(req.txnVelocity1h() != null ? req.txnVelocity1h() : 0);
        t.setSmallTxnCount10m(req.smallTxnCount10m() != null ? req.smallTxnCount10m() : 0);
        t.setAvgAmount30d(req.avgAmount30d() != null ? req.avgAmount30d() : BigDecimal.ZERO);
        t.setIsNewPayee(req.isNewPayee() != null ? req.isNewPayee() : 0);
        t.setIsNewDevice(req.isNewDevice() != null ? req.isNewDevice() : 0);
        t.setIsRemoteApp(req.isRemoteApp() != null ? req.isRemoteApp() : 0);
        t.setIsPrepaidCard(req.isPrepaidCard() != null ? req.isPrepaidCard() : 0);
        t.setLocationMismatch(req.locationMismatch() != null ? req.locationMismatch() : 0);
        t.setSharedIpFlag(req.sharedIpFlag() != null ? req.sharedIpFlag() : 0);
        t.setOldBalance(req.oldBalance());
        t.setNewBalance(req.newBalance());
        t.setRecentInboundCredit(req.recentInboundCredit() != null ? req.recentInboundCredit() : 0);
        return t;
    }
}
