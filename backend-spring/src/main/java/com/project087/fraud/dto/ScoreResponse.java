package com.project087.fraud.dto;

import java.util.List;

public record ScoreResponse(
        String requestId,
        String auditId,
        String txnId,
        String jobStatus,
        String scoringMode,
        String rulesVersion,
        String modelVersion,
        int ruleScore,
        Double mlProbability,
        int finalRiskScore,
        String decision,
        String severity,
        List<String> evidence,
        double confidence,
        String policy,
        boolean requiresHumanReview,
        long latencyMs
) {
}
