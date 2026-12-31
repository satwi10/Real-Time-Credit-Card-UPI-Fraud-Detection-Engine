package com.project087.fraud.controller;

import com.project087.fraud.dto.ScoreResponse;
import com.project087.fraud.dto.TransactionEventRequest;
import com.project087.fraud.security.AuthenticatedUser;
import com.project087.fraud.security.RequestIdFilter;
import com.project087.fraud.service.ScoringService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1")
public class EventAndScoreController {

    private final ScoringService scoringService;

    public EventAndScoreController(ScoringService scoringService) {
        this.scoringService = scoringService;
    }

    @PostMapping("/events")
    @PreAuthorize("hasAnyRole('USER','REVIEWER','ADMIN')")
    public ResponseEntity<Map<String, Object>> ingestEvent(
            @Valid @RequestBody TransactionEventRequest req,
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest httpReq) {
        String requestId = (String) httpReq.getAttribute(RequestIdFilter.MDC_KEY);
        Map<String, Object> result = scoringService.ingestEvent(req, user.userId(), user.email(), requestId);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @PostMapping("/score")
    @PreAuthorize("hasAnyRole('USER','REVIEWER','ADMIN')")
    public ResponseEntity<ScoreResponse> score(
            @RequestParam(required = false) String txnId,
            @Valid @RequestBody(required = false) TransactionEventRequest req,
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest httpReq) {
        if ((txnId == null || txnId.isBlank()) && req == null) {
            throw new IllegalArgumentException("Provide either txnId query parameter or transaction JSON body");
        }
        String requestId = (String) httpReq.getAttribute(RequestIdFilter.MDC_KEY);
        ScoreResponse resp = scoringService.scoreExistingOrNew(req, txnId, user.userId(), user.email(), requestId);
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }
}
