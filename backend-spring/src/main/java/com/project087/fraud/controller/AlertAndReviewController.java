package com.project087.fraud.controller;

import com.project087.fraud.entity.FraudPredictionEntity;
import com.project087.fraud.entity.ReviewFeedbackEntity;
import com.project087.fraud.exception.ResourceNotFoundException;
import com.project087.fraud.repository.FraudPredictionRepository;
import com.project087.fraud.repository.ReviewFeedbackRepository;
import com.project087.fraud.security.AuthenticatedUser;
import com.project087.fraud.security.RequestIdFilter;
import com.project087.fraud.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/v1")
public class AlertAndReviewController {

    public record FeedbackRequest(
            @NotNull Long predictionId,
            @NotBlank @Pattern(regexp = "^(APPROVE|CONFIRM_FRAUD)$", message = "overrideAction must be APPROVE or CONFIRM_FRAUD")
            String overrideAction,
            @NotBlank(message = "notes are required") String notes
    ) {}

    private final FraudPredictionRepository predictionRepository;
    private final ReviewFeedbackRepository feedbackRepository;
    private final AuditService auditService;

    public AlertAndReviewController(FraudPredictionRepository predictionRepository,
                                    ReviewFeedbackRepository feedbackRepository,
                                    AuditService auditService) {
        this.predictionRepository = predictionRepository;
        this.feedbackRepository = feedbackRepository;
        this.auditService = auditService;
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAnyRole('REVIEWER','ADMIN')")
    public ResponseEntity<Page<FraudPredictionEntity>> getAlerts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<FraudPredictionEntity> alerts = predictionRepository.findByDecisionIn(
                List.of("FLAG_FOR_REVIEW", "HOLD_HIGH_RISK"), pageable);
        return ResponseEntity.ok(alerts);
    }

    @PostMapping("/feedback")
    @PreAuthorize("hasAnyRole('REVIEWER','ADMIN')")
    public ResponseEntity<Map<String, Object>> submitFeedback(
            @Valid @RequestBody FeedbackRequest req,
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest httpReq) {
        FraudPredictionEntity pred = predictionRepository.findById(req.predictionId())
                .orElseThrow(() -> new ResourceNotFoundException("Prediction not found: " + req.predictionId()));

        String requestId = (String) httpReq.getAttribute(RequestIdFilter.MDC_KEY);
        String auditId = auditService.record(
                requestId,
                user.email(),
                "REVIEW_OVERRIDE",
                "FRAUD_PREDICTION",
                pred.getTxnId(),
                Map.of("overrideAction", req.overrideAction(), "predictionId", pred.getId())
        );

        ReviewFeedbackEntity fb = new ReviewFeedbackEntity();
        fb.setPredictionId(pred.getId());
        fb.setTxnId(pred.getTxnId());
        fb.setReviewerId(user.userId());
        fb.setOverrideAction(req.overrideAction());
        fb.setNotes(req.notes().trim());
        fb.setAuditId(auditId);
        fb = feedbackRepository.save(fb);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "feedbackId", fb.getId(),
                "auditId", auditId,
                "txnId", pred.getTxnId(),
                "overrideAction", fb.getOverrideAction()
        ));
    }
}
