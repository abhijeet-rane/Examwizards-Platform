package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.AppealStatus;
import com.ExamPort.ExamPort.Entity.ProctorAppeal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProctorAppealRepository extends JpaRepository<ProctorAppeal, Long> {
    Optional<ProctorAppeal> findBySessionId(Long sessionId);
    List<ProctorAppeal> findByExamIdOrderByCreatedAtDesc(Long examId);
    List<ProctorAppeal> findByExamIdAndStatusOrderByCreatedAtDesc(Long examId, AppealStatus status);
    List<ProctorAppeal> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    void deleteByExamId(Long examId);
}
