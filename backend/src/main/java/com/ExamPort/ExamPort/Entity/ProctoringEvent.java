package com.ExamPort.ExamPort.Entity;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "proctoring_events")
public class ProctoringEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_uid", nullable = false, unique = true, length = 64)
    private String eventUid;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "module", nullable = false, length = 32)
    private String module;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "confidence", nullable = false)
    private double confidence = 1.0;

    @Column(name = "severity", nullable = false, length = 16)
    private String severity = "low";

    @Column(name = "weight_applied", nullable = false)
    private int weightApplied = 0;

    @Column(name = "evidence_url", length = 512)
    private String evidenceUrl;

    @Column(name = "details_json", columnDefinition = "TEXT")
    private String detailsJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private ProctoringReviewStatus reviewStatus = ProctoringReviewStatus.ACTIVE;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt = LocalDateTime.now();

    @PrePersist
    protected void onCreate() {
        if (this.occurredAt == null) this.occurredAt = LocalDateTime.now();
        if (this.reviewStatus == null) this.reviewStatus = ProctoringReviewStatus.ACTIVE;
        if (this.severity == null || this.severity.isBlank()) this.severity = "low";
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEventUid() { return eventUid; }
    public void setEventUid(String eventUid) { this.eventUid = eventUid; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public String getModule() { return module; }
    public void setModule(String module) { this.module = module; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public double getConfidence() { return confidence; }
    public void setConfidence(double confidence) { this.confidence = confidence; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public int getWeightApplied() { return weightApplied; }
    public void setWeightApplied(int weightApplied) { this.weightApplied = weightApplied; }
    public String getEvidenceUrl() { return evidenceUrl; }
    public void setEvidenceUrl(String evidenceUrl) { this.evidenceUrl = evidenceUrl; }
    public String getDetailsJson() { return detailsJson; }
    public void setDetailsJson(String detailsJson) { this.detailsJson = detailsJson; }
    public ProctoringReviewStatus getReviewStatus() { return reviewStatus; }
    public void setReviewStatus(ProctoringReviewStatus reviewStatus) { this.reviewStatus = reviewStatus; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }
}
