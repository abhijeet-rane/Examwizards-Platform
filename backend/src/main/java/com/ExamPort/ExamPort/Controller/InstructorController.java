package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Service.EnrollmentService;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import com.ExamPort.ExamPort.Repository.ResultRepository;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.Result;
import com.ExamPort.ExamPort.Entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/instructor")
public class InstructorController {
    
    private static final Logger logger = LoggerFactory.getLogger(InstructorController.class);
    
    @Autowired
    private EnrollmentService enrollmentService;
    
    @Autowired
    private Exam_repo examRepository;

    @Autowired
    private ResultRepository resultRepository;
    
    @Autowired
    private UserRepository userRepository;

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboardData(Principal principal) {
        if (principal == null) {
            logger.warn("Unauthorized access attempt to instructor dashboard endpoint");
            return ResponseEntity.status(401).body("Unauthorized");
        }
        
        String username = principal.getName();
        logger.info("Fetching dashboard data for instructor: {}", username);
        
        try {
            Optional<User> instructorOpt = userRepository.findByUsername(username);
            if (instructorOpt.isEmpty()) {
                logger.warn("Instructor not found: {}", username);
                return ResponseEntity.status(404).body("Instructor not found");
            }
            
            User instructor = instructorOpt.get();
            Map<String, Object> enrollmentStats = enrollmentService.getInstructorStats(username);
            long totalEnrollments = enrollmentStats.get("totalEnrollments") instanceof Number
                    ? ((Number) enrollmentStats.get("totalEnrollments")).longValue() : 0L;

            List<Exam> instructorExams = examRepository.findByCourse_Instructor_Id(instructor.getId());
            List<Long> examIds = new ArrayList<>(instructorExams.size());
            for (Exam exam : instructorExams) {
                examIds.add(exam.getExam_id());
            }

            Map<Long, Integer> attemptsByExamId = new HashMap<>();
            long totalAttempts = 0;
            double totalScoreSum = 0.0;
            long totalScoredCount = 0;
            if (!examIds.isEmpty()) {
                for (Object[] row : resultRepository.summarizeStatsByExamIds(examIds)) {
                    Long exId = row[0] instanceof Number ? ((Number) row[0]).longValue() : null;
                    long count = row[1] instanceof Number ? ((Number) row[1]).longValue() : 0L;
                    double sum = row[2] instanceof Number ? ((Number) row[2]).doubleValue() : 0.0;
                    long scored = row[3] instanceof Number ? ((Number) row[3]).longValue() : 0L;
                    if (exId != null) {
                        attemptsByExamId.put(exId, (int) count);
                    }
                    totalAttempts += count;
                    totalScoreSum += sum;
                    totalScoredCount += scored;
                }
            }

            List<Map<String, Object>> myExamsSummary = new ArrayList<>(instructorExams.size());
            for (Exam exam : instructorExams) {
                Map<String, Object> examSummary = new HashMap<>();
                examSummary.put("exam_id", exam.getExam_id());
                examSummary.put("title", exam.getTitle());
                examSummary.put("totalMarks", exam.getTotalMarks());
                examSummary.put("attempts", attemptsByExamId.getOrDefault(exam.getExam_id(), 0));
                examSummary.put("courseName", exam.getCourse() != null ? exam.getCourse().getName() : "");
                myExamsSummary.add(examSummary);
            }

            double averageScore = totalScoredCount > 0 ? totalScoreSum / totalScoredCount : 0.0;

            long expectedTotalAttempts = totalEnrollments * instructorExams.size();
            double completionRate = expectedTotalAttempts > 0
                    ? Math.min(100.0, Math.round((totalAttempts * 10000.0) / expectedTotalAttempts) / 100.0)
                    : 0.0;
            
            Map<String, Object> stats = new HashMap<>();
            stats.put("totalCourses", enrollmentStats.get("totalCourses"));
            stats.put("totalEnrollments", totalEnrollments);
            stats.put("totalRevenue", enrollmentStats.get("totalRevenue"));
            stats.put("totalExams", instructorExams.size());
            stats.put("totalStudents", totalEnrollments);
            stats.put("averageScore", Math.round(averageScore * 100.0) / 100.0);
            stats.put("completionRate", completionRate);
            
            Map<String, Object> dashboardData = new HashMap<>();
            dashboardData.put("stats", stats);
            dashboardData.put("myExams", myExamsSummary);
            
            logger.info("Dashboard data retrieved successfully for instructor: {} - Courses: {}, Exams: {}, Enrollments: {}",
                       username, stats.get("totalCourses"), instructorExams.size(), totalEnrollments);
            return ResponseEntity.ok(dashboardData);
            
        } catch (Exception e) {
            logger.error("Error fetching dashboard data for instructor: {}", username, e);
            return ResponseEntity.status(500).body(Map.of("error", "Failed to load instructor dashboard data"));
        }
    }
}