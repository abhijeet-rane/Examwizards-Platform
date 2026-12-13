package com.ExamPort.ExamPort.Entity;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "exam_proctoring_config")
public class ExamProctoringConfig {

    @Id
    @Column(name = "exam_id")
    private Long examId;

    @Column(name = "proctoring_enabled", nullable = false)
    private boolean proctoringEnabled = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "proctoring_status", nullable = false, length = 20)
    private ProctoringStatus proctoringStatus = ProctoringStatus.NOT_STARTED;

    @Column(name = "allow_reading_aloud", nullable = false)
    private boolean allowReadingAloud = false;

    @Column(name = "require_face_verification", nullable = false)
    private boolean requireFaceVerification = true;

    @Column(name = "snapshot_interval_sec", nullable = false)
    private int snapshotIntervalSec = 120;

    @Column(name = "started_by_user_id")
    private Long startedByUserId;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    @Column(name = "weights_json", columnDefinition = "TEXT")
    private String weightsJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (this.createdAt == null) this.createdAt = now;
        this.updatedAt = now;
        if (this.proctoringStatus == null) this.proctoringStatus = ProctoringStatus.NOT_STARTED;
        if (this.snapshotIntervalSec <= 0) this.snapshotIntervalSec = 120;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public boolean isProctoringEnabled() { return proctoringEnabled; }
    public void setProctoringEnabled(boolean proctoringEnabled) { this.proctoringEnabled = proctoringEnabled; }
    public ProctoringStatus getProctoringStatus() { return proctoringStatus; }
    public void setProctoringStatus(ProctoringStatus proctoringStatus) { this.proctoringStatus = proctoringStatus; }
    public boolean isAllowReadingAloud() { return allowReadingAloud; }
    public void setAllowReadingAloud(boolean allowReadingAloud) { this.allowReadingAloud = allowReadingAloud; }
    public boolean isRequireFaceVerification() { return requireFaceVerification; }
    public void setRequireFaceVerification(boolean requireFaceVerification) { this.requireFaceVerification = requireFaceVerification; }
    public int getSnapshotIntervalSec() { return snapshotIntervalSec; }
    public void setSnapshotIntervalSec(int snapshotIntervalSec) { this.snapshotIntervalSec = snapshotIntervalSec; }
    public Long getStartedByUserId() { return startedByUserId; }
    public void setStartedByUserId(Long startedByUserId) { this.startedByUserId = startedByUserId; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
    public String getWeightsJson() { return weightsJson; }
    public void setWeightsJson(String weightsJson) { this.weightsJson = weightsJson; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
