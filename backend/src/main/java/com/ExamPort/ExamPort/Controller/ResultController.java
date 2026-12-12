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

    @Autowired(required = false)
    private com.ExamPort.ExamPort.Repository.CourseRepository courseRepository;
    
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

            Map<Long, Exam> examsById = preloadExamsById(results);
            Map<Long, User> usersById = Map.of(user.getId(), user);

            List<Map<String, Object>> enhancedResults = results.stream()
                .map(r -> enhanceResultData(r, examsById, usersById, false))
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
            Exam preloadedExam;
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
                preloadedExam = exam;
            } else {
                preloadedExam = examRepository.findById(examId).orElse(null);
            }

            List<Result> results = resultRepository.findByExamExamIdOrderByScoreDesc(examId);
            logger.info("Found {} results for exam: {}", results.size(), examId);

            Map<Long, Exam> examsById = preloadedExam != null ? Map.of(examId, preloadedExam) : Map.of();
            Map<Long, User> usersById = preloadUsersById(results);

            List<Map<String, Object>> enhancedResults = results.stream()
                .map(r -> enhanceResultData(r, examsById, usersById, false))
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
     * Single lightweight endpoint returning current user summary, courses, and authorized exams
     * with a precomputed hasSubmissions flag so the Leaderboard page avoids N+1 exam polling.
     */
    @GetMapping("/leaderboard/options")
    public ResponseEntity<?> getLeaderboardExamOptions(Principal principal) {
        if (principal == null) {
            return ResponseEntity.status(401).body("Unauthorized");
        }

        String username = principal.getName();
        try {
            User user = userRepository.findByUsername(username).orElse(null);
            if (user == null) {
                return ResponseEntity.status(404).body("User not found");
            }

            String role = user.getRole() != null
                    ? user.getRole().replace("ROLE_", "").trim().toLowerCase()
                    : "";

            Map<Long, Exam> examMap = new java.util.LinkedHashMap<>();
            Map<Long, com.ExamPort.ExamPort.Entity.Course> courseMap = new java.util.LinkedHashMap<>();

            if ("admin".equals(role)) {
                for (Exam exam : examRepository.findAll()) {
                    if (exam != null) {
                        examMap.put(exam.getExam_id(), exam);
                        addCourseToMap(courseMap, exam.getCourse());
                    }
                }
                if (courseRepository != null) {
                    for (com.ExamPort.ExamPort.Entity.Course course : courseRepository.findAll()) {
                        addCourseToMap(courseMap, course);
                    }
                }
            } else if ("instructor".equals(role)) {
                for (Exam exam : examRepository.findByCourse_Instructor_Id(user.getId())) {
                    if (exam != null) {
                        examMap.put(exam.getExam_id(), exam);
                        addCourseToMap(courseMap, exam.getCourse());
                    }
                }
                if (courseRepository != null) {
                    for (com.ExamPort.ExamPort.Entity.Course course : courseRepository.findByInstructorId(user.getId())) {
                        addCourseToMap(courseMap, course);
                    }
                }
            } else {
                java.util.Set<Long> studentCourseIds = new java.util.LinkedHashSet<>();
                for (com.ExamPort.ExamPort.Entity.Enrollment enrollment : enrollmentRepository.findByStudent_Id(user.getId())) {
                    if (enrollment != null
                            && enrollment.getStatus() == com.ExamPort.ExamPort.Entity.EnrollmentStatus.ENROLLED
                            && enrollment.getCourse() != null
                            && enrollment.getCourse().getId() != null) {
                        studentCourseIds.add(enrollment.getCourse().getId());
                        addCourseToMap(courseMap, enrollment.getCourse());
                    }
                }
                if (courseRepository != null && user.getEmail() != null) {
                    for (com.ExamPort.ExamPort.Entity.Course privateCourse : courseRepository.findByVisibility(CourseVisibility.PRIVATE)) {
                        if (privateCourse != null
                                && privateCourse.getId() != null
                                && privateCourse.getAllowedEmails() != null
                                && privateCourse.getAllowedEmails().contains(user.getEmail())) {
                            studentCourseIds.add(privateCourse.getId());
                            addCourseToMap(courseMap, privateCourse);
                        }
                    }
                }
                if (!studentCourseIds.isEmpty()) {
                    for (Exam exam : examRepository.findByCourse_IdIn(studentCourseIds)) {
                        if (exam != null) {
                            examMap.put(exam.getExam_id(), exam);
                            addCourseToMap(courseMap, exam.getCourse());
                        }
                    }
                }
                java.util.Set<Long> missingAttemptedExamIds = new java.util.LinkedHashSet<>();
                for (Result r : resultRepository.findByUserId(user.getId())) {
                    if (r != null && r.getExamExamId() != null && !examMap.containsKey(r.getExamExamId())) {
                        missingAttemptedExamIds.add(r.getExamExamId());
                    }
                }
                if (!missingAttemptedExamIds.isEmpty()) {
                    for (Exam exam : examRepository.findAllById(missingAttemptedExamIds)) {
                        if (exam != null) {
                            examMap.put(exam.getExam_id(), exam);
                            addCourseToMap(courseMap, exam.getCourse());
                        }
                    }
                }
            }

            java.util.Set<Long> examIdsWithResults = new java.util.HashSet<>();
            if (!examMap.isEmpty()) {
                List<Long> matchedExamIds = resultRepository.findExamIdsWithResults(examMap.keySet());
                if (matchedExamIds != null) {
                    examIdsWithResults.addAll(matchedExamIds);
                }
            }

            Map<String, Object> currentUserDto = new java.util.LinkedHashMap<>();
            currentUserDto.put("id", user.getId());
            currentUserDto.put("username", user.getUsername());
            currentUserDto.put("email", user.getEmail());
            currentUserDto.put("role", user.getRole());
            currentUserDto.put("fullName", user.getFullName());

            List<Map<String, Object>> courseDtos = new java.util.ArrayList<>(courseMap.size());
            for (com.ExamPort.ExamPort.Entity.Course course : courseMap.values()) {
                Map<String, Object> cDto = new java.util.LinkedHashMap<>();
                cDto.put("id", course.getId());
                cDto.put("name", course.getName());
                cDto.put("title", course.getName());
                Object feeVal = course.getPrice() != null ? course.getPrice() : java.math.BigDecimal.ZERO;
                cDto.put("fee", feeVal);
                cDto.put("price", feeVal);
                cDto.put("enrollmentCount", 0);
                courseDtos.add(cDto);
            }

            List<Map<String, Object>> examDtos = new java.util.ArrayList<>(examMap.size());
            for (Exam exam : examMap.values()) {
                Map<String, Object> eDto = new java.util.LinkedHashMap<>();
                long id = exam.getExam_id();
                eDto.put("id", id);
                eDto.put("exam_id", id);
                eDto.put("title", exam.getTitle() != null ? exam.getTitle() : "Untitled Exam");
                eDto.put("endDate", exam.getEndDate() != null ? exam.getEndDate() : "");
                eDto.put("endTime", exam.getEndTime() != null ? exam.getEndTime() : "");
                eDto.put("totalMarks", exam.getTotalMarks());
                eDto.put("duration", exam.getDuration());
                eDto.put("hasSubmissions", examIdsWithResults.contains(id));

                com.ExamPort.ExamPort.Entity.Course course = exam.getCourse();
                if (course != null) {
                    eDto.put("courseId", course.getId());
                    eDto.put("courseTitle", course.getName());
                    eDto.put("courseName", course.getName());
                    eDto.put("courseFee", course.getPrice() != null ? course.getPrice() : java.math.BigDecimal.ZERO);
                } else {
                    eDto.put("courseId", null);
                    eDto.put("courseTitle", null);
                    eDto.put("courseName", null);
                    eDto.put("courseFee", java.math.BigDecimal.ZERO);
                }
                examDtos.add(eDto);
            }

            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("currentUser", currentUserDto);
            payload.put("courses", courseDtos);
            payload.put("exams", examDtos);
            return ResponseEntity.ok(payload);
        } catch (Exception e) {
            logger.error("Error fetching leaderboard options for user: {}", username, e);
            return ResponseEntity.internalServerError().body("Error fetching leaderboard options");
        }
    }

    private void addCourseToMap(
            Map<Long, com.ExamPort.ExamPort.Entity.Course> courseMap,
            com.ExamPort.ExamPort.Entity.Course course) {
        if (course != null && course.getId() != null) {
            courseMap.putIfAbsent(course.getId(), course);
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

            Map<Long, User> participantsById = preloadUsersById(results);

            List<Map<String, Object>> leaderboard = new java.util.ArrayList<>(results.size());
            for (int i = 0; i < results.size(); i++) {
                Result r = results.get(i);
                User participant = r.getUserId() != null ? participantsById.get(r.getUserId()) : null;
                Map<String, Object> row = enhanceLeaderboardEntry(r, exam, participant, i + 1);
                leaderboard.add(row);
            }

            return ResponseEntity.ok(leaderboard);
        } catch (Exception e) {
            logger.error("Error fetching leaderboard for exam: {}", examId, e);
            return ResponseEntity.internalServerError().body("Error fetching leaderboard");
        }
    }

    private Map<Long, Exam> preloadExamsById(List<Result> results) {
        Map<Long, Exam> map = new HashMap<>();
        if (results == null || results.isEmpty()) {
            return map;
        }
        java.util.Set<Long> examIds = new java.util.HashSet<>();
        for (Result r : results) {
            if (r.getExamExamId() != null) {
                examIds.add(r.getExamExamId());
            }
        }
        if (!examIds.isEmpty()) {
            for (Exam exam : examRepository.findAllById(examIds)) {
                map.put(exam.getExam_id(), exam);
            }
        }
        return map;
    }

    private Map<Long, User> preloadUsersById(List<Result> results) {
        Map<Long, User> map = new HashMap<>();
        if (results == null || results.isEmpty()) {
            return map;
        }
        java.util.Set<Long> userIds = new java.util.HashSet<>();
        for (Result r : results) {
            if (r.getUserId() != null) {
                userIds.add(r.getUserId());
            }
        }
        if (!userIds.isEmpty()) {
            for (User u : userRepository.findAllById(userIds)) {
                map.put(u.getId(), u);
            }
        }
        return map;
    }

    private Map<String, Object> enhanceLeaderboardEntry(Result result, Exam exam, User participant, int rank) {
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

        if (participant != null) {
            Map<String, Object> userInfo = new HashMap<>();
            userInfo.put("id", participant.getId());
            userInfo.put("username", participant.getUsername());
            userInfo.put("fullName", participant.getFullName() != null
                    ? participant.getFullName() : participant.getUsername());
            entry.put("user", userInfo);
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
        return enhanceResultData(result, null, null);
    }

    private Map<String, Object> enhanceResultData(Result result, Map<Long, Exam> preloadedExams, Map<Long, User> preloadedUsers) {
        return enhanceResultData(result, preloadedExams, preloadedUsers, true);
    }

    private Map<String, Object> enhanceResultData(Result result, Map<Long, Exam> preloadedExams, Map<Long, User> preloadedUsers, boolean includeAnswers) {
        Map<String, Object> resultData = new HashMap<>();
        
        // Basic result info
        resultData.put("id", result.getId());
        resultData.put("score", result.getScore());
        resultData.put("passed", result.getPassed());
        resultData.put("timeTaken", result.getTimeTaken());
        resultData.put("attemptDate", result.getAttemptDate());
        resultData.put("feedback", result.getFeedback());
        resultData.put("userRank", result.getUserRank());
        if (includeAnswers) {
            resultData.put("answers", result.getAnswers());
        }
        
        // Get exam information (using preloaded map when available to eliminate N+1)
        try {
            Exam exam = null;
            if (result.getExamExamId() != null) {
                exam = preloadedExams != null
                        ? preloadedExams.get(result.getExamExamId())
                        : examRepository.findById(result.getExamExamId()).orElse(null);
            }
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
                    double safeScore = result.getScore() != null ? result.getScore() : 0.0;
                    double percentage = (safeScore / exam.getTotalMarks()) * 100;
                    resultData.put("percentage", Math.round(percentage * 100.0) / 100.0);
                    
                    // Calculate grade
                    String grade = calculateGrade(percentage);
                    resultData.put("grade", grade);
                }
            }
        } catch (Exception e) {
            logger.warn("Error fetching exam info for result: {}", result.getId(), e);
        }
        
        // Get user information (using preloaded map when available to eliminate N+1)
        try {
            User user = null;
            if (result.getUserId() != null) {
                user = preloadedUsers != null
                        ? preloadedUsers.get(result.getUserId())
                        : userRepository.findById(result.getUserId()).orElse(null);
            }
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