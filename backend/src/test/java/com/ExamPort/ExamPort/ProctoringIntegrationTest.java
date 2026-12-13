package com.ExamPort.ExamPort;

import com.ExamPort.ExamPort.Config.ProctoringWebSocketAuthInterceptor;
import com.ExamPort.ExamPort.Entity.*;
import com.ExamPort.ExamPort.Repository.*;
import com.ExamPort.ExamPort.Security.JwtUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.InetSocketAddress;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.sun.net.httpserver.HttpServer;
import org.springframework.test.util.ReflectionTestUtils;
import com.ExamPort.ExamPort.Service.ProctoringBroadcastService;
import com.ExamPort.ExamPort.Service.ProctoringService;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProctoringIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private CourseRepository courseRepository;
    @Autowired private Exam_repo examRepository;
    @Autowired private EnrollmentRepository enrollmentRepository;
    @Autowired private ResultRepository resultRepository;
    @Autowired private ExamProctoringConfigRepository proctoringConfigRepository;
    @Autowired private UserFaceEmbeddingRepository faceEmbeddingRepository;
    @Autowired private ProctoringSessionRepository proctoringSessionRepository;
    @Autowired private ProctoringEventRepository proctoringEventRepository;
    @Autowired private ProctorActionRepository proctorActionRepository;
    @Autowired private ProctorAppealRepository proctorAppealRepository;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ProctoringWebSocketAuthInterceptor stompAuthInterceptor;
    @Autowired private ProctoringService proctoringService;

    private User admin;
    private User instructorOwner;
    private User otherInstructor;
    private User student;
    private Exam proctoredExam;

    private String adminToken;
    private String ownerToken;
    private String otherToken;
    private String studentToken;

    @BeforeEach
    void setUp() {
        proctorAppealRepository.deleteAll();
        proctorActionRepository.deleteAll();
        proctoringEventRepository.deleteAll();
        proctoringSessionRepository.deleteAll();
        proctoringConfigRepository.deleteAll();
        faceEmbeddingRepository.deleteAll();
        resultRepository.deleteAll();
        enrollmentRepository.deleteAll();
        examRepository.deleteAll();
        courseRepository.deleteAll();
        userRepository.deleteAll();

        admin = createUser("proc_admin", "proc_admin@test.com", "admin");
        instructorOwner = createUser("proc_inst1", "proc_inst1@test.com", "instructor");
        otherInstructor = createUser("proc_inst2", "proc_inst2@test.com", "instructor");
        student = createUser("proc_stu1", "proc_stu1@test.com", "student");

        adminToken = jwtUtil.generateToken(admin.getUsername(), admin.getRole());
        ownerToken = jwtUtil.generateToken(instructorOwner.getUsername(), instructorOwner.getRole());
        otherToken = jwtUtil.generateToken(otherInstructor.getUsername(), otherInstructor.getRole());
        studentToken = jwtUtil.generateToken(student.getUsername(), student.getRole());

        Course course = new Course();
        course.setName("Proctored Systems Course");
        course.setInstructor(instructorOwner);
        course.setVisibility(CourseVisibility.PUBLIC);
        course.setPricing(CoursePricing.FREE);
        course = courseRepository.save(course);

        Enrollment enrollment = new Enrollment(student, course, EnrollmentStatus.ENROLLED);
        enrollmentRepository.save(enrollment);

        Exam exam = new Exam();
        exam.setTitle("System Design End-Sem Proctored Exam");
        exam.setCourse(course);
        exam.setDuration(60);
        exam.setIsactive(true);
        exam.setStartDate("2026-12-01");
        exam.setStartTime("09:00");
        exam.setEndDate("2026-12-31");
        exam.setEndTime("23:59");
        proctoredExam = examRepository.save(exam);

        ExamProctoringConfig cfg = new ExamProctoringConfig();
        cfg.setExamId(proctoredExam.getExam_id());
        cfg.setProctoringEnabled(true);
        cfg.setAllowReadingAloud(false);
        cfg.setRequireFaceVerification(true);
        proctoringConfigRepository.save(cfg);
    }

    private User createUser(String username, String email, String role) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode("Password@123"));
        u.setRole(role);
        u.setEmailVerified(true);
        u.setFullName(username.toUpperCase());
        return userRepository.save(u);
    }

    @Test
    void examCreationWithProctoringConfigPersistsConfigAndIsScopedByOwnership() throws Exception {
        Course ownerCourse = courseRepository.findAll().get(0);
        Map<String, Object> qOpt1 = Map.of("option", "Option A", "option_number", 0);
        Map<String, Object> qOpt2 = Map.of("option", "Option B", "option_number", 1);
        Map<String, Object> question = Map.of(
                "question", "What provides fault isolation?",
                "type", "mcq",
                "marks", 5,
                "options", List.of(qOpt1, qOpt2),
                "correct_options", List.of(0)
        );
        Map<String, Object> examPayload = new HashMap<>();
        examPayload.put("title", "Created Proctored Quiz");
        examPayload.put("duration", 45);
        examPayload.put("isactive", true);
        examPayload.put("course", Map.of("id", ownerCourse.getId()));
        examPayload.put("questions", List.of(question));
        examPayload.put("proctoringConfig", Map.of(
                "proctoringEnabled", true,
                "allowReadingAloud", true,
                "requireFaceVerification", true
        ));

        MvcResult createRes = mockMvc.perform(post("/api/exams")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(examPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proctoringConfig.proctoringEnabled").value(true))
                .andExpect(jsonPath("$.proctoringConfig.allowReadingAloud").value(true))
                .andReturn();

        long createdId = objectMapper.readTree(createRes.getResponse().getContentAsString()).get("examId").asLong();

        // Owner sees both exams; unrelated instructor sees none; admin sees both
        mockMvc.perform(get("/api/proctoring/exams").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        mockMvc.perform(get("/api/proctoring/exams").header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/api/proctoring/exams").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Unrelated instructor is blocked from accessing created exam sessions/controls
        mockMvc.perform(get("/api/proctoring/exams/" + createdId + "/sessions")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void proctoringLiveLifecycleEnforcesRbacAutoActivationAndRiskRecalculation() throws Exception {
        long examId = proctoredExam.getExam_id();

        // Viewer token is rejected before proctoring becomes LIVE
        mockMvc.perform(get("/api/proctoring/exams/" + examId + "/viewer-token")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict());

        // Student cannot start without consent
        mockMvc.perform(post("/api/proctoring/exams/" + examId + "/session/start")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consentAccepted\": false}"))
                .andExpect(status().isBadRequest());

        // Student accepts consent -> auto-transitions exam proctoringStatus to LIVE
        MvcResult startRes = mockMvc.perform(post("/api/proctoring/exams/" + examId + "/session/start")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consentAccepted\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proctoringStatus").value("LIVE"))
                .andExpect(jsonPath("$.liveKitToken").isNotEmpty())
                .andExpect(jsonPath("$.proctorJwt").isNotEmpty())
                .andReturn();

        JsonNode startJson = objectMapper.readTree(startRes.getResponse().getContentAsString());
        String sessionUid = startJson.get("sessionUid").asText();
        String studentLkJwt = startJson.get("liveKitToken").asText();

        // Verify student LiveKit grants allow publish ONLY (cannot spy on peers)
        JsonNode studentClaims = decodeJwtPayload(studentLkJwt);
        assertTrue(studentClaims.get("video").get("canPublish").asBoolean());
        assertFalse(studentClaims.get("video").get("canSubscribe").asBoolean());

        // Owning instructor AND Admin can now acquire viewer tokens; other instructor & student get 403
        MvcResult ownerViewerRes = mockMvc.perform(get("/api/proctoring/exams/" + examId + "/viewer-token")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.proctoringStatus").value("LIVE"))
                .andReturn();
        JsonNode viewerClaims = decodeJwtPayload(
                objectMapper.readTree(ownerViewerRes.getResponse().getContentAsString()).get("token").asText());
        assertFalse(viewerClaims.get("video").get("canPublish").asBoolean());
        assertTrue(viewerClaims.get("video").get("canSubscribe").asBoolean());

        mockMvc.perform(get("/api/proctoring/exams/" + examId + "/viewer-token")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/proctoring/exams/" + examId + "/viewer-token")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/proctoring/exams/" + examId + "/viewer-token")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isForbidden());

        // Student sends behavioral telemetry
        mockMvc.perform(post("/api/proctoring/sessions/" + sessionUid + "/telemetry")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "events", List.of(
                                        Map.of("module", "behavioral", "eventType", "tab_switch", "confidence", 1.0, "severity", "medium"),
                                        Map.of("module", "computer_vision", "eventType", "looking_away", "confidence", 0.9, "severity", "low"),
                                        Map.of("module", "browser", "eventType", "screen_share_stopped", "confidence", 1.0, "severity", "medium")
                                )
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recordedCount").value(3));

        // Unauthenticated internal AI event must fail 403
        mockMvc.perform(post("/api/proctoring/internal/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sessionUid", sessionUid,
                                "module", "computer_vision",
                                "eventType", "face_mismatch",
                                "confidence", 0.95
                        ))))
                .andExpect(status().isForbidden());

        // Valid internal AI event elevates score cleanly
        MvcResult aiRes = mockMvc.perform(post("/api/proctoring/internal/events")
                        .header("X-Proctor-Internal-Secret", "test-proctor-internal-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sessionUid", sessionUid,
                                "module", "computer_vision",
                                "eventType", "prohibited_object",
                                "confidence", 0.96,
                                "severity", "high",
                                "evidenceUrl", "https://blob.example/evidence.jpg"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riskScore").isNumber())
                .andReturn();

        JsonNode aiJson = objectMapper.readTree(aiRes.getResponse().getContentAsString());
        int scoreBeforeDismiss = aiJson.get("riskScore").asInt();
        long eventId = aiJson.get("event").get("id").asLong();
        assertTrue(scoreBeforeDismiss >= 30);

        // Owning instructor dismisses the AI flag -> risk score immediately decreases
        MvcResult dismissRes = mockMvc.perform(post("/api/proctoring/sessions/" + sessionUid + "/actions")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "actionType", "DISMISS_FLAG",
                                "eventId", eventId,
                                "reason", "Verified false positive"
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        int scoreAfterDismiss = objectMapper.readTree(dismissRes.getResponse().getContentAsString())
                .get("session").get("riskScore").asInt();
        assertTrue(scoreAfterDismiss < scoreBeforeDismiss, "Dismissing flag must reduce risk score");

        // Admin pauses and resumes, then terminates; student submits appeal and Admin approves
        mockMvc.perform(post("/api/proctoring/sessions/" + sessionUid + "/actions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"PAUSE\",\"reason\":\"Checking desk\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.status").value("PAUSED"));

        mockMvc.perform(post("/api/proctoring/sessions/" + sessionUid + "/actions")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"TERMINATE\",\"reason\":\"Confirmed aid\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.status").value("TERMINATED"));

        MvcResult appealRes = mockMvc.perform(post("/api/proctoring/sessions/" + sessionUid + "/appeals")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appealText\":\"Webcam slipped off monitor mount.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        long appealId = objectMapper.readTree(appealRes.getResponse().getContentAsString()).get("id").asLong();

        // Other instructor cannot review the appeal
        mockMvc.perform(post("/api/proctoring/appeals/" + appealId + "/review")
                        .header("Authorization", "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewComment\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        // Admin approves the appeal
        mockMvc.perform(post("/api/proctoring/appeals/" + appealId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"APPROVED\",\"reviewComment\":\"Accepted hardware explanation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // Student's own my-session summary reflects terminated status and approved appeal
        mockMvc.perform(get("/api/proctoring/exams/" + examId + "/my-session")
                        .header("Authorization", "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasSession").value(true))
                .andExpect(jsonPath("$.session.status").value("TERMINATED"))
                .andExpect(jsonPath("$.appeal.status").value("APPROVED"));
    }

    @Test
    void stompInterceptorEnforcesJwtAndStrictExamOwnership() throws Exception {
        long examId = proctoredExam.getExam_id();
        String examTopic = "/topic/proctor/exam/" + examId;
        MessageChannel dummyChannel = (message, timeout) -> true;

        // 1. Missing / invalid JWT must fail CONNECT
        StompHeaderAccessor noAuthConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        assertThrows(AccessDeniedException.class,
                () -> stompAuthInterceptor.preSend(MessageBuilder.createMessage(new byte[0], noAuthConnect.getMessageHeaders()), dummyChannel));

        // 2. Valid owner cannot subscribe to live topic while proctoring is NOT_STARTED
        StompHeaderAccessor ownerConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        ownerConnect.setNativeHeader("Authorization", "Bearer " + ownerToken);
        ownerConnect.setLeaveMutable(true);
        Message<?> authedOwnerConnect = stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], ownerConnect.getMessageHeaders()), dummyChannel);
        java.security.Principal ownerPrincipal = StompHeaderAccessor.wrap(authedOwnerConnect).getUser();
        assertNotNull(ownerPrincipal);

        StompHeaderAccessor subBeforeLive = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        subBeforeLive.setUser(ownerPrincipal);
        subBeforeLive.setDestination(examTopic);
        assertThrows(AccessDeniedException.class,
                () -> stompAuthInterceptor.preSend(MessageBuilder.createMessage(new byte[0], subBeforeLive.getMessageHeaders()), dummyChannel));

        // 3. Student starts proctored session -> exam becomes LIVE
        mockMvc.perform(post("/api/proctoring/exams/" + examId + "/session/start")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consentAccepted\": true}"))
                .andExpect(status().isOk());

        // 4. Now Admin & Owning Instructor can subscribe to /topic/proctor/exam/{examId}
        assertDoesNotThrow(() -> stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], subBeforeLive.getMessageHeaders()), dummyChannel));

        StompHeaderAccessor adminConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        adminConnect.setNativeHeader("Authorization", "Bearer " + adminToken);
        adminConnect.setLeaveMutable(true);
        java.security.Principal adminPrincipal = StompHeaderAccessor.wrap(stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], adminConnect.getMessageHeaders()), dummyChannel)).getUser();
        StompHeaderAccessor adminSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        adminSub.setUser(adminPrincipal);
        adminSub.setDestination(examTopic);
        assertDoesNotThrow(() -> stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], adminSub.getMessageHeaders()), dummyChannel));

        // 5. Unrelated instructor & student are strictly rejected from /topic/proctor/exam/{examId}
        StompHeaderAccessor otherConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        otherConnect.setNativeHeader("Authorization", "Bearer " + otherToken);
        otherConnect.setLeaveMutable(true);
        java.security.Principal otherPrincipal = StompHeaderAccessor.wrap(stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], otherConnect.getMessageHeaders()), dummyChannel)).getUser();
        StompHeaderAccessor otherSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        otherSub.setUser(otherPrincipal);
        otherSub.setDestination(examTopic);
        assertThrows(AccessDeniedException.class,
                () -> stompAuthInterceptor.preSend(MessageBuilder.createMessage(new byte[0], otherSub.getMessageHeaders()), dummyChannel));

        // 6. Student can subscribe to their private command queue, not exam room feed
        StompHeaderAccessor stuConnect = StompHeaderAccessor.create(StompCommand.CONNECT);
        stuConnect.setNativeHeader("Authorization", "Bearer " + studentToken);
        stuConnect.setLeaveMutable(true);
        java.security.Principal stuPrincipal = StompHeaderAccessor.wrap(stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], stuConnect.getMessageHeaders()), dummyChannel)).getUser();
        StompHeaderAccessor stuExamSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        stuExamSub.setUser(stuPrincipal);
        stuExamSub.setDestination(examTopic);
        assertThrows(AccessDeniedException.class,
                () -> stompAuthInterceptor.preSend(MessageBuilder.createMessage(new byte[0], stuExamSub.getMessageHeaders()), dummyChannel));

        StompHeaderAccessor stuCmdSub = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        stuCmdSub.setUser(stuPrincipal);
        stuCmdSub.setDestination("/user/queue/proctor-commands");
        assertDoesNotThrow(() -> stompAuthInterceptor.preSend(
                MessageBuilder.createMessage(new byte[0], stuCmdSub.getMessageHeaders()), dummyChannel));
    }

    @Test
    void faceCaptureProxyAndInternalEmbeddingLookupWorkEndToEnd() throws Exception {
        long examId = proctoredExam.getExam_id();
        MvcResult sessionRes = mockMvc.perform(post("/api/proctoring/exams/" + examId + "/session/start")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consentAccepted\": true}"))
                .andExpect(status().isOk())
                .andReturn();
        String sessionUid = objectMapper.readTree(sessionRes.getResponse().getContentAsString())
                .get("sessionUid").asText();

        // 1. Internal embedding endpoint rejects missing secret with 403
        mockMvc.perform(get("/api/proctoring/internal/sessions/" + sessionUid + "/embedding"))
                .andExpect(status().isForbidden());

        // 2. Capture endpoint rejects empty photo with 400
        mockMvc.perform(post("/api/proctoring/face-enrollment/capture")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"imageBase64\":\"\"}"))
                .andExpect(status().isBadRequest());

        // 3. Proxy to embedded mock proctoring-ai HTTP server saves 512-d embedding and exposes it internally
        List<Double> mockVec = new ArrayList<>();
        for (int i = 0; i < 512; i++) {
            mockVec.add(0.04);
        }
        HttpServer mockAi = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockAi.createContext("/internal/extract-embedding", exchange -> {
            String secretHeader = exchange.getRequestHeaders().getFirst("X-Proctor-Internal-Secret");
            if (!"test-proctor-internal-secret".equals(secretHeader)) {
                exchange.sendResponseHeaders(403, -1);
                exchange.close();
                return;
            }
            byte[] resp = objectMapper.writeValueAsBytes(Map.of(
                    "detected", true,
                    "faceCount", 1,
                    "embedding", mockVec,
                    "modelName", "buffalo_s",
                    "livenessScore", 0.92
            ));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        mockAi.start();
        Object originalUrl = ReflectionTestUtils.getField(proctoringService, "aiInternalUrl");
        try {
            ReflectionTestUtils.setField(proctoringService, "aiInternalUrl",
                    "http://127.0.0.1:" + mockAi.getAddress().getPort());

            mockMvc.perform(post("/api/proctoring/face-enrollment/capture")
                            .header("Authorization", "Bearer " + studentToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"imageBase64\":\"data:image/jpeg;base64,AAAA\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enrolled").value(true))
                    .andExpect(jsonPath("$.vectorLength").value(512))
                    .andExpect(jsonPath("$.modelName").value("buffalo_s"));

            mockMvc.perform(get("/api/proctoring/internal/sessions/" + sessionUid + "/embedding")
                            .header("X-Proctor-Internal-Secret", "test-proctor-internal-secret"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.enrolled").value(true))
                    .andExpect(jsonPath("$.embedding.length()").value(512))
                    .andExpect(jsonPath("$.modelName").value("buffalo_s"));
        } finally {
            ReflectionTestUtils.setField(proctoringService, "aiInternalUrl", originalUrl);
            mockAi.stop(0);
        }
    }

    @Test
    void keywordMatchAndFaceMismatchAlwaysWarnStudentAndAlertInstructor() throws Exception {
        long examId = proctoredExam.getExam_id();
        MvcResult sessionRes = mockMvc.perform(post("/api/proctoring/exams/" + examId + "/session/start")
                        .header("Authorization", "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consentAccepted\": true}"))
                .andExpect(status().isOk())
                .andReturn();
        String sessionUid = objectMapper.readTree(sessionRes.getResponse().getContentAsString())
                .get("sessionUid").asText();

        List<String> sentCommands = new ArrayList<>();
        List<String> broadcastCategories = new ArrayList<>();
        Object originalBroadcast = ReflectionTestUtils.getField(proctoringService, "broadcastService");
        ProctoringBroadcastService recordingBroadcast = new ProctoringBroadcastService() {
            @Override
            public void broadcastExamEvent(Long eId, String eventCategory, Map<String, Object> payload) {
                broadcastCategories.add(eventCategory);
            }

            @Override
            public void sendStudentCommand(String studentUsername, String commandType, String reason, Map<String, Object> metadata) {
                sentCommands.add(studentUsername + ":" + commandType + ":" + String.valueOf(metadata.get("eventType")));
            }
        };

        try {
            ReflectionTestUtils.setField(proctoringService, "broadcastService", recordingBroadcast);

            // Single keyword_match adds weight 20 (stays LOW) yet STILL pushes immediate AUTO_WARNING to student
            mockMvc.perform(post("/api/proctoring/internal/events")
                            .header("X-Proctor-Internal-Secret", "test-proctor-internal-secret")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "sessionUid", sessionUid,
                                    "module", "audio",
                                    "eventType", "keyword_match",
                                    "confidence", 0.9,
                                    "severity", "medium"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.riskLevel").value("LOW"));

            // Identity face mismatch warns student & broadcasts instructor alert immediately
            mockMvc.perform(post("/api/proctoring/internal/events")
                            .header("X-Proctor-Internal-Secret", "test-proctor-internal-secret")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "sessionUid", sessionUid,
                                    "module", "computer_vision",
                                    "eventType", "face_mismatch",
                                    "confidence", 0.95,
                                    "severity", "high"
                            ))))
                    .andExpect(status().isOk());

            // Behavioral telemetry accepts navigation_attempt, partial_screen_denied, and face_missing_auto_submit
            mockMvc.perform(post("/api/proctoring/sessions/" + sessionUid + "/telemetry")
                            .header("Authorization", "Bearer " + studentToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "events", List.of(
                                            Map.of("module", "browser", "eventType", "navigation_attempt", "severity", "medium"),
                                            Map.of("module", "browser", "eventType", "partial_screen_denied", "severity", "medium"),
                                            Map.of("module", "computer_vision", "eventType", "face_missing_auto_submit", "severity", "high")
                                    )
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recordedCount").value(3));

            assertEquals(3, broadcastCategories.size());
            assertTrue(sentCommands.contains("proc_stu1:AUTO_WARNING:keyword_match"));
            assertTrue(sentCommands.contains("proc_stu1:AUTO_WARNING:face_mismatch"));
        } finally {
            ReflectionTestUtils.setField(proctoringService, "broadcastService", originalBroadcast);
        }
    }

    private JsonNode decodeJwtPayload(String jwt) throws Exception {
        String[] parts = jwt.split("\\.");
        byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
        return objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
    }
}
