package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Entity.ContactMessageStatus;
import com.ExamPort.ExamPort.Entity.EnrollmentStatus;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.Result;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Repository.ContactMessageRepository;
import com.ExamPort.ExamPort.Repository.CourseRepository;
import com.ExamPort.ExamPort.Repository.EnrollmentRepository;
import com.ExamPort.ExamPort.Repository.ReviewRepository;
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

    @Autowired(required = false)
    private CourseRepository courseRepository;

    @Autowired(required = false)
    private ContactMessageRepository contactMessageRepository;

    @Autowired(required = false)
    private ReviewRepository reviewRepository;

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
            List<Exam> allExams = examRepository != null ? examRepository.findAll() : List.of();
            for (Exam e : allExams) {
                examsById.put(e.getExam_id(), e);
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

            // Prepare top-5 recent results and batch-fetch referenced participants once
            List<Result> recentResultEntities = allResults.stream()
                    .sorted((a, b) -> {
                        if (a.getAttemptDate() == null && b.getAttemptDate() == null) return 0;
                        if (a.getAttemptDate() == null) return 1;
                        if (b.getAttemptDate() == null) return -1;
                        return b.getAttemptDate().compareTo(a.getAttemptDate());
                    })
                    .limit(5)
                    .toList();

            // Real DB topPerformers (top 5 students by average percentage in range)
            Map<Long, List<Double>> scoresByUser = new HashMap<>();
            for (Result r : filteredResults) {
                if (r.getUserId() != null) {
                    scoresByUser.computeIfAbsent(r.getUserId(), k -> new ArrayList<>())
                            .add(computePercentage(r, examsById.get(r.getExamExamId())));
                }
            }

            Set<Long> referencedUserIds = new HashSet<>(scoresByUser.keySet());
            for (Result r : recentResultEntities) {
                if (r.getUserId() != null) {
                    referencedUserIds.add(r.getUserId());
                }
            }
            Map<Long, User> usersById = new HashMap<>();
            if (userRepository != null && !referencedUserIds.isEmpty()) {
                for (User participant : userRepository.findAllById(referencedUserIds)) {
                    usersById.put(participant.getId(), participant);
                }
            }

            List<Map<String, Object>> topPerformers = new ArrayList<>();
            scoresByUser.entrySet().stream()
                    .map(entry -> {
                        double userAvg = entry.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                        User participant = usersById.get(entry.getKey());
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
                List<Object[]> activityRows = cutoff == null
                        ? enrollmentRepository.findAllEnrollmentActivity()
                        : enrollmentRepository.findEnrollmentActivitySince(cutoff);
                for (Object[] row : activityRows) {
                    if (row[0] instanceof LocalDateTime enrDate && row[1] instanceof Number studentId) {
                        activeUsersByMonth.computeIfAbsent(YearMonth.from(enrDate), k -> new HashSet<>())
                                .add(studentId.longValue());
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

            long totalCourses = courseRepository != null ? courseRepository.count() : 0;
            Long publicCoursesCount = courseRepository != null ? courseRepository.countPublicCourses() : 0L;
            long publicCourses = publicCoursesCount != null ? publicCoursesCount : 0L;
            long privateCourses = Math.max(0, totalCourses - publicCourses);

            long totalEnrollments = enrollmentRepository != null
                    ? enrollmentRepository.countByStatus(EnrollmentStatus.ENROLLED) : 0;

            long verifiedUsers = userRepository != null ? userRepository.countByEmailVerifiedTrue() : 0;
            long activeExamsCount = allExams.stream().filter(Exam::isIsactive).count();

            long pendingContactMessages = contactMessageRepository != null
                    ? contactMessageRepository.countByStatus(ContactMessageStatus.PENDING) : 0;
            long inProgressContactMessages = contactMessageRepository != null
                    ? contactMessageRepository.countByStatus(ContactMessageStatus.IN_PROGRESS) : 0;

            long approvedReviews = reviewRepository != null
                    ? reviewRepository.countByIsActiveTrueAndIsApprovedTrue() : 0;
            Double rawAvgRating = reviewRepository != null ? reviewRepository.getAverageRating() : null;
            double averageRating = rawAvgRating != null ? Math.round(rawAvgRating * 10.0) / 10.0 : 0.0;

            DateTimeFormatter shortDateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

            // Real DB recentResults (last 5 submissions sorted newest first)
            List<Map<String, Object>> recentResults = new ArrayList<>();
            for (Result r : recentResultEntities) {
                Exam ex = examsById.get(r.getExamExamId());
                User studentUser = r.getUserId() != null ? usersById.get(r.getUserId()) : null;
                String studentName = studentUser != null
                        ? (studentUser.getFullName() != null && !studentUser.getFullName().isBlank()
                            ? studentUser.getFullName() : studentUser.getUsername())
                        : "Student #" + r.getUserId();
                double pct = computePercentage(r, ex);
                Map<String, Object> item = new HashMap<>();
                item.put("id", r.getId());
                item.put("studentName", studentName);
                item.put("examTitle", ex != null && ex.getTitle() != null ? ex.getTitle() : "Exam #" + r.getExamExamId());
                item.put("courseName", (ex != null && ex.getCourse() != null) ? ex.getCourse().getName() : "General");
                item.put("score", r.getScore() != null ? r.getScore() : 0.0);
                item.put("totalMarks", ex != null ? ex.getTotalMarks() : 0);
                item.put("percentage", Math.round(pct * 10.0) / 10.0);
                item.put("passed", Boolean.TRUE.equals(r.getPassed()) || pct >= 60.0);
                item.put("date", r.getAttemptDate() != null ? r.getAttemptDate().format(shortDateFmt) : "N/A");
                recentResults.add(item);
            }

            // Real DB upcomingExams (active or upcoming exams sorted by startDate)
            List<Map<String, Object>> upcomingExams = new ArrayList<>();
            allExams.stream()
                    .filter(Exam::isIsactive)
                    .sorted((a, b) -> Long.compare(b.getExam_id(), a.getExam_id()))
                    .limit(5)
                    .forEach(ex -> {
                        Map<String, Object> item = new HashMap<>();
                        item.put("id", ex.getExam_id());
                        item.put("title", ex.getTitle() != null ? ex.getTitle() : "Untitled Exam");
                        item.put("courseName", ex.getCourse() != null ? ex.getCourse().getName() : "General");
                        item.put("duration", ex.getDuration());
                        item.put("totalMarks", ex.getTotalMarks());
                        item.put("startDate", ex.getStartDate() != null ? ex.getStartDate() : "Flexible");
                        item.put("endDate", ex.getEndDate() != null ? ex.getEndDate() : "");
                        item.put("status", ex.isIsactive() ? "Active" : "Inactive");
                        upcomingExams.add(item);
                    });

            Map<String, Object> platformSummary = new HashMap<>();
            platformSummary.put("totalCourses", totalCourses);
            platformSummary.put("publicCourses", publicCourses);
            platformSummary.put("privateCourses", privateCourses);
            platformSummary.put("totalEnrollments", totalEnrollments);
            platformSummary.put("verifiedUsers", verifiedUsers);
            platformSummary.put("unverifiedUsers", Math.max(0, totalUsers - verifiedUsers));
            platformSummary.put("activeExams", activeExamsCount);
            platformSummary.put("pendingContactMessages", pendingContactMessages);
            platformSummary.put("inProgressContactMessages", inProgressContactMessages);
            platformSummary.put("approvedReviews", approvedReviews);
            platformSummary.put("averageRating", averageRating);

            response.put("stats", stats);
            response.put("totalUsers", totalUsers);
            response.put("usersByRole", usersByRole);
            response.put("upcomingExams", upcomingExams);
            response.put("recentResults", recentResults);
            response.put("performanceData", examPerformance);
            response.put("examPerformance", examPerformance);
            response.put("topPerformers", topPerformers);
            response.put("userGrowth", userGrowth);
            response.put("platformSummary", platformSummary);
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