package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.ExamProctoringConfig;
import com.ExamPort.ExamPort.Entity.ProctoringStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ExamProctoringConfigRepository extends JpaRepository<ExamProctoringConfig, Long> {
    List<ExamProctoringConfig> findByExamIdIn(Collection<Long> examIds);
    List<ExamProctoringConfig> findByProctoringEnabledTrue();
    List<ExamProctoringConfig> findByProctoringEnabledTrueAndExamIdIn(Collection<Long> examIds);
    List<ExamProctoringConfig> findByProctoringEnabledTrueAndProctoringStatus(ProctoringStatus status);
}
