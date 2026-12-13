package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.ProctorAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProctorActionRepository extends JpaRepository<ProctorAction, Long> {
    List<ProctorAction> findBySessionIdOrderByCreatedAtDesc(Long sessionId);
    List<ProctorAction> findByExamIdOrderByCreatedAtDesc(Long examId);
    void deleteByExamId(Long examId);
}
