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
    private ReviewRepository reviewRepository;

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
        reviewRepository.deleteAll();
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

        // 1. Unenrolled student rejected with 403 Forbidden
        mockMvc.perform(post("/api/exams/" + exam.getExam_id() + "/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("You do not have access to this exam"));

        // 1b. PAYMENT_PENDING enrollment must NOT grant access (prevents checkout bypass)
        Enrollment pendingEnrollment = new Enrollment(student, course, EnrollmentStatus.PAYMENT_PENDING);
        pendingEnrollment.setRazorpayOrderId("order_pending_test");
        pendingEnrollment = enrollmentRepository.save(pendingEnrollment);

        mockMvc.perform(get("/api/exams/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Transition pending checkout to ENROLLED
        pendingEnrollment.setStatus(EnrollmentStatus.ENROLLED);
        enrollmentRepository.save(pendingEnrollment);

        // 2. Upcoming exam rejected with 400 Bad Request
        exam.setStartDate(now.plusDays(1).format(dFmt));
        exam.setEndDate(now.plusDays(2).format(dFmt));
        exam = examRepository.save(exam);

        mockMvc.perform(post("/api/exams/" + exam.getExam_id() + "/submit")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Exam has not started yet"));

        // 3. Active window succeeds once, duplicate rejected with 409 Conflict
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
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Exam already submitted"));
    }

    @Test
    void rbac_studentBlockedFromExamCrudQuestionBankAndAnswerKeyLeak() throws Exception {
        Course course = new Course();
        course.setName("Answer Key Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Question q = new Question();
        q.setQuestion("What is 2+2?");
        q.setType("mcq");
        q.setMarks(5);
        ExamOption opt0 = new ExamOption();
        opt0.setOption_number(0);
        opt0.setAvailableOption("4");
        ExamOption opt1 = new ExamOption();
        opt1.setOption_number(1);
        opt1.setAvailableOption("5");
        q.setOptions(java.util.List.of(opt0, opt1));
        q.setCorrect_options(java.util.List.of(0));

        Exam exam = new Exam();
        exam.setTitle("Protected Quiz");
        exam.setCourse(course);
        exam.setDuration(30);
        exam.setIsactive(true);
        exam.setTotalMarks(5);
        exam.setQuestions(java.util.List.of(q));
        exam = examRepository.save(exam);

        // Student cannot create/delete exams or query raw question bank
        mockMvc.perform(post("/api/exams")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hack\",\"duration\":10}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/exams/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/questions")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/public/database-status")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Enrolled student sees questions but NEVER correct_options or completedStudents prior to submission
        enrollmentRepository.save(new Enrollment(student, course, EnrollmentStatus.ENROLLED));
        mockMvc.perform(get("/api/exams/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].correct_options").doesNotExist())
                .andExpect(jsonPath("$.completedStudents").doesNotExist());

        // Instructor owner receives full answer key
        mockMvc.perform(get("/api/exams/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + instructorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].correct_options[0]").value(0));

        // Lightweight list endpoints return batched questionCount/examCount without N+1 questions arrays
        mockMvc.perform(get("/api/exams/allowed/" + student.getEmail())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionCount").value(1))
                .andExpect(jsonPath("$[0].questions").doesNotExist());

        mockMvc.perform(get("/api/exams/student/enrolled")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionCount").value(1))
                .andExpect(jsonPath("$[0].questions").doesNotExist());

        mockMvc.perform(get("/api/exams/instructor")
                        .header("Authorization", "Bearer " + instructorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionCount").value(1))
                .andExpect(jsonPath("$[0].questions").doesNotExist());

        mockMvc.perform(get("/api/courses/student/enrolled")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].examCount").value(1));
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

    @Test
    void leaderboard_enrolledStudentSeesSanitizedRanksAndUnenrolledBlocked() throws Exception {
        User outsider = new User();
        outsider.setUsername("outsider_stu");
        outsider.setEmail("outsider@test.com");
        outsider.setPassword(passwordEncoder.encode("Password@123"));
        outsider.setRole("student");
        outsider.setEmailVerified(true);
        outsider = userRepository.save(outsider);
        String outsiderToken = jwtUtil.generateToken(outsider.getUsername(), outsider.getRole());

        Course course = new Course();
        course.setName("Leaderboard Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Exam exam = new Exam();
        exam.setTitle("Leaderboard Exam");
        exam.setCourse(course);
        exam.setDuration(30);
        exam.setTotalMarks(10);
        exam.setIsactive(true);
        exam = examRepository.save(exam);

        enrollmentRepository.save(new Enrollment(student, course, EnrollmentStatus.ENROLLED));

        Result r = new Result("{\"1\":\"4\"}", exam.getExam_id(), student.getId(), 10.0, 120);
        r.setPassed(true);
        resultRepository.save(r);

        // Unenrolled student must be rejected
        mockMvc.perform(get("/api/results/leaderboard/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Student still cannot pull raw exam results (emails + answers)
        mockMvc.perform(get("/api/results/exam/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Enrolled student sees sanitized leaderboard without email or answers leaking
        mockMvc.perform(get("/api/results/leaderboard/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rank").value(1))
                .andExpect(jsonPath("$[0].user.username").value("stu_test"))
                .andExpect(jsonPath("$[0].user.email").doesNotExist())
                .andExpect(jsonPath("$[0].answers").doesNotExist());

        // Single batched leaderboard options endpoint returns authorized exams + hasSubmissions flag
        mockMvc.perform(get("/api/results/leaderboard/options")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentUser.username").value("stu_test"))
                .andExpect(jsonPath("$.exams[?(@.title == 'Leaderboard Exam')].hasSubmissions").value(org.hamcrest.Matchers.hasItem(true)))
                .andExpect(jsonPath("$.courses[?(@.id == " + course.getId() + ")]").isNotEmpty());

        // Unenrolled student does not receive the exam in batched options either
        mockMvc.perform(get("/api/results/leaderboard/options")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exams[?(@.title == 'Leaderboard Exam')]").isEmpty());

        // /results/me omits heavy answers blob for list views, while /results/{id} still returns full answers
        mockMvc.perform(get("/api/results/me")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].score").value(10.0))
                .andExpect(jsonPath("$[0].answers").doesNotExist());

        mockMvc.perform(get("/api/results/" + r.getId())
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answers").value("{\"1\":\"4\"}"));
    }

    @Test
    void adminAnalytics_requiresAdminRoleAndReturnsComputedSections() throws Exception {
        User admin = new User();
        admin.setUsername("admin_analytics");
        admin.setEmail("admin_analytics@test.com");
        admin.setPassword(passwordEncoder.encode("Password@123"));
        admin.setRole("admin");
        admin.setEmailVerified(true);
        admin = userRepository.save(admin);
        String adminToken = jwtUtil.generateToken(admin.getUsername(), admin.getRole());

        Course course = new Course();
        course.setName("Analytics Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Exam exam = new Exam();
        exam.setTitle("Analytics Exam");
        exam.setCourse(course);
        exam.setDuration(30);
        exam.setTotalMarks(20);
        exam.setIsactive(true);
        exam = examRepository.save(exam);

        Result result = new Result("{}", exam.getExam_id(), student.getId(), 16.0, 300);
        resultRepository.save(result);

        mockMvc.perform(get("/api/admin/dashboard?range=30d")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/dashboard?range=30d")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.totalExams").value(1))
                .andExpect(jsonPath("$.stats.completedExams").value(1))
                .andExpect(jsonPath("$.examPerformance[0].attempts").value(1))
                .andExpect(jsonPath("$.topPerformers[0].name").value("stu_test"))
                .andExpect(jsonPath("$.userGrowth[0].users").value(1))
                .andExpect(jsonPath("$.platformSummary.totalCourses").value(1))
                .andExpect(jsonPath("$.platformSummary.activeExams").value(1))
                .andExpect(jsonPath("$.recentResults[0].examTitle").value("Analytics Exam"))
                .andExpect(jsonPath("$.upcomingExams[0].title").value("Analytics Exam"));
    }

    @Test
    void adminUserManagement_createAdminUpdateRoleAndDeleteWithReview() throws Exception {
        User admin = new User();
        admin.setUsername("root_admin");
        admin.setEmail("root_admin@test.com");
        admin.setPassword(passwordEncoder.encode("Password@123"));
        admin.setRole("admin");
        admin.setEmailVerified(true);
        admin = userRepository.save(admin);
        String adminToken = jwtUtil.generateToken(admin.getUsername(), admin.getRole());

        String createPayload = objectMapper.writeValueAsString(Map.of(
                "username", "second_admin",
                "email", "second_admin@test.com",
                "password", "Secret@123",
                "fullName", "Second Admin",
                "role", "admin",
                "emailVerified", true
        ));

        // Non-admin cannot create users
        mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isForbidden());

        // Admin creates another verified Admin (public registration blocks this, admin provisioning supports it)
        mockMvc.perform(post("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.user.role").value("admin"))
                .andExpect(jsonPath("$.user.password").doesNotExist());

        // Newly created admin can immediately log in
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"second_admin\",\"password\":\"Secret@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("admin"))
                .andExpect(jsonPath("$.token").exists());

        // Admin updates student's role/verification; self-demotion rejected
        mockMvc.perform(put("/api/admin/users/" + admin.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"student\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/admin/users/" + student.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"instructor\",\"emailVerified\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("instructor"));

        // Admin deletes a user who has an existing Review without FK constraint failure
        reviewRepository.save(new Review(student, "Great platform for exams!", 5));
        mockMvc.perform(delete("/api/admin/users/" + student.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.deletionImpact.reviews").value(1));
    }

    @Test
    void examEdit_putUpdatesOptionsAndCorrectOptionsCleanly() throws Exception {
        Course course = new Course();
        course.setName("Editable Course " + System.nanoTime());
        course.setInstructor(instructor);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Question q = new Question();
        q.setQuestion("Original Question");
        q.setType("mcq");
        q.setMarks(2);
        ExamOption opt0 = new ExamOption();
        opt0.setOption_number(0);
        opt0.setAvailableOption("Old A");
        ExamOption opt1 = new ExamOption();
        opt1.setOption_number(1);
        opt1.setAvailableOption("Old B");
        q.setOptions(java.util.List.of(opt0, opt1));
        q.setCorrect_options(java.util.List.of(0));

        Exam exam = new Exam();
        exam.setTitle("Original Exam Title");
        exam.setCourse(course);
        exam.setDuration(45);
        exam.setTotalMarks(2);
        exam.setIsactive(true);
        exam.setQuestions(java.util.List.of(q));
        exam = examRepository.save(exam);

        Question savedQ = exam.getQuestions().get(0);
        String updatePayload = objectMapper.writeValueAsString(Map.of(
                "title", "Updated Exam Title",
                "duration", 60,
                "totalMarks", 5,
                "isactive", true,
                "questions", java.util.List.of(
                        Map.of(
                                "que_id", savedQ.getQue_id(),
                                "question", "Updated Question 1",
                                "type", "mcq",
                                "marks", 2,
                                "options", java.util.List.of(
                                        Map.of("option_id", savedQ.getOptions().get(0).getOption_id(), "option_number", 0, "option", "New A"),
                                        Map.of("option_id", savedQ.getOptions().get(1).getOption_id(), "option_number", 1, "option", "New B")
                                ),
                                "correct_options", java.util.List.of(1)
                        ),
                        Map.of(
                                "question", "Added Question 2",
                                "type", "multiple",
                                "marks", 3,
                                "options", java.util.List.of(
                                        Map.of("option_number", 0, "option", "Opt 1"),
                                        Map.of("option_number", 1, "option", "Opt 2")
                                ),
                                "correct_options", java.util.List.of(0, 1)
                        )
                )
        ));

        mockMvc.perform(put("/api/exams/" + exam.getExam_id())
                        .header("Authorization", "Bearer " + instructorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.questions.length()").value(2))
                .andExpect(jsonPath("$.questions[0].options[1].option").value("New B"))
                .andExpect(jsonPath("$.questions[0].correct_options[0]").value(1))
                .andExpect(jsonPath("$.questions[1].correct_options.length()").value(2));
    }
}
