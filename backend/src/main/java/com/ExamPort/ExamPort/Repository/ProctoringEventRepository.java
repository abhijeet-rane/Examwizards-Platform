package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.ProctoringEvent;
import com.ExamPort.ExamPort.Entity.ProctoringReviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProctoringEventRepository extends JpaRepository<ProctoringEvent, Long> {
    Optional<ProctoringEvent> findByEventUid(String eventUid);
    List<ProctoringEvent> findBySessionIdOrderByOccurredAtDesc(Long sessionId);
    List<ProctoringEvent> findBySessionIdAndReviewStatusNotOrderByOccurredAtAsc(Long sessionId, ProctoringReviewStatus excludedStatus);
    List<ProctoringEvent> findBySessionIdInOrderByOccurredAtDesc(Collection<Long> sessionIds);
    void deleteBySessionIdIn(Collection<Long> sessionIds);
}
