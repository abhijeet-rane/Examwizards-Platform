package com.ExamPort.ExamPort.Entity;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "proctor_actions")
public class ProctorAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "exam_id", nullable = false)
    private Long examId;

    @Column(name = "session_id")
    private Long sessionId;

    @Column(name = "event_id")
    private Long eventId;

    @Column(name = "acted_by_user_id", nullable = false)
    private Long actedByUserId;

    @Column(name = "acted_by_role", nullable = false, length = 20)
    private String actedByRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 32)
    private ProctorActionType actionType;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getExamId() { return examId; }
    public void setExamId(Long examId) { this.examId = examId; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }
    public Long getActedByUserId() { return actedByUserId; }
    public void setActedByUserId(Long actedByUserId) { this.actedByUserId = actedByUserId; }
    public String getActedByRole() { return actedByRole; }
    public void setActedByRole(String actedByRole) { this.actedByRole = actedByRole; }
    public ProctorActionType getActionType() { return actionType; }
    public void setActionType(ProctorActionType actionType) { this.actionType = actionType; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
