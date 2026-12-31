package com.project087.fraud.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "review_feedback")
public class ReviewFeedbackEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "prediction_id", nullable = false)
    private Long predictionId;

    @Column(name = "txn_id", nullable = false, length = 64)
    private String txnId;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Column(name = "override_action", nullable = false, length = 32)
    private String overrideAction;

    @Column(nullable = false)
    private String notes;

    @Column(name = "audit_id", nullable = false, length = 64)
    private String auditId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public Long getPredictionId() { return predictionId; }
    public void setPredictionId(Long predictionId) { this.predictionId = predictionId; }
    public String getTxnId() { return txnId; }
    public void setTxnId(String txnId) { this.txnId = txnId; }
    public Long getReviewerId() { return reviewerId; }
    public void setReviewerId(Long reviewerId) { this.reviewerId = reviewerId; }
    public String getOverrideAction() { return overrideAction; }
    public void setOverrideAction(String overrideAction) { this.overrideAction = overrideAction; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getAuditId() { return auditId; }
    public void setAuditId(String auditId) { this.auditId = auditId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
