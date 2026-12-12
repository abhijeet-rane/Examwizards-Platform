package com.ExamPort.ExamPort.Repository;

import com.ExamPort.ExamPort.Entity.Result;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ResultRepository extends JpaRepository<Result, Long> {
    
    // Find results by user ID
    List<Result> findByUserId(Long userId);
    
    // Find results by exam ID
    List<Result> findByExamExamId(Long examId);

    // Batch fetch results across multiple exam IDs
    List<Result> findByExamExamIdIn(java.util.Collection<Long> examIds);

    // Batch check which exams have at least one submission without loading Result rows
    @Query("SELECT DISTINCT r.examExamId FROM Result r WHERE r.examExamId IN :examIds")
    List<Long> findExamIdsWithResults(@Param("examIds") java.util.Collection<Long> examIds);

    // Find result by user and exam (to check if already attempted)
    Optional<Result> findByUserIdAndExamExamId(Long userId, Long examId);
    
    // Find results by user ID ordered by attempt date
    List<Result> findByUserIdOrderByAttemptDateDesc(Long userId);
    
    // Find results by exam ID ordered by score
    List<Result> findByExamExamIdOrderByScoreDesc(Long examId);
    
    // Count total attempts for an exam
    @Query("SELECT COUNT(r) FROM Result r WHERE r.examExamId = :examId")
    Long countAttemptsByExamId(@Param("examId") Long examId);
    
    // Get average score for an exam
    @Query("SELECT AVG(r.score) FROM Result r WHERE r.examExamId = :examId")
    Double getAverageScoreByExamId(@Param("examId") Long examId);
    
    // Delete all results for a specific user
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.transaction.annotation.Transactional
    @Query("DELETE FROM Result r WHERE r.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
    
    // Count results for a specific user
    long countByUserId(Long userId);

    // Aggregate student rankings in DB to avoid loading full Result entities (including TEXT answer blobs)
    @org.springframework.data.jpa.repository.Query(
            "SELECT r.userId FROM Result r WHERE r.userId IS NOT NULL GROUP BY r.userId ORDER BY AVG(COALESCE(r.score, 0.0)) DESC"
    )
    java.util.List<Long> findUserIdsOrderedByAverageScoreDesc();

    // Lightweight scalar projection for admin analytics (avoids loading TEXT answers/feedback columns)
    @Query("SELECT r.id, r.userId, r.examExamId, r.score, r.passed, r.attemptDate FROM Result r")
    List<Object[]> findAllResultAnalyticsRows();

    // Aggregated exam attempt count and score sum/count for instructor dashboard without loading Result blobs
    @Query("SELECT r.examExamId, COUNT(r), COALESCE(SUM(r.score), 0.0), COUNT(r.score) FROM Result r WHERE r.examExamId IN :examIds GROUP BY r.examExamId")
    List<Object[]> summarizeStatsByExamIds(@Param("examIds") java.util.Collection<Long> examIds);
}