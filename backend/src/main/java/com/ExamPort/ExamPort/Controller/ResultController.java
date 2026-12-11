package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Entity.CourseVisibility;
import com.ExamPort.ExamPort.Entity.Result;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Repository.EnrollmentRepository;
import com.ExamPort.ExamPort.Repository.ResultRepository;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/results")
public class ResultController {
    
    private static final Logger logger = LoggerFactory.getLogger(ResultController.class);
    
    @Autowired
    private ResultRepository resultRepository;
    
    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private Exam_repo examRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;
    
    // Get results for the authenticated user
    @GetMapping("/me")
    public ResponseEntity<?> getMyResults(Principal principal) {
        if (principal == null) {
            logger.warn("Unauthorized access attempt to /me endpoint");
            return ResponseEntity.status(401).body("Unauthorized");
        }
        
        String username = principal.getName();
        logger.info("Fetching results for user: {}", username);
        
        try {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user == null) {
                logger.warn("User not found: {}", username);
                return ResponseEntity.status(404).body("User not found");
            }
            
            List<Result> results = resultRepository.findByUserIdOrderByAttemptDateDesc(user.getId());
            logger.info("Found {} results for user: {}", results.size(), username);
            
            List<Map<String, Object>> enhancedResults = results.stream()
                .map(this::enhanceResultData)
                .collect(Collectors.toList());
            
            return ResponseEntity.ok(enhancedResults);
            
        } catch (Exception e) {
            logger.error("Error fetching results for user: {}", username, e);
            return ResponseEntity.ok(List.of());
        }
    }
    
    // Alias endpoint for my-results (for compatibility)
    @GetMapping("/my-results")
    public ResponseEntity<?> getMyResultsAlias(Principal principal) {
        return getMyResults(principal);
    }
    
    // Get results for a specific exam (instructor only)
    @GetMapping("/exam/{examId}")
    public ResponseEntity<?> getExamResults(@PathVariable Long examId, Principal principal) {
        if (principal == null) {
            logger.warn("Unauthorized access attempt to exam results endpoint");
            return ResponseEntity.status(401).body("Unauthorized");
        }
        
        String username = principal.getName();
        logger.info("Fetching results for exam: {} by user: {}", examId, username);
        
        try {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user == null) {
                return ResponseEntity.status(404).body("User not found");
            }
            String role = user.getRole() != null ? user.getRole().replace("ROLE_", "").toLowerCase() : "";
            if (!"instructor".equals(role) && !"admin".equals(role)) {
                logger.warn("Forbidden exam results access by user: {} with role: {}", username, user.getRole());
                return ResponseEntity.status(403).body("Forbidden: Instructor or Admin role required");
            }
            if ("instructor".equals(role)) {
                Exam exam = examRepository.findById(examId).orElse(null);
                if (exam == null) {
                    return ResponseEntity.status(404).body("Exam not found");
                }
                if (exam.getCourse() != null && exam.getCourse().getInstructor() != null
                        && !exam.getCourse().getInstructor().getId().equals(user.getId())) {
                    logger.warn("Instructor {} attempted to access results for unowned exam {}", username, examId);
                    return ResponseEntity.status(403).body("Forbidden: You do not own this exam's course");
                }
            }

            List<Result> results = resultRepository.findByExamExamIdOrderByScoreDesc(examId);
            logger.info("Found {} results for exam: {}", results.size(), examId);
            
            List<Map<String, Object>> enhancedResults = results.stream()
                .map(this::enhanceResultData)
                .collect(Collectors.toList());
            
            return ResponseEntity.ok(enhancedResults);
            
        } catch (Exception e) {
            logger.error("Error fetching results for exam: {}", examId, e);
            return ResponseEntity.internalServerError().body("Error fetching exam results");
        }
    }
    
    // Get specific result by ID
    @GetMapping("/{id}")
    public ResponseEntity<?> getResultById(@PathVariable Long id, Principal principal) {
        if (principal == null) {
            logger.warn("Unauthorized access attempt to result endpoint");
            return ResponseEntity.status(401).body("Unauthorized");
        }
        
        String username = principal.getName();
        logger.info("Fetching result: {} for user: {}", id, username);
        
        try {
            Result result = resultRepository.findById(id).orElse(null);
            if (result == null) {
                logger.warn("Result not found: {}", id);
                return ResponseEntity.status(404).body("Result not found");
            }
            
            // Check if user owns this result, is the course's instructor, or is admin
            User user = userRepository.findByUsername(username).orElse(null);
            String role = user != null && user.getRole() != null ? user.getRole().replace("ROLE_", "").toLowerCase() : "";
            if (user == null || (!result.getUserId().equals(user.getId()) && !"instructor".equals(role) && !"admin".equals(role))) {
                logger.warn("Unauthorized access to result: {} by user: {}", id, username);
                return ResponseEntity.status(403).body("Unauthorized");
            }
            if ("instructor".equals(role) && !result.getUserId().equals(user.getId())) {
                Exam exam = result.getExamExamId() != null ? examRepository.findById(result.getExamExamId()).orElse(null) : null;
                if (exam != null && exam.getCourse() != null && exam.getCourse().getInstructor() != null
                        && !exam.getCourse().getInstructor().getId().equals(user.getId())) {
                    logger.warn("Instructor {} attempted to access result {} for unowned exam", username, id);
                    return ResponseEntity.status(403).body("Forbidden: You do not own this exam's course");
                }
            }
            
            Map<String, Object> enhancedResult = enhanceResultData(result);
            return ResponseEntity.ok(enhancedResult);
            
        } catch (Exception e) {
            logger.error("Error fetching result: {}", id, e);
            return ResponseEntity.internalServerError().body("Error fetching result");
        }
    }

    /**
     * Sanitized leaderboard endpoint accessible to admins, owning instructors,
     * and authorized students (without leaking student emails or submitted answers).
     */
    @GetMapping("/leaderboard/{examId}")
    public ResponseEntity<?> getExamLeaderboard(@PathVariable Long examId, Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(401).body("Unauthorized");
        }

        String username = principal.getName();
        try {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user == null) {
                return ResponseEntity.status(404).body("User not found");
            }

            Exam exam = examRepository.findById(examId).orElse(null);
            if (exam == null) {
                return ResponseEntity.status(404).body("Exam not found");
            }

            String role = user.getRole() != null ? user.getRole().replace("ROLE_", "").toLowerCase() : "";
            boolean authorized = false;
            if ("admin".equals(role)) {
                authorized = true;
            } else if ("instructor".equals(role)) {
                authorized = exam.getCourse() == null
                        || exam.getCourse().getInstructor() == null
                        || exam.getCourse().getInstructor().getId().equals(user.getId());
            } else {
                boolean hasAttempted = resultRepository.findByUserIdAndExamExamId(user.getId(), examId).isPresent();
                if (hasAttempted || exam.getCourse() == null) {
                    authorized = true;
                } else if (exam.getCourse().getVisibility() == CourseVisibility.PUBLIC) {
                    authorized = enrollmentRepository.isUserEnrolledInCourse(user.getUsername(), exam.getCourse().getId());
                } else if (exam.getCourse().getAllowedEmails() != null && user.getEmail() != null) {
                    authorized = exam.getCourse().getAllowedEmails().contains(user.getEmail());
                }
            }

            if (!authorized) {
                logger.warn("Forbidden leaderboard access to exam {} by user {}", examId, username);
                return ResponseEntity.status(403).body("Forbidden: You do not have access to this exam leaderboard");
            }

            List<Result> results = resultRepository.findByExamExamIdOrderByScoreDesc(examId);
            results.sort((a, b) -> {
                double scoreA = a.getScore() != null ? a.getScore() : 0.0;
                double scoreB = b.getScore() != null ? b.getScore() : 0.0;
                int cmp = Double.compare(scoreB, scoreA);
                if (cmp != 0) return cmp;
                int timeA = a.getTimeTaken() != null ? a.getTimeTaken() : Integer.MAX_VALUE;
                int timeB = b.getTimeTaken() != null ? b.getTimeTaken() : Integer.MAX_VALUE;
                return Integer.compare(timeA, timeB);
            });

            List<Map<String, Object>> leaderboard = new java.util.ArrayList<>();
            for (int i = 0; i < results.size(); i++) {
                Result r = results.get(i);
                Map<String, Object> row = enhanceLeaderboardEntry(r, exam, i + 1);
                leaderboard.add(row);
            }

            return ResponseEntity.ok(leaderboard);
        } catch (Exception e) {
            logger.error("Error fetching leaderboard for exam: {}", examId, e);
            return ResponseEntity.internalServerError().body("Error fetching leaderboard");
        }
    }

    private Map<String, Object> enhanceLeaderboardEntry(Result result, Exam exam, int rank) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("id", result.getId());
        entry.put("rank", rank);
        entry.put("score", result.getScore());
        entry.put("passed", result.getPassed());
        entry.put("timeTaken", result.getTimeTaken());
        entry.put("attemptDate", result.getAttemptDate());

        Map<String, Object> examInfo = new HashMap<>();
        examInfo.put("id", exam.getExam_id());
        examInfo.put("title", exam.getTitle());
        examInfo.put("totalMarks", exam.getTotalMarks());
        examInfo.put("duration", exam.getDuration());
        if (exam.getCourse() != null) {
            Map<String, Object> courseInfo = new HashMap<>();
            courseInfo.put("id", exam.getCourse().getId());
            courseInfo.put("name", exam.getCourse().getName());
            examInfo.put("course", courseInfo);
        }
        entry.put("exam", examInfo);

        if (exam.getTotalMarks() > 0 && result.getScore() != null) {
            double percentage = (result.getScore() / exam.getTotalMarks()) * 100.0;
            entry.put("percentage", Math.round(percentage * 100.0) / 100.0);
            entry.put("grade", calculateGrade(percentage));
        } else {
            entry.put("percentage", 0.0);
            entry.put("grade", "N/A");
        }

        if (result.getUserId() != null) {
            User participant = userRepository.findById(result.getUserId()).orElse(null);
            if (participant != null) {
                Map<String, Object> userInfo = new HashMap<>();
                userInfo.put("id", participant.getId());
                userInfo.put("username", participant.getUsername());
                userInfo.put("fullName", participant.getFullName() != null
                        ? participant.getFullName() : participant.getUsername());
                entry.put("user", userInfo);
            }
        }

        if (result.getTimeTaken() != null) {
            int minutes = result.getTimeTaken() / 60;
            int seconds = result.getTimeTaken() % 60;
            entry.put("timeTakenFormatted", String.format("%d:%02d", minutes, seconds));
        }

        if (result.getAttemptDate() != null) {
            entry.put("date", result.getAttemptDate().toString());
        }

        return entry;
    }
    
    private Map<String, Object> enhanceResultData(Result result) {
        Map<String, Object> resultData = new HashMap<>();
        
        // Basic result info
        resultData.put("id", result.getId());
        resultData.put("score", result.getScore());
        resultData.put("passed", result.getPassed());
        resultData.put("timeTaken", result.getTimeTaken());
        resultData.put("attemptDate", result.getAttemptDate());
        resultData.put("feedback", result.getFeedback());
        resultData.put("userRank", result.getUserRank());
        resultData.put("answers", result.getAnswers());
        
        // Get exam information
        try {
            Exam exam = examRepository.findById(result.getExamExamId()).orElse(null);
            if (exam != null) {
                Map<String, Object> examInfo = new HashMap<>();
                examInfo.put("id", exam.getExam_id());
                examInfo.put("title", exam.getTitle());
                examInfo.put("description", exam.getDescription());
                examInfo.put("totalMarks", exam.getTotalMarks());
                examInfo.put("duration", exam.getDuration());
                
                // Add course information if available
                if (exam.getCourse() != null) {
                    Map<String, Object> courseInfo = new HashMap<>();
                    courseInfo.put("id", exam.getCourse().getId());
                    courseInfo.put("name", exam.getCourse().getName());
                    examInfo.put("course", courseInfo);
                }
                
                resultData.put("exam", examInfo);
                
                // Calculate percentage
                if (exam.getTotalMarks() > 0) {
                    double percentage = (result.getScore() / exam.getTotalMarks()) * 100;
                    resultData.put("percentage", Math.round(percentage * 100.0) / 100.0);
                    
                    // Calculate grade
                    String grade = calculateGrade(percentage);
                    resultData.put("grade", grade);
                }
            }
        } catch (Exception e) {
            logger.warn("Error fetching exam info for result: {}", result.getId(), e);
        }
        
        // Get user information
        try {
            User user = userRepository.findById(result.getUserId()).orElse(null);
            if (user != null) {
                Map<String, Object> userInfo = new HashMap<>();
                userInfo.put("id", user.getId());
                userInfo.put("username", user.getUsername());
                userInfo.put("fullName", user.getFullName());
                userInfo.put("email", user.getEmail());
                resultData.put("user", userInfo);
            }
        } catch (Exception e) {
            logger.warn("Error fetching user info for result: {}", result.getId(), e);
        }
        
        // Format time taken
        if (result.getTimeTaken() != null) {
            int minutes = result.getTimeTaken() / 60;
            int seconds = result.getTimeTaken() % 60;
            resultData.put("timeTakenFormatted", String.format("%d:%02d", minutes, seconds));
        }
        
        // Format attempt date
        if (result.getAttemptDate() != null) {
            resultData.put("date", result.getAttemptDate().toString());
        }
        
        return resultData;
    }
    
    private String calculateGrade(double percentage) {
        if (percentage >= 90) return "A+";
        else if (percentage >= 80) return "A";
        else if (percentage >= 70) return "B+";
        else if (percentage >= 60) return "B";
        else if (percentage >= 50) return "C";
        else return "F";
    }
}