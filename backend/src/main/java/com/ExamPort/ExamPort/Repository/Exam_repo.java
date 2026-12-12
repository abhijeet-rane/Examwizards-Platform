package com.ExamPort.ExamPort.Repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.ExamPort.ExamPort.Entity.Exam;


public interface Exam_repo extends JpaRepository<Exam, Long>{
    /**
     * Row count only; does not load Exam -> Question associations (those can trigger mapping/SQL errors).
     */
    @Query(value = "SELECT COUNT(*) FROM exam WHERE course_id = :courseId", nativeQuery = true)
    Long countByCourseNative(@Param("courseId") Long courseId);

    // Find exams by instructor id (via course)
    List<Exam> findByCourse_Instructor_Id(Long instructorId);
    
    // Find exams by course id
    List<Exam> findByCourse_Id(Long courseId);
    
    // Find exams by course id (alternative naming)
    List<Exam> findByCourseId(Long courseId);

    // Batch fetch exams across multiple courses
    List<Exam> findByCourse_IdIn(java.util.Collection<Long> courseIds);

    // Batch count exams per course ID
    @org.springframework.data.jpa.repository.Query("SELECT e.course.id, COUNT(e) FROM Exam e WHERE e.course.id IN :courseIds GROUP BY e.course.id")
    List<Object[]> countGroupedByCourseIds(@org.springframework.data.repository.query.Param("courseIds") java.util.Collection<Long> courseIds);

    // Batch count questions per exam ID without loading Question / ExamOption / correct_options rows
    @Query(value = "SELECT ex_id, COUNT(*) FROM question WHERE ex_id IN (:examIds) GROUP BY ex_id", nativeQuery = true)
    List<Object[]> countQuestionsGroupedByExamIds(@Param("examIds") java.util.Collection<Long> examIds);
}
