package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.ProctoringSession;
import com.ExamPort.ExamPort.Entity.ProctoringSessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProctoringSessionRepository extends JpaRepository<ProctoringSession, Long> {
    Optional<ProctoringSession> findBySessionUid(String sessionUid);
    Optional<ProctoringSession> findByExamIdAndStudentId(Long examId, Long studentId);
    List<ProctoringSession> findByExamIdOrderByRiskScoreDescStartedAtDesc(Long examId);
    List<ProctoringSession> findByStudentIdOrderByStartedAtDesc(Long studentId);
    long countByExamIdAndStatus(Long examId, ProctoringSessionStatus status);
    void deleteByExamId(Long examId);
    void deleteByStudentId(Long studentId);

    @Query("SELECT s.examId, COUNT(s), SUM(CASE WHEN s.riskLevel = com.ExamPort.ExamPort.Entity.RiskLevel.HIGH THEN 1 ELSE 0 END), SUM(CASE WHEN s.status = com.ExamPort.ExamPort.Entity.ProctoringSessionStatus.ACTIVE THEN 1 ELSE 0 END) FROM ProctoringSession s WHERE s.examId IN :examIds GROUP BY s.examId")
    List<Object[]> summarizeByExamIds(@Param("examIds") Collection<Long> examIds);
}
