package com.ExamPort.ExamPort.Entity;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "proctoring_sessions",
    uniqueConstraints = @UniqueConstraint(name = "uk_proctoring_session_exam_student", columnNames = {"exam_id", "student_id"})
)
public class ProctoringSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @Column(name = "session_uid", nullable = false, unique = true, length = 64)
    private String sessionUid;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProctoringSessionStatus status = ProctoringSessionStatus.ACTIVE;

    @Column(name = "consent_accepted_at", nullable = false)
    private LocalDateTime consentAcceptedAt = LocalDateTime.now();

    @Column(name = "risk_score", nullable = false)
    private int riskScore = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 10)
    private RiskLevel riskLevel = RiskLevel.LOW;

    @Column(name = "tab_switch_count", nullable = false)
    private int tabSwitchCount = 0;

    @Column(name = "active_alert_count", nullable = false)
    private int activeAlertCount = 0;

    @Column(name = "last_thumbnail_url", length = 512)
    private String lastThumbnailUrl;

    @Column(name = "last_heartbeat_at")
    private LocalDateTime lastHeartbeatAt;

    @Column(name = "started_at", nullable = false, updatable = false)
    private LocalDateTime startedAt = LocalDateTime.now();

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.startedAt == null) this.startedAt = now;
        if (this.consentAcceptedAt == null) this.consentAcceptedAt = now;
        if (this.lastHeartbeatAt == null) this.lastHeartbeatAt = now;
        if (this.status == null) this.status = ProctoringSessionStatus.ACTIVE;
        if (this.riskLevel == null) this.riskLevel = RiskLevel.LOW;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getSessionUid() { return sessionUid; }
    public void setSessionUid(String sessionUid) { this.sessionUid = sessionUid; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }
    public ProctoringSessionStatus getStatus() { return status; }
    public void setStatus(ProctoringSessionStatus status) { this.status = status; }
    public LocalDateTime getConsentAcceptedAt() { return consentAcceptedAt; }
    public void setConsentAcceptedAt(LocalDateTime consentAcceptedAt) { this.consentAcceptedAt = consentAcceptedAt; }
    public int getRiskScore() { return riskScore; }
    public void setRiskScore(int riskScore) { this.riskScore = riskScore; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public void setRiskLevel(RiskLevel riskLevel) { this.riskLevel = riskLevel; }
    public int getTabSwitchCount() { return tabSwitchCount; }
    public void setTabSwitchCount(int tabSwitchCount) { this.tabSwitchCount = tabSwitchCount; }
    public int getActiveAlertCount() { return activeAlertCount; }
    public void setActiveAlertCount(int activeAlertCount) { this.activeAlertCount = activeAlertCount; }
    public String getLastThumbnailUrl() { return lastThumbnailUrl; }
    public void setLastThumbnailUrl(String lastThumbnailUrl) { this.lastThumbnailUrl = lastThumbnailUrl; }
    public LocalDateTime getLastHeartbeatAt() { return lastHeartbeatAt; }
    public void setLastHeartbeatAt(LocalDateTime lastHeartbeatAt) { this.lastHeartbeatAt = lastHeartbeatAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
}
