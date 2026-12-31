package com.project087.fraud.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "fraud_predictions")
public class FraudPredictionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "txn_id", nullable = false, unique = true, length = 64)
    private String txnId;

    @Column(name = "request_id", nullable = false, length = 64)
    private String requestId;

    @Column(name = "audit_id", nullable = false, length = 64)
    private String auditId;

    @Column(name = "scoring_mode", nullable = false, length = 32)
    private String scoringMode;

    @Column(name = "rules_version", nullable = false, length = 32)
    private String rulesVersion;

    @Column(name = "model_version", length = 32)
    private String modelVersion;

    @Column(name = "rule_score", nullable = false)
    private int ruleScore;

    @Column(name = "ml_probability")
    private Double mlProbability;

    @Column(name = "final_risk_score", nullable = false)
    private int finalRiskScore;

    @Column(nullable = false, length = 32)
    private String decision;

    @Column(nullable = false, length = 16)
    private String severity;

    @Column(nullable = false)
    private double confidence;

    @Column(nullable = false, length = 64)
    private String policy;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "evidence_json", nullable = false, columnDefinition = "jsonb")
    private List<String> evidenceJson = List.of();

    @Column(name = "requires_human_review", nullable = false)
    private boolean requiresHumanReview;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getTxnId() { return txnId; }
    public void setTxnId(String txnId) { this.txnId = txnId; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getAuditId() { return auditId; }
    public void setAuditId(String auditId) { this.auditId = auditId; }
    public String getScoringMode() { return scoringMode; }
    public void setScoringMode(String scoringMode) { this.scoringMode = scoringMode; }
    public String getRulesVersion() { return rulesVersion; }
    public void setRulesVersion(String rulesVersion) { this.rulesVersion = rulesVersion; }
    public String getModelVersion() { return modelVersion; }
    public void setModelVersion(String modelVersion) { this.modelVersion = modelVersion; }
    public int getRuleScore() { return ruleScore; }
    public void setRuleScore(int ruleScore) { this.ruleScore = ruleScore; }
    public Double getMlProbability() { return mlProbability; }
    public void setMlProbability(Double mlProbability) { this.mlProbability = mlProbability; }
    public int getFinalRiskScore() { return finalRiskScore; }
    public void setFinalRiskScore(int finalRiskScore) { this.finalRiskScore = finalRiskScore; }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public double getConfidence() { return confidence; }
    public void setConfidence(double confidence) { this.confidence = confidence; }
    public String getPolicy() { return policy; }
    public void setPolicy(String policy) { this.policy = policy; }
    public List<String> getEvidenceJson() { return evidenceJson; }
    public void setEvidenceJson(List<String> evidenceJson) { this.evidenceJson = evidenceJson; }
    public boolean isRequiresHumanReview() { return requiresHumanReview; }
    public void setRequiresHumanReview(boolean requiresHumanReview) { this.requiresHumanReview = requiresHumanReview; }
    public long getLatencyMs() { return latencyMs; }
    public void setLatencyMs(long latencyMs) { this.latencyMs = latencyMs; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
