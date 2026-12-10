package com.ExamPort.ExamPort;

import com.ExamPort.ExamPort.Entity.*;
import com.ExamPort.ExamPort.Repository.*;
import com.ExamPort.ExamPort.Security.JwtUtil;
import com.ExamPort.ExamPort.Service.PaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityAndIntegrityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private Exam_repo examRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private ResultRepository resultRepository;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    private User student;
    private User instructor;
    private User otherInstructor;
    private String studentToken;
    private String instructorToken;
    private String otherInstructorToken;

    @BeforeEach
    void setUp() {
        resultRepository.deleteAll();
        enrollmentRepository.deleteAll();
        examRepository.deleteAll();
        courseRepository.deleteAll();
        userRepository.deleteAll();

        student = new User();
        student.setUsername("stu_test");
        student.setEmail("stu@test.com");
        student.setPassword(passwordEncoder.encode("Password@123"));
        student.setRole("student");
        student.setEmailVerified(true);
        student = userRepository.save(student);

        instructor = new User();
        instructor.setUsername("inst_test");
        instructor.setEmail("inst@test.com");
        instructor.setPassword(passwordEncoder.encode("Password@123"));
        instructor.setRole("instructor");
        instructor.setEmailVerified(true);
        instructor = userRepository.save(instructor);

        otherInstructor = new User();
        otherInstructor.setUsername("other_inst");
        otherInstructor.setEmail("other@test.com");
        otherInstructor.setPassword(passwordEncoder.encode("Password@123"));
        otherInstructor.setRole("instructor");
        otherInstructor.setEmailVerified(true);
        otherInstructor = userRepository.save(otherInstructor);

        studentToken = jwtUtil.generateToken(student.getUsername(), student.getRole());
        instructorToken = jwtUtil.generateToken(instructor.getUsername(), instructor.getRole());
        otherInstructorToken = jwtUtil.generateToken(otherInstructor.getUsername(), otherInstructor.getRole());
    }

    @Test
    void rbac_studentBlockedFromAdminAndInstructorEndpoints() throws Exception {
        mockMvc.perform(get("/api/contact/admin/messages")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/courses/create")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/results/exam/1")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void rbac_instructorBlockedFromOtherInstructorsExamResults() throws Exception {
        Course course = new Course();
        course.setName("Security Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Exam exam = new Exam();
        exam.setTitle("Security Exam");
        exam.setCourse(course);
        exam.setDuration(30);
        exam.setIsactive(true);
        exam = examRepository.save(exam);

        mockMvc.perform(get("/api/results/exam/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + otherInstructorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/results/exam/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + instructorToken))
                .andExpect(status().isOk());
    }

    @Test
    void jwt_invalidTokenRejected() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void examIntegrity_rejectsUnenrolledAndOutsideWindowAndDuplicateSubmit() throws Exception {
        Course course = new Course();
        course.setName("Integrity Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Exam exam = new Exam();
        exam.setTitle("Timed Exam");
        exam.setCourse(course);
        exam.setDuration(30);
        exam.setIsactive(true);
        DateTimeFormatter dFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        DateTimeFormatter tFmt = DateTimeFormatter.ofPattern("HH:mm");
        LocalDateTime now = LocalDateTime.now();
        exam.setStartDate(now.minusHours(1).format(dFmt));
        exam.setStartTime(now.minusHours(1).format(tFmt));
        exam.setEndDate(now.plusHours(1).format(dFmt));
        exam.setEndTime(now.plusHours(1).format(tFmt));
        exam = examRepository.save(exam);

        String payload = objectMapper.writeValueAsString(Map.of("answers", Map.of(), "timeTaken", 60));

        // 1. Unenrolled student rejected
        mockMvc.perform(post("/api/exams/" + exam.getExam_id() + "/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value("You do not have access to this exam"));

        // Enroll student
        enrollmentRepository.save(new Enrollment(student, course, EnrollmentStatus.ENROLLED));

        // 2. Upcoming exam rejected
        exam.setStartDate(now.plusDays(1).format(dFmt));
        exam.setEndDate(now.plusDays(2).format(dFmt));
        exam = examRepository.save(exam);

        mockMvc.perform(post("/api/exams/" + exam.getExam_id() + "/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value("Exam has not started yet"));

        // 3. Active window succeeds once, duplicate rejected
        exam.setStartDate(now.minusHours(1).format(dFmt));
        exam.setStartTime(now.minusHours(1).format(tFmt));
        exam.setEndDate(now.plusHours(1).format(dFmt));
        exam.setEndTime(now.plusHours(1).format(tFmt));
        exam = examRepository.save(exam);

        mockMvc.perform(post("/api/exams/" + exam.getExam_id() + "/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/exams/" + exam.getExam_id() + "/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error").value("Exam already submitted"));
    }

    @Test
    void concurrency_optimisticLockingAndUniqueEnrollmentEnforced() {
        Course course = new Course();
        course.setName("Concurrent Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.PAID);
        course.setPrice(new BigDecimal("499.00"));
        course = courseRepository.save(course);

        Course copy1 = courseRepository.findById(course.getId()).orElseThrow();
        Course copy2 = courseRepository.findById(course.getId()).orElseThrow();

        copy1.setDescription("Updated by Admin 1");
        courseRepository.saveAndFlush(copy1);

        copy2.setDescription("Updated by Admin 2");
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> courseRepository.saveAndFlush(copy2));

        // Duplicate enrollment prevented by DB unique constraint
        final Course savedCourse = course;
        enrollmentRepository.saveAndFlush(new Enrollment(student, savedCourse, EnrollmentStatus.ENROLLED));
        assertThrows(DataIntegrityViolationException.class, () ->
                enrollmentRepository.saveAndFlush(new Enrollment(student, savedCourse, EnrollmentStatus.ENROLLED)));
    }

    @Test
    void payment_orderMismatchRejected() {
        Course course = new Course();
        course.setName("Paid Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.PAID);
        course.setPrice(new BigDecimal("299.00"));
        course = courseRepository.save(course);

        Enrollment enrollment = new Enrollment(student, course, EnrollmentStatus.PAYMENT_PENDING);
        enrollment.setRazorpayOrderId("order_expected_123");
        enrollmentRepository.save(enrollment);

        final Long courseId = course.getId();
        final Long studentId = student.getId();
        assertThrows(RuntimeException.class, () ->
                paymentService.processSuccessfulPayment("pay_1", "order_tampered_999", courseId, studentId));
    }

    @Test
    void observability_actuatorHealthAndOpenApiLoad() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.info.title").value("ExamWizards Platform API"));
    }
}
