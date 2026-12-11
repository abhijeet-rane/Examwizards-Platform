package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Service.EnrollmentService;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import com.ExamPort.ExamPort.Repository.ResultRepository;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.List;
import java.util.ArrayList;

@RestController
@RequestMapping("/api/student")
public class StudentController {
    
    private static final Logger logger = LoggerFactory.getLogger(StudentController.class);
    
    @Autowired
    private EnrollmentService enrollmentService;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private Exam_repo examRepository;
    
    @Autowired
    private ResultRepository resultRepository;

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboardData(Principal principal) {
        if (principal == null) {
            logger.warn("Unauthorized access attempt to student dashboard endpoint");
            return ResponseEntity.status(401).body("Unauthorized");
        }
        
        String username = principal.getName();
        logger.info("Fetching dashboard data for student: {}", username);
        
        try {
            // Get student user
            Optional<User> studentOpt = userRepository.findByUsername(username);
            if (studentOpt.isEmpty()) {
                logger.warn("Student not found: {}", username);
                return ResponseEntity.status(404).body("Student not found");
            }
            
            User student = studentOpt.get();
            
            // Get student enrollments count
            long totalEnrollments = enrollmentService.getEnrollmentsByUsername(username, 
                org.springframework.data.domain.PageRequest.of(0, Integer.MAX_VALUE)).getTotalElements();
            
            // Get upcoming exams for the student
            List<Map<String, Object>> upcomingExams = getUpcomingExamsForStudent(student);
            
            // Get recent results for the student
            List<Map<String, Object>> recentResults = getRecentResultsForStudent(student);
            
            // Calculate deterministic statistics from DB (no random/mock metrics)
            Map<String, Object> stats = calculateStudentStats(student, upcomingExams);
            stats.put("totalCourses", totalEnrollments);

            List<Map<String, Object>> performanceData = getPerformanceData(student);
            
            // Create dashboard response
            Map<String, Object> dashboardData = new HashMap<>();
            dashboardData.put("upcomingExams", upcomingExams);
            dashboardData.put("recentResults", recentResults);
            dashboardData.put("stats", stats);
            dashboardData.put("performanceData", performanceData);
            
            logger.info("Dashboard data retrieved successfully for student: {}", username);
            return ResponseEntity.ok(dashboardData);
            
        } catch (Exception e) {
            logger.error("Error fetching dashboard data for student: {}", username, e);
            Map<String, Object> stats = new HashMap<>();
            stats.put("totalExams", 0);
            stats.put("completedExams", 0);
            stats.put("averageScore", 0.0);
            stats.put("rank", 1);
            stats.put("totalCourses", 0);
            stats.put("completedCourses", 0);

            Map<String, Object> dashboardData = new HashMap<>();
            dashboardData.put("upcomingExams", new ArrayList<>());
            dashboardData.put("recentResults", new ArrayList<>());
            dashboardData.put("stats", stats);
            dashboardData.put("performanceData", new ArrayList<>());
            return ResponseEntity.ok(dashboardData);
        }
    }
    
    private List<Map<String, Object>> getUpcomingExamsForStudent(User student) {
        List<Map<String, Object>> upcomingExams = new ArrayList<>();
        
        try {
            // Get all exams that the student has access to
            List<Exam> allExams = examRepository.findAll();
            
            for (Exam exam : allExams) {
                // Check if student has access to this exam (through course enrollment)
                if (hasAccessToExam(student, exam)) {
                    // Check if student hasn't submitted this exam yet
                    boolean hasSubmitted = resultRepository.findByUserIdAndExamExamId(student.getId(), exam.getExam_id()).isPresent();
                    
                    if (!hasSubmitted) {
                        Map<String, Object> examData = new HashMap<>();
                        examData.put("id", exam.getExam_id());
                        examData.put("exam_id", exam.getExam_id());
                        examData.put("title", exam.getTitle() != null ? exam.getTitle() : "Untitled Exam");
                        examData.put("date", exam.getStartDate() != null ? exam.getStartDate() : "TBD");
                        examData.put("time", exam.getStartTime() != null ? exam.getStartTime() : "TBD");
                        examData.put("duration", exam.getDuration());
                        examData.put("instructor", exam.getCourse() != null && exam.getCourse().getInstructor() != null ? 
                                   exam.getCourse().getInstructor().getFullName() : "Unknown");
                        examData.put("totalMarks", exam.getTotalMarks());
                        examData.put("courseName", exam.getCourse() != null ? exam.getCourse().getName() : "Unknown Course");
                        examData.put("canAttempt", exam.isIsactive());
                        examData.put("statusMessage", exam.isIsactive() ? "Ready to attempt" : "Not yet available");
                        
                        upcomingExams.add(examData);
                    }
                }
            }
            
            logger.info("Found {} upcoming exams for student: {}", upcomingExams.size(), student.getUsername());
            
        } catch (Exception e) {
            logger.error("Error fetching upcoming exams for student: {}", student.getUsername(), e);
        }
        
        return upcomingExams;
    }
    
    private List<Map<String, Object>> getRecentResultsForStudent(User student) {
        List<Map<String, Object>> recentResults = new ArrayList<>();
        
        try {
            // Get recent results for the student
            List<Result> results = resultRepository.findByUserIdOrderByAttemptDateDesc(student.getId());
            
            // Limit to recent 5 results
            int limit = Math.min(5, results.size());
            for (int i = 0; i < limit; i++) {
                Result result = results.get(i);
                
                // Get exam details
                Optional<Exam> examOpt = examRepository.findById(result.getExamExamId());
                if (examOpt.isPresent()) {
                    Exam exam = examOpt.get();
                    
                    Map<String, Object> resultData = new HashMap<>();
                    resultData.put("id", result.getId());
                    resultData.put("title", exam.getTitle() != null ? exam.getTitle() : "Untitled Exam");
                    resultData.put("score", result.getScore());
                    resultData.put("totalMarks", exam.getTotalMarks());
                    resultData.put("date", result.getAttemptDate() != null ? result.getAttemptDate().toString() : "Unknown");
                    resultData.put("grade", calculateGrade(result.getScore(), exam.getTotalMarks()));
                    
                    recentResults.add(resultData);
                }
            }
            
            logger.info("Found {} recent results for student: {}", recentResults.size(), student.getUsername());
            
        } catch (Exception e) {
            logger.error("Error fetching recent results for student: {}", student.getUsername(), e);
        }
        
        return recentResults;
    }
    
    private Map<String, Object> calculateStudentStats(User student, List<Map<String, Object>> upcomingExams) {
        Map<String, Object> stats = new HashMap<>();

        try {
            List<Result> allResults = resultRepository.findByUserId(student.getId());

            int totalExams = allResults.size() + upcomingExams.size();
            int completedExams = allResults.size();

            double averageScore = 0.0;
            if (!allResults.isEmpty()) {
                double totalScore = allResults.stream()
                        .mapToDouble(r -> r.getScore() != null ? r.getScore() : 0.0)
                        .sum();
                averageScore = totalScore / allResults.size();
            }

            // Real rank computed from user average scores across submitted results (0 if unranked)
            int rank = computeStudentRank(student.getId());

            // Count enrolled courses where all associated exams have been submitted
            long completedCourses = 0;
            List<com.ExamPort.ExamPort.Entity.Enrollment> enrollments = enrollmentService.getEnrollmentsByStudent(student.getId());
            java.util.Set<Long> attemptedExamIds = allResults.stream()
                    .map(Result::getExamExamId)
                    .collect(java.util.stream.Collectors.toSet());
            for (com.ExamPort.ExamPort.Entity.Enrollment enrollment : enrollments) {
                if (enrollment.getStatus() != com.ExamPort.ExamPort.Entity.EnrollmentStatus.ENROLLED || enrollment.getCourse() == null) {
                    continue;
                }
                List<Exam> courseExams = examRepository.findByCourse_Id(enrollment.getCourse().getId());
                if (!courseExams.isEmpty() && courseExams.stream().allMatch(e -> attemptedExamIds.contains(e.getExam_id()))) {
                    completedCourses++;
                }
            }

            stats.put("totalExams", totalExams);
            stats.put("completedExams", completedExams);
            stats.put("averageScore", Math.round(averageScore * 100.0) / 100.0);
            stats.put("rank", rank);
            stats.put("completedCourses", completedCourses);

            logger.info("Calculated stats for student {}: {} total exams, {} completed, avg score: {}, rank: {}",
                       student.getUsername(), totalExams, completedExams, averageScore, rank);
        } catch (Exception e) {
            logger.error("Error calculating stats for student: {}", student.getUsername(), e);
            stats.put("totalExams", 0);
            stats.put("completedExams", 0);
            stats.put("averageScore", 0.0);
            stats.put("rank", 0);
            stats.put("completedCourses", 0);
        }

        return stats;
    }

    private int computeStudentRank(Long studentId) {
        List<Result> all = resultRepository.findAll();
        if (all.isEmpty()) {
            return 0;
        }
        List<Map.Entry<Long, Double>> ranked = all.stream()
                .filter(r -> r.getUserId() != null)
                .collect(java.util.stream.Collectors.groupingBy(
                        Result::getUserId,
                        java.util.stream.Collectors.averagingDouble(r -> r.getScore() != null ? r.getScore() : 0.0)
                ))
                .entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .collect(java.util.stream.Collectors.toList());

        for (int i = 0; i < ranked.size(); i++) {
            if (ranked.get(i).getKey().equals(studentId)) {
                return i + 1;
            }
        }
        return 0;
    }

    private List<Map<String, Object>> getPerformanceData(User student) {
        List<Result> userResults = resultRepository.findByUserId(student.getId());
        if (userResults.isEmpty()) {
            return new ArrayList<>();
        }

        Map<String, List<Double>> scoresByCourse = new java.util.LinkedHashMap<>();
        for (Result result : userResults) {
            if (result.getExamExamId() == null) continue;
            Optional<Exam> examOpt = examRepository.findById(result.getExamExamId());
            if (examOpt.isEmpty()) continue;
            Exam exam = examOpt.get();
            String subject = exam.getCourse() != null ? exam.getCourse().getName() : exam.getTitle();
            double pct = exam.getTotalMarks() > 0 && result.getScore() != null
                    ? Math.round((result.getScore() / exam.getTotalMarks()) * 100.0)
                    : (result.getScore() != null ? result.getScore() : 0.0);
            scoresByCourse.computeIfAbsent(subject, k -> new ArrayList<>()).add(pct);
        }

        List<Map<String, Object>> performanceData = new ArrayList<>();
        for (Map.Entry<String, List<Double>> entry : scoresByCourse.entrySet()) {
            double avg = entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
            Map<String, Object> subjectData = new HashMap<>();
            subjectData.put("subject", entry.getKey());
            subjectData.put("score", Math.round(avg));
            performanceData.add(subjectData);
        }
        return performanceData;
    }

    private boolean hasAccessToExam(User student, Exam exam) {
        if (exam.getCourse() == null) {
            return false;
        }
        if (exam.getCourse().getVisibility() == com.ExamPort.ExamPort.Entity.CourseVisibility.PRIVATE) {
            return exam.getCourse().getAllowedEmails() != null
                    && exam.getCourse().getAllowedEmails().contains(student.getEmail());
        }
        return enrollmentService.isStudentEnrolledInCourse(student.getId(), exam.getCourse().getId());
    }
    
    private String calculateGrade(double score, int totalMarks) {
        if (totalMarks == 0) return "N/A";
        
        double percentage = (score / totalMarks) * 100;
        
        if (percentage >= 90) return "A+";
        else if (percentage >= 80) return "A";
        else if (percentage >= 70) return "B+";
        else if (percentage >= 60) return "B";
        else if (percentage >= 50) return "C";
        else return "F";
    }
}