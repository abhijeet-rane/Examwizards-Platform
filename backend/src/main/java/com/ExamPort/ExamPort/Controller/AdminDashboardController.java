package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Entity.Enrollment;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.Result;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Repository.EnrollmentRepository;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import com.ExamPort.ExamPort.Repository.ResultRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/admin")
public class AdminDashboardController {

    private static final Logger logger = LoggerFactory.getLogger(AdminDashboardController.class);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private Exam_repo examRepository;

    @Autowired
    private ResultRepository resultRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @GetMapping("/test")
    public ResponseEntity<String> testAdmin() {
        return ResponseEntity.ok("Admin controller is working!");
    }

    @GetMapping("/simple-dashboard")
    public ResponseEntity<Map<String, Object>> getSimpleDashboard(
            @RequestParam(defaultValue = "30d") String range) {
        return getAdminDashboard(range);
    }

    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> getAdminDashboard(
            @RequestParam(defaultValue = "30d") String range) {
        logger.debug("AdminDashboardController: getAdminDashboard called with range={}", range);

        Map<String, Object> response = new HashMap<>();

        try {
            long totalUsers = userRepository != null ? userRepository.count() : 0;
            long totalExams = examRepository != null ? examRepository.count() : 0;
            LocalDateTime cutoff = resolveCutoff(range);

            List<Result> allResults = resultRepository != null ? resultRepository.findAll() : List.of();
            List<Result> filteredResults = allResults.stream()
                    .filter(r -> cutoff == null || r.getAttemptDate() == null || !r.getAttemptDate().isBefore(cutoff))
                    .toList();

            long totalAttempts = filteredResults.size();

            Map<Long, Exam> examsById = new HashMap<>();
            if (examRepository != null) {
                for (Exam e : examRepository.findAll()) {
                    examsById.put(e.getExam_id(), e);
                }
            }

            double averageScore = filteredResults.stream()
                    .mapToDouble(r -> computePercentage(r, examsById.get(r.getExamExamId())))
                    .average()
                    .orElse(0.0);

            List<Map<String, Object>> usersByRole = new ArrayList<>();
            if (userRepository != null && totalUsers > 0) {
                List<Object[]> usersByRoleRaw = userRepository.countUsersByRole();
                Map<String, String> roleColors = Map.of(
                    "STUDENT", "#8B5CF6", "student", "#8B5CF6",
                    "INSTRUCTOR", "#06B6D4", "instructor", "#06B6D4",
                    "ADMIN", "#10B981", "admin", "#10B981"
                );

                for (Object[] row : usersByRoleRaw) {
                    String role = (String) row[0];
                    Long count = (Long) row[1];

                    usersByRole.add(Map.of(
                        "name", capitalize(role) + "s",
                        "value", count,
                        "color", roleColors.getOrDefault(role, "#999999")
                    ));
                }
            } else {
                usersByRole.add(Map.of("name", "Students", "value", 0L, "color", "#8B5CF6"));
                usersByRole.add(Map.of("name", "Instructors", "value", 0L, "color", "#06B6D4"));
                usersByRole.add(Map.of("name", "Admins", "value", 0L, "color", "#10B981"));
            }

            // Real DB examPerformance grouped by course/subject
            Map<String, List<Double>> scoresBySubject = new TreeMap<>();
            for (Result r : filteredResults) {
                Exam exam = examsById.get(r.getExamExamId());
                String subject = (exam != null && exam.getCourse() != null && exam.getCourse().getName() != null)
                        ? exam.getCourse().getName()
                        : (exam != null && exam.getTitle() != null ? exam.getTitle() : "General");
                scoresBySubject.computeIfAbsent(subject, k -> new ArrayList<>())
                        .add(computePercentage(r, exam));
            }
            List<Map<String, Object>> examPerformance = new ArrayList<>();
            for (Map.Entry<String, List<Double>> entry : scoresBySubject.entrySet()) {
                double subjectAvg = entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                Map<String, Object> item = new HashMap<>();
                item.put("subject", entry.getKey());
                item.put("avgScore", Math.round(subjectAvg * 10.0) / 10.0);
                item.put("attempts", entry.getValue().size());
                examPerformance.add(item);
            }

            // Real DB topPerformers (top 5 students by average percentage in range)
            Map<Long, List<Double>> scoresByUser = new HashMap<>();
            for (Result r : filteredResults) {
                if (r.getUserId() != null) {
                    scoresByUser.computeIfAbsent(r.getUserId(), k -> new ArrayList<>())
                            .add(computePercentage(r, examsById.get(r.getExamExamId())));
                }
            }
            List<Map<String, Object>> topPerformers = new ArrayList<>();
            scoresByUser.entrySet().stream()
                    .map(entry -> {
                        double userAvg = entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                        User participant = userRepository != null ? userRepository.findById(entry.getKey()).orElse(null) : null;
                        String displayName = participant != null
                                ? (participant.getFullName() != null && !participant.getFullName().isBlank()
                                    ? participant.getFullName() : participant.getUsername())
                                : "Student #" + entry.getKey();
                        Map<String, Object> performer = new HashMap<>();
                        performer.put("name", displayName);
                        performer.put("score", Math.round(userAvg * 10.0) / 10.0);
                        performer.put("exams", entry.getValue().size());
                        return performer;
                    })
                    .sorted((a, b) -> Double.compare((Double) b.get("score"), (Double) a.get("score")))
                    .limit(5)
                    .forEach(topPerformers::add);

            // Real DB monthly active learners trend from enrollments + exam attempts
            Map<YearMonth, Set<Long>> activeUsersByMonth = new TreeMap<>();
            for (Result r : filteredResults) {
                if (r.getAttemptDate() != null && r.getUserId() != null) {
                    activeUsersByMonth.computeIfAbsent(YearMonth.from(r.getAttemptDate()), k -> new HashSet<>())
                            .add(r.getUserId());
                }
            }
            if (enrollmentRepository != null) {
                for (Enrollment enr : enrollmentRepository.findAll()) {
                    if (enr.getEnrollmentDate() != null && enr.getStudent() != null && enr.getStudent().getId() != null) {
                        if (cutoff == null || !enr.getEnrollmentDate().isBefore(cutoff)) {
                            activeUsersByMonth.computeIfAbsent(YearMonth.from(enr.getEnrollmentDate()), k -> new HashSet<>())
                                    .add(enr.getStudent().getId());
                        }
                    }
                }
            }
            DateTimeFormatter monthFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
            List<Map<String, Object>> userGrowth = new ArrayList<>();
            for (Map.Entry<YearMonth, Set<Long>> entry : activeUsersByMonth.entrySet()) {
                Map<String, Object> pt = new HashMap<>();
                pt.put("month", entry.getKey().format(monthFmt));
                pt.put("users", entry.getValue().size());
                userGrowth.add(pt);
            }

            Map<String, Object> stats = new HashMap<>();
            stats.put("totalExams", totalExams);
            stats.put("completedExams", totalAttempts);
            stats.put("averageScore", Math.round(averageScore * 100.0) / 100.0);
            stats.put("rank", 0);

            response.put("stats", stats);
            response.put("totalUsers", totalUsers);
            response.put("usersByRole", usersByRole);
            response.put("upcomingExams", new ArrayList<>());
            response.put("recentResults", new ArrayList<>());
            response.put("performanceData", examPerformance);
            response.put("examPerformance", examPerformance);
            response.put("topPerformers", topPerformers);
            response.put("userGrowth", userGrowth);
            response.put("range", range);

            return ResponseEntity.ok(response);
        } catch (Exception e) {
            logger.error("Error building admin dashboard metrics: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(Map.of("error", "Failed to load admin dashboard metrics"));
        }
    }

    private LocalDateTime resolveCutoff(String range) {
        LocalDateTime now = LocalDateTime.now();
        if ("7d".equalsIgnoreCase(range)) return now.minusDays(7);
        if ("30d".equalsIgnoreCase(range)) return now.minusDays(30);
        if ("90d".equalsIgnoreCase(range)) return now.minusDays(90);
        if ("1y".equalsIgnoreCase(range)) return now.minusYears(1);
        return null;
    }

    private double computePercentage(Result result, Exam exam) {
        double score = result.getScore() != null ? result.getScore() : 0.0;
        if (exam != null && exam.getTotalMarks() > 0) {
            return (score / exam.getTotalMarks()) * 100.0;
        }
        return score;
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        return str.substring(0, 1).toUpperCase() + str.substring(1).toLowerCase();
    }
}