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
}
