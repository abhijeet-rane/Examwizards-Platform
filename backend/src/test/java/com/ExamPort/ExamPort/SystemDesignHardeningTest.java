package com.ExamPort.ExamPort;

import com.ExamPort.ExamPort.Config.CacheConfig;
import com.ExamPort.ExamPort.Config.DatabaseMigrationService;
import com.ExamPort.ExamPort.Controller.ResultController;
import com.ExamPort.ExamPort.Entity.ContactMessage;
import com.ExamPort.ExamPort.Entity.Course;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.Enrollment;
import com.ExamPort.ExamPort.Entity.EnrollmentStatus;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Exception.ErrorResponse;
import com.ExamPort.ExamPort.Exception.GlobalExceptionHandler;
import com.ExamPort.ExamPort.Repository.EnrollmentRepository;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import com.ExamPort.ExamPort.Repository.ResultRepository;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Service.EmailService;
import com.ExamPort.ExamPort.Service.PaymentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.WebRequest;

import java.security.Principal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SystemDesignHardeningTest {

    @Mock
    private ResultRepository resultRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private Exam_repo examRepository;
    @InjectMocks
    private ResultController resultController;

    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private EmailService emailService;
    @InjectMocks
    private PaymentService paymentService;

    @Test
    void resultController_rejectsStudentForExamResults() {
        User student = new User();
        student.setId(10L);
        student.setUsername("student1");
        student.setRole("student");

        when(userRepository.findByUsername("student1")).thenReturn(Optional.of(student));
        Principal principal = () -> "student1";

        ResponseEntity<?> response = resultController.getExamResults(1L, principal);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    void paymentService_isIdempotentWhenAlreadyEnrolled() {
        User student = new User();
        student.setId(1L);
        student.setEmail("s@example.com");
        Course course = new Course();
        course.setId(2L);

        Enrollment existing = new Enrollment();
        existing.setStudent(student);
        existing.setCourse(course);
        existing.setStatus(EnrollmentStatus.ENROLLED);
        existing.setPaymentTransactionId("pay_existing_123");

        when(enrollmentRepository.findByStudent_IdAndCourse_Id(1L, 2L)).thenReturn(Optional.of(existing));

        paymentService.processSuccessfulPayment("pay_existing_123", "order_123", 2L, 1L);

        verify(enrollmentRepository, never()).save(any());
        verifyNoInteractions(emailService);
    }

    @Test
    void cacheErrorHandler_degradesGracefullyWhenRedisDown() {
        CacheConfig cacheConfig = new CacheConfig();
        CacheErrorHandler handler = cacheConfig.errorHandler();
        Cache cache = mock(Cache.class);
        when(cache.getName()).thenReturn("publicCourses");

        assertDoesNotThrow(() ->
                handler.handleCacheGetError(new RuntimeException("Connection refused"), cache, "all"));
    }

    @Test
    void globalExceptionHandler_returns409OnOptimisticLockConflict() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        WebRequest request = mock(WebRequest.class);
        when(request.getDescription(false)).thenReturn("uri=/api/courses/1");

        ObjectOptimisticLockingFailureException ex =
                new ObjectOptimisticLockingFailureException(Course.class, 1L);

        ResponseEntity<ErrorResponse> response = handler.handleOptimisticLockingFailure(ex, request);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("OPTIMISTIC_LOCK_CONFLICT", response.getBody().getErrorCode());
        assertTrue(Boolean.TRUE.equals(response.getBody().getRetryable()));
    }

    @Test
    void databaseMigration_createsMissingPerformanceIndexesAutomatically() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DatabaseMigrationService migrationService = new DatabaseMigrationService();
        ReflectionTestUtils.setField(migrationService, "jdbcTemplate", jdbcTemplate);

        when(jdbcTemplate.queryForObject(contains("information_schema.tables"), eq(Integer.class), anyString()))
                .thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("information_schema.statistics"), eq(Integer.class), anyString(), anyString()))
                .thenReturn(0);

        migrationService.ensurePerformanceIndexes();

        verify(jdbcTemplate).execute("CREATE INDEX idx_reviews_active_approved_created ON `reviews` (is_active, is_approved, created_at)");
        verify(jdbcTemplate).execute("CREATE INDEX idx_enrollments_course_status ON `enrollments` (course_id, status)");
        verify(jdbcTemplate).execute("CREATE INDEX idx_enrollments_student_status ON `enrollments` (student_id, status)");
    }

    @Test
    void databaseMigration_skipsExistingPerformanceIndexesIdempotently() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DatabaseMigrationService migrationService = new DatabaseMigrationService();
        ReflectionTestUtils.setField(migrationService, "jdbcTemplate", jdbcTemplate);

        when(jdbcTemplate.queryForObject(contains("information_schema.tables"), eq(Integer.class), anyString()))
                .thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("information_schema.statistics"), eq(Integer.class), anyString(), anyString()))
                .thenReturn(1);

        migrationService.ensurePerformanceIndexes();

        verify(jdbcTemplate, never()).execute(anyString());
    }

    @Test
    void globalExceptionHandler_returns405OnMethodNotSupported() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        WebRequest request = mock(WebRequest.class);
        when(request.getDescription(false)).thenReturn("uri=/api/admin/users");

        HttpRequestMethodNotSupportedException ex =
                new HttpRequestMethodNotSupportedException("POST", java.util.List.of("GET"));

        ResponseEntity<ErrorResponse> response = handler.handleMethodNotSupported(ex, request);

        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(405, response.getBody().getStatus());
        assertEquals("Method Not Allowed", response.getBody().getError());
    }

    @Test
    void mysql8SchemaValidation_textAndLongtextColumnDefinitionsMatch() throws NoSuchFieldException {
        javax.persistence.Column msgCol = ContactMessage.class.getDeclaredField("message").getAnnotation(javax.persistence.Column.class);
        javax.persistence.Column respCol = ContactMessage.class.getDeclaredField("adminResponse").getAnnotation(javax.persistence.Column.class);
        javax.persistence.Column descCol = Exam.class.getDeclaredField("description").getAnnotation(javax.persistence.Column.class);
        javax.persistence.Column instrCol = Exam.class.getDeclaredField("instructions").getAnnotation(javax.persistence.Column.class);

        assertNotNull(msgCol);
        assertNotNull(respCol);
        assertNotNull(descCol);
        assertNotNull(instrCol);
        assertEquals("TEXT", msgCol.columnDefinition());
        assertEquals("TEXT", respCol.columnDefinition());
        assertEquals("LONGTEXT", descCol.columnDefinition());
        assertEquals("LONGTEXT", instrCol.columnDefinition());
    }

    @Test
    void inMemoryTtlCache_expiresEntriesAfterConfiguredTtl() {
        java.util.concurrent.atomic.AtomicLong now = new java.util.concurrent.atomic.AtomicLong(1_000_000L);
        CacheManager manager = CacheConfig.createInMemoryCacheManager(now::get);

        Cache statsCache = manager.getCache("publicStats");
        Cache coursesCache = manager.getCache("publicCourses");
        assertNotNull(statsCache);
        assertNotNull(coursesCache);

        statsCache.put("summary", java.util.Map.of("activeUsers", 20));
        coursesCache.put("all", java.util.List.of("DSA"));

        assertEquals(java.util.Map.of("activeUsers", 20), statsCache.get("summary", java.util.Map.class));
        assertEquals(java.util.List.of("DSA"), coursesCache.get("all", java.util.List.class));

        // After 2m (publicStats TTL), stats expire while 10m publicCourses stays cached
        now.addAndGet(java.time.Duration.ofMinutes(2).toMillis());
        assertNull(statsCache.get("summary"));
        assertEquals(java.util.List.of("DSA"), coursesCache.get("all", java.util.List.class));

        // After 10m total, publicCourses also expires
        now.addAndGet(java.time.Duration.ofMinutes(8).toMillis());
        assertNull(coursesCache.get("all"));
    }

    @Test
    void inMemoryTtlCache_evictAndClearRemoveCachedEntries() {
        CacheManager manager = CacheConfig.createInMemoryCacheManager(System::currentTimeMillis);
        Cache reviewCache = manager.getCache("reviewStats");
        assertNotNull(reviewCache);

        reviewCache.put("global", java.util.Map.of("totalReviews", 10));
        assertNotNull(reviewCache.get("global"));

        reviewCache.evict("global");
        assertNull(reviewCache.get("global"));

        reviewCache.put("global", java.util.Map.of("totalReviews", 11));
        reviewCache.clear();
        assertNull(reviewCache.get("global"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void publicStatsController_returnsDefensiveCopyWithoutMutatingCachedMap() {
        var statisticsService = mock(com.ExamPort.ExamPort.Service.StatisticsService.class);
        var controller = new com.ExamPort.ExamPort.Controller.PublicStatsController();
        ReflectionTestUtils.setField(controller, "statisticsService", statisticsService);

        java.util.Map<String, Object> cachedMap = new java.util.HashMap<>();
        cachedMap.put("totalUsers", 20L);
        cachedMap.put("totalExams", 10L);
        when(statisticsService.getPublicStatistics()).thenReturn(cachedMap);

        var response = controller.getPublicStats();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().containsKey("timestamp"));
        assertEquals(20L, response.getBody().get("totalUsers"));
        assertFalse(cachedMap.containsKey("timestamp"), "Cached map must not be mutated per request");
    }

    @Test
    @SuppressWarnings("unchecked")
    void reviewService_getRecentApprovedReviewSummaries_projectsSafeDto() {
        var reviewRepo = mock(com.ExamPort.ExamPort.Repository.ReviewRepository.class);
        var reviewService = new com.ExamPort.ExamPort.Service.ReviewService();
        ReflectionTestUtils.setField(reviewService, "reviewRepository", reviewRepo);

        User reviewer = new User();
        reviewer.setId(1L);
        reviewer.setFullName("Aarav Shinde");
        reviewer.setUsername("aarav_shinde");
        reviewer.setRole("student");
        reviewer.setAvatarUrl(null);
        reviewer.setEmail("aarav.shinde@gmail.com");
        reviewer.setPassword("secret_hash");

        var review = new com.ExamPort.ExamPort.Entity.Review(
                reviewer, "Great exam preparation platform for SPPU!", 5);
        review.setId(42L);
        review.setCreatedAt(java.time.LocalDateTime.of(2026, 12, 12, 10, 0));

        when(reviewRepo.findRecentApprovedReviews(any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(java.util.List.of(review));

        var summaries = reviewService.getRecentApprovedReviewSummaries(6);

        assertEquals(1, summaries.size());
        var item = summaries.get(0);
        assertEquals(42L, item.get("id"));
        assertEquals(5, item.get("rating"));
        assertEquals("Great exam preparation platform for SPPU!", item.get("content"));

        var userDto = (java.util.Map<String, Object>) item.get("user");
        assertNotNull(userDto);
        assertEquals("Aarav Shinde", userDto.get("fullName"));
        assertEquals("aarav_shinde", userDto.get("username"));
        assertNull(userDto.get("avatarUrl"));
        assertFalse(userDto.containsKey("password"));
        assertFalse(userDto.containsKey("email"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void studentController_getDashboardData_usesBatchedQueriesAndRankedIds() {
        var enrollmentSvc = mock(com.ExamPort.ExamPort.Service.EnrollmentService.class);
        var studentUserRepo = mock(UserRepository.class);
        var studentExamRepo = mock(Exam_repo.class);
        var studentResultRepo = mock(ResultRepository.class);

        var controller = new com.ExamPort.ExamPort.Controller.StudentController();
        ReflectionTestUtils.setField(controller, "enrollmentService", enrollmentSvc);
        ReflectionTestUtils.setField(controller, "userRepository", studentUserRepo);
        ReflectionTestUtils.setField(controller, "examRepository", studentExamRepo);
        ReflectionTestUtils.setField(controller, "resultRepository", studentResultRepo);

        User student = new User();
        student.setId(7L);
        student.setUsername("aarav_shinde");
        student.setEmail("aarav.shinde@gmail.com");

        Course course = new Course();
        course.setId(11L);
        course.setName("DSA SPPU");
        course.setVisibility(com.ExamPort.ExamPort.Entity.CourseVisibility.PUBLIC);

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setCourse(course);
        enrollment.setStatus(EnrollmentStatus.ENROLLED);

        var completedExam = new com.ExamPort.ExamPort.Entity.Exam();
        completedExam.setExam_id(101L);
        completedExam.setTitle("Unit 1");
        completedExam.setTotalMarks(50);
        completedExam.setCourse(course);
        completedExam.setIsactive(true);

        var upcomingExam = new com.ExamPort.ExamPort.Entity.Exam();
        upcomingExam.setExam_id(102L);
        upcomingExam.setTitle("Unit 2");
        upcomingExam.setTotalMarks(50);
        upcomingExam.setCourse(course);
        upcomingExam.setIsactive(true);

        var result = new com.ExamPort.ExamPort.Entity.Result();
        result.setId(501L);
        result.setUserId(7L);
        result.setExamExamId(101L);
        result.setScore(45.0);
        result.setAttemptDate(java.time.LocalDateTime.of(2026, 12, 12, 9, 30));

        when(studentUserRepo.findByUsername("aarav_shinde")).thenReturn(Optional.of(student));
        when(enrollmentSvc.getEnrollmentsByStudent(7L)).thenReturn(java.util.List.of(enrollment));
        when(studentExamRepo.findAll()).thenReturn(java.util.List.of(completedExam, upcomingExam));
        when(studentResultRepo.findByUserIdOrderByAttemptDateDesc(7L)).thenReturn(java.util.List.of(result));
        when(studentResultRepo.findUserIdsOrderedByAverageScoreDesc()).thenReturn(java.util.List.of(99L, 7L));

        ResponseEntity<?> response = controller.getDashboardData(() -> "aarav_shinde");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var body = (java.util.Map<String, Object>) response.getBody();
        assertNotNull(body);

        var stats = (java.util.Map<String, Object>) body.get("stats");
        assertEquals(2, stats.get("rank"));
        assertEquals(1, stats.get("completedExams"));
        assertEquals(2, stats.get("totalExams"));
        assertEquals(1L, stats.get("totalCourses"));
        assertEquals(0L, stats.get("completedCourses"));

        var upcomingExams = (java.util.List<java.util.Map<String, Object>>) body.get("upcomingExams");
        assertEquals(1, upcomingExams.size());
        assertEquals(102L, upcomingExams.get(0).get("id"));

        var recentResults = (java.util.List<java.util.Map<String, Object>>) body.get("recentResults");
        assertEquals(1, recentResults.size());
        assertEquals("A+", recentResults.get(0).get("grade"));

        verify(studentResultRepo, never()).findAll();
        verify(studentResultRepo, never()).findByUserId(anyLong());
        verify(studentResultRepo, never()).findByUserIdAndExamExamId(anyLong(), anyLong());
        verify(studentExamRepo, never()).findById(anyLong());
        verify(studentExamRepo, never()).findByCourse_Id(anyLong());
        verify(enrollmentSvc, never()).isStudentEnrolledInCourse(anyLong(), anyLong());
    }

    @Test
    @SuppressWarnings("unchecked")
    void resultController_getLeaderboardExamOptions_batchesSubmissionLookupForInstructor() {
        User prof = new User();
        prof.setId(5L);
        prof.setUsername("prof_deshmukh");
        prof.setFullName("Prof. Makarand Deshmukh");
        prof.setRole("instructor");
        prof.setEmail("makarand.deshmukh@gmail.com");

        Course course = new Course();
        course.setId(12L);
        course.setName("SE Comp DSA");
        course.setInstructor(prof);
        course.setPrice(new java.math.BigDecimal("499.00"));

        var examWithSubs = new com.ExamPort.ExamPort.Entity.Exam();
        examWithSubs.setExam_id(201L);
        examWithSubs.setTitle("Unit 1 Quiz");
        examWithSubs.setEndDate("2026-12-10");
        examWithSubs.setEndTime("18:00");
        examWithSubs.setTotalMarks(30);
        examWithSubs.setDuration(45);
        examWithSubs.setCourse(course);

        var examWithoutSubs = new com.ExamPort.ExamPort.Entity.Exam();
        examWithoutSubs.setExam_id(202L);
        examWithoutSubs.setTitle("Unit 2 Upcoming");
        examWithoutSubs.setEndDate("2099-12-31");
        examWithoutSubs.setEndTime("23:59");
        examWithoutSubs.setTotalMarks(50);
        examWithoutSubs.setDuration(60);
        examWithoutSubs.setCourse(course);

        when(userRepository.findByUsername("prof_deshmukh")).thenReturn(Optional.of(prof));
        when(examRepository.findByCourse_Instructor_Id(5L))
                .thenReturn(java.util.List.of(examWithSubs, examWithoutSubs));
        when(resultRepository.findExamIdsWithResults(anyCollection()))
                .thenReturn(java.util.List.of(201L));

        ResponseEntity<?> response = resultController.getLeaderboardExamOptions(() -> "prof_deshmukh");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var body = (java.util.Map<String, Object>) response.getBody();
        assertNotNull(body);

        var exams = (java.util.List<java.util.Map<String, Object>>) body.get("exams");
        assertEquals(2, exams.size());
        assertEquals(true, exams.get(0).get("hasSubmissions"));
        assertEquals(false, exams.get(1).get("hasSubmissions"));

        var courses = (java.util.List<java.util.Map<String, Object>>) body.get("courses");
        assertEquals(1, courses.size());
        assertEquals("SE Comp DSA", courses.get(0).get("title"));

        verify(resultRepository, times(1)).findExamIdsWithResults(anyCollection());
        verify(resultRepository, never()).findByExamExamIdOrderByScoreDesc(anyLong());
        verify(resultRepository, never()).countAttemptsByExamId(anyLong());
    }

    @Test
    @SuppressWarnings("unchecked")
    void instructorController_getDashboardData_usesAggregatedStatsQuery() {
        var enrollmentSvc = mock(com.ExamPort.ExamPort.Service.EnrollmentService.class);
        var instExamRepo = mock(Exam_repo.class);
        var instResultRepo = mock(ResultRepository.class);
        var instUserRepo = mock(UserRepository.class);

        var controller = new com.ExamPort.ExamPort.Controller.InstructorController();
        ReflectionTestUtils.setField(controller, "enrollmentService", enrollmentSvc);
        ReflectionTestUtils.setField(controller, "examRepository", instExamRepo);
        ReflectionTestUtils.setField(controller, "resultRepository", instResultRepo);
        ReflectionTestUtils.setField(controller, "userRepository", instUserRepo);

        User prof = new User();
        prof.setId(5L);
        prof.setUsername("prof_deshmukh");
        prof.setRole("instructor");

        Course course = new Course();
        course.setId(12L);
        course.setName("SE Comp DSA");

        var exam = new com.ExamPort.ExamPort.Entity.Exam();
        exam.setExam_id(301L);
        exam.setTitle("DSA Quiz");
        exam.setTotalMarks(50);
        exam.setCourse(course);

        when(instUserRepo.findByUsername("prof_deshmukh")).thenReturn(Optional.of(prof));
        when(enrollmentSvc.getInstructorStats("prof_deshmukh")).thenReturn(java.util.Map.of(
                "totalCourses", 1,
                "totalEnrollments", 4L,
                "totalRevenue", 0L
        ));
        when(instExamRepo.findByCourse_Instructor_Id(5L)).thenReturn(java.util.List.of(exam));
        when(instResultRepo.summarizeStatsByExamIds(anyCollection()))
                .thenReturn(java.util.Collections.singletonList(new Object[]{301L, 2L, 84.0, 2L}));

        ResponseEntity<?> response = controller.getDashboardData(() -> "prof_deshmukh");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        var body = (java.util.Map<String, Object>) response.getBody();
        var stats = (java.util.Map<String, Object>) body.get("stats");
        assertEquals(42.0, stats.get("averageScore"));
        assertEquals(50.0, stats.get("completionRate"));
        assertEquals(1, stats.get("totalExams"));

        var myExams = (java.util.List<java.util.Map<String, Object>>) body.get("myExams");
        assertEquals(2, myExams.get(0).get("attempts"));

        verify(instResultRepo, times(1)).summarizeStatsByExamIds(anyCollection());
        verify(instResultRepo, never()).findByExamExamIdIn(anyCollection());
    }
}
