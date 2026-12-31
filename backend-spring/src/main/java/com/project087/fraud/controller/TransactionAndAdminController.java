package com.project087.fraud.controller;

import com.project087.fraud.entity.*;
import com.project087.fraud.exception.ResourceNotFoundException;
import com.project087.fraud.repository.*;
import com.project087.fraud.security.AuthenticatedUser;
import com.project087.fraud.security.RequestIdFilter;
import com.project087.fraud.service.AuditService;
import com.project087.fraud.service.ConfigCacheService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1")
public class TransactionAndAdminController {

    private final TransactionRepository transactionRepository;
    private final FraudPredictionRepository predictionRepository;
    private final ProcessingJobRepository jobRepository;
    private final ReviewFeedbackRepository feedbackRepository;
    private final SystemConfigRepository configRepository;
    private final AuditEventRepository auditEventRepository;
    private final ConfigCacheService configCacheService;
    private final AuditService auditService;

    public TransactionAndAdminController(TransactionRepository transactionRepository,
                                         FraudPredictionRepository predictionRepository,
                                         ProcessingJobRepository jobRepository,
                                         ReviewFeedbackRepository feedbackRepository,
                                         SystemConfigRepository configRepository,
                                         AuditEventRepository auditEventRepository,
                                         ConfigCacheService configCacheService,
                                         AuditService auditService) {
        this.transactionRepository = transactionRepository;
        this.predictionRepository = predictionRepository;
        this.jobRepository = jobRepository;
        this.feedbackRepository = feedbackRepository;
        this.configRepository = configRepository;
        this.auditEventRepository = auditEventRepository;
        this.configCacheService = configCacheService;
        this.auditService = auditService;
    }

    @GetMapping("/transactions")
    @PreAuthorize("hasAnyRole('USER','REVIEWER','ADMIN')")
    public ResponseEntity<Page<TransactionEntity>> listTransactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal AuthenticatedUser user) {
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        if ("USER".equals(user.role())) {
            return ResponseEntity.ok(transactionRepository.findBySubmittedByUserId(user.userId(), pageable));
        }
        return ResponseEntity.ok(transactionRepository.findAll(pageable));
    }

    @GetMapping("/transactions/{txnId}")
    @PreAuthorize("hasAnyRole('USER','REVIEWER','ADMIN')")
    public ResponseEntity<Map<String, Object>> getTransactionDetail(
            @PathVariable String txnId,
            @AuthenticationPrincipal AuthenticatedUser user) {
        TransactionEntity txn = transactionRepository.findByTxnId(txnId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + txnId));
        if ("USER".equals(user.role()) && !user.userId().equals(txn.getSubmittedByUserId())) {
            throw new AccessDeniedException("Cannot view another user's transaction");
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("transaction", txn);
        detail.put("job", jobRepository.findTopByTxnIdOrderByIdDesc(txnId).orElse(null));
        FraudPredictionEntity pred = predictionRepository.findByTxnId(txnId).orElse(null);
        detail.put("prediction", pred);
        detail.put("reviews", pred != null ? feedbackRepository.findByPredictionId(pred.getId()) : List.of());
        return ResponseEntity.ok(detail);
    }

    @GetMapping("/metrics/summary")
    @PreAuthorize("hasAnyRole('REVIEWER','ADMIN')")
    public ResponseEntity<Map<String, Object>> metricsSummary() {
        long totalTxns = transactionRepository.count();
        long cardCount = transactionRepository.countByChannel("CARD");
        long upiCount = transactionRepository.countByChannel("UPI");
        long approved = predictionRepository.countByDecision("APPROVE");
        long flagged = predictionRepository.countByDecision("FLAG_FOR_REVIEW");
        long held = predictionRepository.countByDecision("HOLD_HIGH_RISK");
        long fallbackCount = predictionRepository.countByScoringMode("RULES_ONLY_FALLBACK");
        long overrideCount = feedbackRepository.count();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalTransactions", totalTxns);
        summary.put("channelSplit", Map.of("CARD", cardCount, "UPI", upiCount));
        summary.put("decisions", Map.of("APPROVE", approved, "FLAG_FOR_REVIEW", flagged, "HOLD_HIGH_RISK", held));
        summary.put("fallbackCount", fallbackCount);
        summary.put("overrideCount", overrideCount);
        return ResponseEntity.ok(summary);
    }

    @GetMapping("/admin/config")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<SystemConfigEntity>> getConfig() {
        return ResponseEntity.ok(configRepository.findAll());
    }

    @PutMapping("/admin/config/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SystemConfigEntity> updateConfig(
            @PathVariable String key,
            @RequestBody Map<String, Object> newValue,
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest httpReq) {
        SystemConfigEntity cfg = configRepository.findById(key)
                .orElseThrow(() -> new ResourceNotFoundException("Config key not found: " + key));
        cfg.setConfigValue(newValue);
        cfg.setUpdatedBy(user.email());
        cfg.setUpdatedAt(Instant.now());
        cfg = configRepository.save(cfg);
        configCacheService.evict(key);

        String requestId = (String) httpReq.getAttribute(RequestIdFilter.MDC_KEY);
        auditService.record(requestId, user.email(), "CONFIG_UPDATED", "SYSTEM_CONFIG", key, newValue);

        return ResponseEntity.ok(cfg);
    }

    @GetMapping("/admin/audit-events")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Page<AuditEventEntity>> getAuditEvents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(auditEventRepository.findAllByOrderByCreatedAtDesc(
                PageRequest.of(page, Math.min(size, 100))));
    }
}
