package com.ExamPort.ExamPort.Service;

import com.ExamPort.ExamPort.Entity.*;
import com.ExamPort.ExamPort.Repository.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProctoringService {

    private static final Logger log = LoggerFactory.getLogger(ProctoringService.class);

    private final ExamProctoringConfigRepository configRepo;
    private final UserFaceEmbeddingRepository faceEmbeddingRepo;
    private final ProctoringSessionRepository sessionRepo;
    private final ProctoringEventRepository eventRepo;
    private final ProctorActionRepository actionRepo;
    private final ProctorAppealRepository appealRepo;
    private final Exam_repo examRepo;
    private final UserRepository userRepository;
    private final ResultRepository resultRepository;
    private final ProctoringAuthorizationService authService;
    private final ProctoringTokenService tokenService;
    private final RiskFusionService riskFusionService;
    private final ObjectMapper objectMapper;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private ProctoringBroadcastService broadcastService;

    @Value("${app.proctoring.internal-secret:}")
    private String internalSecret;

    @Value("${app.proctoring.ai.internal-url:http://localhost:8090}")
    private String aiInternalUrl;

    private final HttpClient internalHttpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public ProctoringService(
            ExamProctoringConfigRepository configRepo,
            UserFaceEmbeddingRepository faceEmbeddingRepo,
            ProctoringSessionRepository sessionRepo,
            ProctoringEventRepository eventRepo,
            ProctorActionRepository actionRepo,
            ProctorAppealRepository appealRepo,
            Exam_repo examRepo,
            UserRepository userRepository,
            ResultRepository resultRepository,
            ProctoringAuthorizationService authService,
            ProctoringTokenService tokenService,
            RiskFusionService riskFusionService,
            ObjectMapper objectMapper) {
        this.configRepo = configRepo;
        this.faceEmbeddingRepo = faceEmbeddingRepo;
        this.sessionRepo = sessionRepo;
        this.eventRepo = eventRepo;
        this.actionRepo = actionRepo;
        this.appealRepo = appealRepo;
        this.examRepo = examRepo;
        this.userRepository = userRepository;
        this.resultRepository = resultRepository;
        this.authService = authService;
        this.tokenService = tokenService;
        this.riskFusionService = riskFusionService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> serializeConfig(ExamProctoringConfig config) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (config == null) {
            map.put("proctoringEnabled", false);
            map.put("proctoringStatus", ProctoringStatus.NOT_STARTED.name());
            map.put("allowReadingAloud", false);
            map.put("requireFaceVerification", true);
            map.put("snapshotIntervalSec", 120);
            map.put("startedAt", null);
            map.put("endedAt", null);
            return map;
        }
        map.put("proctoringEnabled", config.isProctoringEnabled());
        map.put("proctoringStatus", config.getProctoringStatus() != null ? config.getProctoringStatus().name() : ProctoringStatus.NOT_STARTED.name());
        map.put("allowReadingAloud", config.isAllowReadingAloud());
        map.put("requireFaceVerification", config.isRequireFaceVerification());
        map.put("snapshotIntervalSec", config.getSnapshotIntervalSec());
        map.put("startedByUserId", config.getStartedByUserId());
        map.put("startedAt", config.getStartedAt());
        map.put("endedAt", config.getEndedAt());
        return map;
    }

    public Map<Long, ExamProctoringConfig> getConfigsMapByExamIds(Collection<Long> examIds) {
        if (examIds == null || examIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return configRepo.findByExamIdIn(examIds).stream()
                .collect(Collectors.toMap(ExamProctoringConfig::getExamId, Function.identity(), (a, b) -> a));
    }

    public Map<String, Object> getConfigMapForExam(Long examId) {
        if (examId == null) {
            return serializeConfig(null);
        }
        return serializeConfig(configRepo.findById(examId).orElse(null));
    }

    @Transactional
    public ExamProctoringConfig saveOrUpdateConfigFromPayload(Exam exam, Map<String, Object> payload) {
        if (exam == null || exam.getExam_id() <= 0 || payload == null) {
            return null;
        }
        ExamProctoringConfig config = configRepo.findById(exam.getExam_id()).orElseGet(() -> {
            ExamProctoringConfig created = new ExamProctoringConfig();
            created.setExamId(exam.getExam_id());
            return created;
        });

        boolean enabled = parseBoolean(payload.get("proctoringEnabled"), config.isProctoringEnabled());
        if (!enabled && config.getProctoringStatus() == ProctoringStatus.LIVE) {
            throw new IllegalStateException("Cannot disable proctoring while live sessions are active");
        }
        config.setProctoringEnabled(enabled);
        config.setAllowReadingAloud(parseBoolean(payload.get("allowReadingAloud"), config.isAllowReadingAloud()));
        config.setRequireFaceVerification(parseBoolean(payload.get("requireFaceVerification"), config.isRequireFaceVerification()));

        int interval = parseInt(payload.get("snapshotIntervalSec"), config.getSnapshotIntervalSec());
        config.setSnapshotIntervalSec(Math.max(30, Math.min(600, interval)));

        return configRepo.save(config);
    }

    public List<Map<String, Object>> listProctoredExamsForCaller(User caller) {
        if (caller == null) {
            throw new SecurityException("Unauthorized");
        }
        boolean isAdmin = authService.isAdmin(caller);
        boolean isInstructor = authService.isInstructor(caller);
        if (!isAdmin && !isInstructor) {
            throw new SecurityException("Only admins and instructors can view proctored exams");
        }

        List<ExamProctoringConfig> configs;
        Map<Long, Exam> examMap;

        if (isAdmin) {
            configs = configRepo.findByProctoringEnabledTrue();
            List<Long> examIds = configs.stream().map(ExamProctoringConfig::getExamId).collect(Collectors.toList());
            examMap = examIds.isEmpty()
                    ? Collections.emptyMap()
                    : examRepo.findAllById(examIds).stream()
                        .collect(Collectors.toMap(Exam::getExam_id, Function.identity()));
        } else {
            List<Exam> ownExams = examRepo.findByCourse_Instructor_Id(caller.getId());
            if (ownExams.isEmpty()) {
                return List.of();
            }
            examMap = ownExams.stream().collect(Collectors.toMap(Exam::getExam_id, Function.identity()));
            configs = configRepo.findByProctoringEnabledTrueAndExamIdIn(examMap.keySet());
        }

        if (configs.isEmpty()) {
            return List.of();
        }

        List<Long> targetExamIds = configs.stream().map(ExamProctoringConfig::getExamId).collect(Collectors.toList());
        Map<Long, long[]> statsMap = summarizeSessionsByExam(targetExamIds);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (ExamProctoringConfig cfg : configs) {
            Exam exam = examMap.get(cfg.getExamId());
            if (exam == null) {
                continue;
            }
            long[] stats = statsMap.getOrDefault(exam.getExam_id(), new long[]{0L, 0L, 0L});
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("examId", exam.getExam_id());
            item.put("title", exam.getTitle());
            item.put("duration", exam.getDuration());
            item.put("startDate", exam.getStartDate());
            item.put("startTime", exam.getStartTime());
            item.put("endDate", exam.getEndDate());
            item.put("endTime", exam.getEndTime());
            item.put("isactive", exam.isIsactive());
            if (exam.getCourse() != null) {
                item.put("courseId", exam.getCourse().getId());
                item.put("courseName", exam.getCourse().getName());
                if (exam.getCourse().getInstructor() != null) {
                    User inst = exam.getCourse().getInstructor();
                    item.put("instructorId", inst.getId());
                    item.put("instructorName", inst.getFullName() != null && !inst.getFullName().isBlank() ? inst.getFullName() : inst.getUsername());
                    item.put("instructorUsername", inst.getUsername());
                }
            }
            item.put("proctoringStatus", cfg.getProctoringStatus().name());
            item.put("allowReadingAloud", cfg.isAllowReadingAloud());
            item.put("requireFaceVerification", cfg.isRequireFaceVerification());
            item.put("startedAt", cfg.getStartedAt());
            item.put("endedAt", cfg.getEndedAt());
            item.put("totalSessions", stats[0]);
            item.put("highRiskCount", stats[1]);
            item.put("activeSessions", stats[2]);
            rows.add(item);
        }

        rows.sort(Comparator
                .comparing((Map<String, Object> m) -> !"LIVE".equals(m.get("proctoringStatus")))
                .thenComparing(m -> ((Number) m.get("examId")).longValue(), Comparator.reverseOrder()));
        return rows;
    }

    @Transactional
    public Map<String, Object> startProctoring(Long examId, User caller) {
        Exam exam = requireExam(examId);
        requireManagePermission(caller, exam);

        ExamProctoringConfig config = configRepo.findById(examId)
                .orElseThrow(() -> new IllegalStateException("Proctoring is not enabled for this exam"));
        if (!config.isProctoringEnabled()) {
            throw new IllegalStateException("Proctoring is not enabled for this exam");
        }
        if (config.getProctoringStatus() == ProctoringStatus.ENDED) {
            throw new IllegalStateException("Proctoring has already ended for this exam");
        }
        if (config.getProctoringStatus() != ProctoringStatus.LIVE) {
            config.setProctoringStatus(ProctoringStatus.LIVE);
            config.setStartedByUserId(caller.getId());
            config.setStartedAt(LocalDateTime.now());
            config = configRepo.save(config);

            recordAction(examId, null, null, caller.getId(),
                    authService.normalizeRole(caller.getRole()).toUpperCase(),
                    ProctorActionType.START_EXAM_PROCTORING, "Proctoring room opened");
            if (broadcastService != null) {
                broadcastService.broadcastExamEvent(examId, "EXAM_STATUS_CHANGED",
                        Map.of("proctoringStatus", ProctoringStatus.LIVE.name()));
            }
        }
        return serializeConfig(config);
    }

    @Transactional
    public Map<String, Object> stopProctoring(Long examId, User caller) {
        Exam exam = requireExam(examId);
        requireManagePermission(caller, exam);

        ExamProctoringConfig config = configRepo.findById(examId)
                .orElseThrow(() -> new IllegalStateException("Proctoring is not enabled for this exam"));
        if (!config.isProctoringEnabled()) {
            throw new IllegalStateException("Proctoring is not enabled for this exam");
        }
        if (config.getProctoringStatus() != ProctoringStatus.ENDED) {
            LocalDateTime now = LocalDateTime.now();
            config.setProctoringStatus(ProctoringStatus.ENDED);
            config.setEndedAt(now);
            config = configRepo.save(config);

            List<ProctoringSession> sessions = sessionRepo.findByExamIdOrderByRiskScoreDescStartedAtDesc(examId);
            List<ProctoringSession> toClose = new ArrayList<>();
            for (ProctoringSession s : sessions) {
                if (s.getStatus() == ProctoringSessionStatus.ACTIVE || s.getStatus() == ProctoringSessionStatus.PAUSED) {
                    s.setStatus(ProctoringSessionStatus.COMPLETED);
                    s.setEndedAt(now);
                    toClose.add(s);
                }
            }
            if (!toClose.isEmpty()) {
                sessionRepo.saveAll(toClose);
            }

            recordAction(examId, null, null, caller.getId(),
                    authService.normalizeRole(caller.getRole()).toUpperCase(),
                    ProctorActionType.END_EXAM_PROCTORING, "Proctoring ended by proctor");
            if (broadcastService != null) {
                broadcastService.broadcastExamEvent(examId, "EXAM_STATUS_CHANGED",
                        Map.of("proctoringStatus", ProctoringStatus.ENDED.name()));
            }
        }
        return serializeConfig(config);
    }

    public Map<String, Object> issueViewerToken(Long examId, User caller) {
        Exam exam = requireExam(examId);
        requireManagePermission(caller, exam);

        ExamProctoringConfig config = configRepo.findById(examId).orElse(null);
        if (config == null || !config.isProctoringEnabled()) {
            throw new IllegalStateException("Proctoring is not enabled for this exam");
        }
        if (config.getProctoringStatus() != ProctoringStatus.LIVE) {
            throw new IllegalStateException("Live proctoring video is only accessible while proctoring is LIVE (current: " + config.getProctoringStatus() + ")");
        }

        String normalizedRole = authService.normalizeRole(caller.getRole());
        String token = tokenService.generateLiveKitViewerToken(caller, exam, normalizedRole, 7200);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("examId", examId);
        res.put("roomName", tokenService.buildRoomName(examId));
        res.put("liveKitUrl", tokenService.getLiveKitUrl());
        res.put("token", token);
        res.put("proctoringStatus", config.getProctoringStatus().name());
        res.put("viewerRole", normalizedRole);
        return res;
    }


    @Transactional
    public Map<String, Object> startStudentSession(Long examId, User student, boolean consentAccepted) {
        if (student == null) {
            throw new SecurityException("Unauthorized");
        }
        if (!consentAccepted) {
            throw new IllegalArgumentException("Student consent must be accepted before starting a proctored exam");
        }
        Exam exam = requireExam(examId);
        if (!authService.isStudentEligibleForExam(student, exam) && !authService.isAdmin(student)) {
            throw new SecurityException("You are not enrolled or permitted for this exam");
        }
        if (!exam.isIsactive()) {
            throw new IllegalStateException("Exam is not active");
        }
        if (resultRepository.findByUserIdAndExamExamId(student.getId(), examId).isPresent()) {
            throw new IllegalStateException("You have already submitted this exam");
        }

        ExamProctoringConfig config = configRepo.findById(examId)
                .filter(ExamProctoringConfig::isProctoringEnabled)
                .orElseThrow(() -> new IllegalStateException("Proctoring is not enabled for this exam"));

        if (config.getProctoringStatus() == ProctoringStatus.ENDED) {
            throw new IllegalStateException("Proctoring has already ended for this exam");
        }

        // Option A (AI_AUTO): automatically activate live proctoring on first student check-in
        if (config.getProctoringStatus() == ProctoringStatus.NOT_STARTED) {
            config.setProctoringStatus(ProctoringStatus.LIVE);
            config.setStartedAt(LocalDateTime.now());
            config.setStartedByUserId(student.getId());
            config = configRepo.save(config);

            recordAction(examId, null, null, student.getId(), "SYSTEM_AUTO",
                    ProctorActionType.START_EXAM_PROCTORING, "Auto-activated on first student proctoring check-in");
        }

        ProctoringSession session = sessionRepo.findByExamIdAndStudentId(examId, student.getId()).orElse(null);
        if (session == null) {
            session = new ProctoringSession();
            session.setSessionUid("ps_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            session.setExamId(examId);
            session.setStudentId(student.getId());
            session.setStatus(ProctoringSessionStatus.ACTIVE);
            session.setConsentAcceptedAt(LocalDateTime.now());
            session.setLastHeartbeatAt(LocalDateTime.now());
            session = sessionRepo.save(session);
        } else {
            if (session.getStatus() == ProctoringSessionStatus.TERMINATED) {
                throw new IllegalStateException("Your proctoring session was terminated by a proctor");
            }
            if (session.getStatus() == ProctoringSessionStatus.COMPLETED) {
                session.setStatus(ProctoringSessionStatus.ACTIVE);
            }
            session.setLastHeartbeatAt(LocalDateTime.now());
            session = sessionRepo.save(session);
        }

        int tokenTtlMin = Math.max(60, exam.getDuration() + 45);
        String proctorJwt = tokenService.generateProctorAiToken(student, exam, session, tokenTtlMin);
        String liveKitToken = tokenService.generateLiveKitStudentToken(student, exam, session, tokenTtlMin);
        boolean hasFaceEnrollment = faceEmbeddingRepo.existsByUserId(student.getId());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("sessionId", session.getId());
        response.put("sessionUid", session.getSessionUid());
        response.put("examId", examId);
        response.put("status", session.getStatus().name());
        response.put("riskScore", session.getRiskScore());
        response.put("riskLevel", session.getRiskLevel().name());
        response.put("proctoringStatus", config.getProctoringStatus().name());
        response.put("proctorJwt", proctorJwt);
        response.put("aiWsUrl", tokenService.getAiWsUrl());
        response.put("liveKitUrl", tokenService.getLiveKitUrl());
        response.put("liveKitToken", liveKitToken);
        response.put("roomName", tokenService.buildRoomName(examId));
        response.put("hasFaceEnrollment", hasFaceEnrollment);
        response.put("config", serializeConfig(config));

        if (broadcastService != null) {
            broadcastService.broadcastExamEvent(examId, "SESSION_UPDATED",
                    Map.of("session", serializeSession(session, student),
                           "proctoringStatus", config.getProctoringStatus().name()));
        }
        return response;
    }

    @Transactional
    public Map<String, Object> recordStudentTelemetry(String sessionUidOrId, User student, List<Map<String, Object>> eventsPayload, boolean heartbeatOnly) {
        ProctoringSession session = resolveSession(sessionUidOrId);
        if (student == null || (!session.getStudentId().equals(student.getId()) && !authService.isAdmin(student))) {
            throw new SecurityException("You do not own this proctoring session");
        }
        if (session.getStatus() == ProctoringSessionStatus.TERMINATED) {
            throw new IllegalStateException("Proctoring session was terminated by proctor");
        }

        ExamProctoringConfig config = configRepo.findById(session.getExamId()).orElse(null);
        LocalDateTime now = LocalDateTime.now();
        session.setLastHeartbeatAt(now);

        List<Map<String, Object>> recorded = new ArrayList<>();
        RiskLevel previousRiskLevel = session.getRiskLevel();
        if (!heartbeatOnly && eventsPayload != null && !eventsPayload.isEmpty()) {
            int maxBatch = Math.min(20, eventsPayload.size());
            for (int i = 0; i < maxBatch; i++) {
                Map<String, Object> evMap = eventsPayload.get(i);
                if (evMap == null) continue;
                ProctoringEvent saved = persistNormalizedEvent(session, config, evMap, now);
                recorded.add(serializeEvent(saved));
            }
            recomputeAndSaveSessionRisk(session, config, now);
            if (broadcastService != null && !recorded.isEmpty()) {
                Map<String, Object> sessionDto = serializeSession(session, student);
                broadcastService.broadcastExamEvent(session.getExamId(), "ALERT_RECORDED",
                        Map.of("session", sessionDto, "events", recorded));
                if (previousRiskLevel == RiskLevel.LOW
                        && (session.getRiskLevel() == RiskLevel.MEDIUM || session.getRiskLevel() == RiskLevel.HIGH)) {
                    broadcastService.sendStudentCommand(student.getUsername(), "AUTO_WARNING",
                            "Multiple proctoring anomalies detected. Please keep your eyes on the exam window.",
                            Map.of("riskScore", session.getRiskScore(), "riskLevel", session.getRiskLevel().name()));
                }
            }
        } else {
            session = sessionRepo.save(session);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("sessionId", session.getId());
        res.put("sessionUid", session.getSessionUid());
        res.put("status", session.getStatus().name());
        res.put("riskScore", session.getRiskScore());
        res.put("riskLevel", session.getRiskLevel().name());
        res.put("recordedCount", recorded.size());
        res.put("events", recorded);
        return res;
    }


    @Transactional
    public Map<String, Object> ingestInternalAiEvent(String providedSecret, Map<String, Object> payload) {
        if (internalSecret == null || internalSecret.isBlank() || providedSecret == null
                || !java.security.MessageDigest.isEqual(
                        internalSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        providedSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            throw new SecurityException("Invalid internal proctoring secret");
        }
        String sessionUid = payload != null && payload.get("sessionUid") != null
                ? String.valueOf(payload.get("sessionUid"))
                : (payload != null && payload.get("session_id") != null ? String.valueOf(payload.get("session_id")) : null);
        if (sessionUid == null || sessionUid.isBlank()) {
            throw new IllegalArgumentException("sessionUid is required");
        }

        ProctoringSession session = resolveSession(sessionUid);
        ExamProctoringConfig config = configRepo.findById(session.getExamId()).orElse(null);
        LocalDateTime now = LocalDateTime.now();
        session.setLastHeartbeatAt(now);

        if (payload.get("thumbnailUrl") != null) {
            session.setLastThumbnailUrl(String.valueOf(payload.get("thumbnailUrl")));
        }

        RiskLevel previousRiskLevel = session.getRiskLevel();
        ProctoringEvent saved = persistNormalizedEvent(session, config, payload, now);
        recomputeAndSaveSessionRisk(session, config, now);

        Map<String, Object> serializedEvent = serializeEvent(saved);
        if (broadcastService != null) {
            User student = userRepository.findById(session.getStudentId()).orElse(null);
            broadcastService.broadcastExamEvent(session.getExamId(), "ALERT_RECORDED",
                    Map.of("session", serializeSession(session, student), "events", List.of(serializedEvent)));
            if (student != null) {
                String eventType = saved.getEventType();
                String urgentWarning = buildUrgentStudentWarning(eventType);
                boolean escalated = previousRiskLevel == RiskLevel.LOW
                        && (session.getRiskLevel() == RiskLevel.MEDIUM || session.getRiskLevel() == RiskLevel.HIGH);
                if (urgentWarning != null || escalated) {
                    String warningText = urgentWarning != null
                            ? urgentWarning
                            : "Proctoring alert triggered. Please ensure face visibility and follow exam rules.";
                    broadcastService.sendStudentCommand(student.getUsername(), "AUTO_WARNING",
                            warningText,
                            Map.of(
                                    "eventType", eventType,
                                    "riskScore", session.getRiskScore(),
                                    "riskLevel", session.getRiskLevel().name()));
                }
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("sessionUid", session.getSessionUid());
        res.put("examId", session.getExamId());
        res.put("riskScore", session.getRiskScore());
        res.put("riskLevel", session.getRiskLevel().name());
        res.put("event", serializedEvent);
        return res;
    }


    private String buildUrgentStudentWarning(String eventType) {
        if (eventType == null) {
            return null;
        }
        return switch (eventType.trim().toLowerCase()) {
            case "face_mismatch" ->
                "Identity warning: Your live face does not match your registered profile photo. This alert has been sent to your instructor.";
            case "face_spoof_detected" ->
                "Liveness alert detected. Ensure your real camera feed is unobstructed and facing the screen.";
            case "multiple_persons" ->
                "Multiple people detected in front of the camera. Only the enrolled candidate may be present.";
            case "prohibited_object" ->
                "Prohibited object detected near you. Clear your desk immediately.";
            case "keyword_match" ->
                "Audio violation detected: Speaking exam answers or keywords aloud is strictly prohibited.";
            case "suspicious_audio" ->
                "Voice/background audio detected during exam. Keep your testing environment silent.";
            default -> null;
        };
    }

    @Transactional
    public void markSessionCompletedForExam(Long examId, Long studentId) {
        if (examId == null || studentId == null) {
            return;
        }
        sessionRepo.findByExamIdAndStudentId(examId, studentId).ifPresent(session -> {
            if (session.getStatus() != ProctoringSessionStatus.TERMINATED) {
                session.setStatus(ProctoringSessionStatus.COMPLETED);
                session.setEndedAt(LocalDateTime.now());
                sessionRepo.save(session);
            }
        });
    }

    public Map<String, Object> getExamSessionsForProctor(Long examId, User caller) {
        Exam exam = requireExam(examId);
        requireManagePermission(caller, exam);

        ExamProctoringConfig config = configRepo.findById(examId).orElse(null);
        if (config == null || !config.isProctoringEnabled()) {
            throw new IllegalStateException("Proctoring is not enabled for this exam");
        }

        List<ProctoringSession> sessions = sessionRepo.findByExamIdOrderByRiskScoreDescStartedAtDesc(examId);
        Set<Long> studentIds = sessions.stream().map(ProctoringSession::getStudentId).collect(Collectors.toSet());
        Map<Long, User> studentMap = studentIds.isEmpty()
                ? Collections.emptyMap()
                : userRepository.findAllById(studentIds).stream()
                    .collect(Collectors.toMap(User::getId, Function.identity()));

        List<Map<String, Object>> sessionDtos = new ArrayList<>();
        for (ProctoringSession s : sessions) {
            sessionDtos.add(serializeSession(s, studentMap.get(s.getStudentId())));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("examId", examId);
        res.put("examTitle", exam.getTitle());
        res.put("proctoringStatus", config.getProctoringStatus().name());
        res.put("config", serializeConfig(config));
        res.put("sessions", sessionDtos);
        return res;
    }

    public Map<String, Object> getSessionEventsForProctor(String sessionUidOrId, User caller) {
        ProctoringSession session = resolveSession(sessionUidOrId);
        Exam exam = requireExam(session.getExamId());
        ExamProctoringConfig config = configRepo.findById(exam.getExam_id()).orElse(null);
        if (!authService.canReviewProctoringHistory(caller, exam, config)) {
            throw new SecurityException("Only admin or the owning instructor of an active/completed proctored exam can inspect session events");
        }

        User student = userRepository.findById(session.getStudentId()).orElse(null);
        List<ProctoringEvent> events = eventRepo.findBySessionIdOrderByOccurredAtDesc(session.getId());
        List<ProctorAction> actions = actionRepo.findBySessionIdOrderByCreatedAtDesc(session.getId());

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("session", serializeSession(session, student));
        res.put("events", events.stream().map(this::serializeEvent).collect(Collectors.toList()));
        res.put("actions", actions.stream().map(this::serializeAction).collect(Collectors.toList()));
        return res;
    }


    @Transactional
    public Map<String, Object> applyProctorAction(
            String sessionUidOrId,
            User caller,
            ProctorActionType actionType,
            Long eventId,
            String reason) {
        if (actionType == null) {
            throw new IllegalArgumentException("actionType is required");
        }
        ProctoringSession session = resolveSession(sessionUidOrId);
        Exam exam = requireExam(session.getExamId());
        requireManagePermission(caller, exam);

        ExamProctoringConfig config = configRepo.findById(exam.getExam_id())
                .filter(ExamProctoringConfig::isProctoringEnabled)
                .orElseThrow(() -> new IllegalStateException("Proctoring is not enabled for this exam"));

        boolean isFlagModeration = actionType == ProctorActionType.DISMISS_FLAG || actionType == ProctorActionType.CONFIRM_FLAG;
        if (isFlagModeration) {
            if (config.getProctoringStatus() == ProctoringStatus.NOT_STARTED) {
                throw new IllegalStateException("Cannot moderate flags before proctoring has started");
            }
            if (eventId == null) {
                throw new IllegalArgumentException("eventId is required when dismissing or confirming a flag");
            }
            final Long targetSessionId = session.getId();
            ProctoringEvent event = eventRepo.findById(eventId)
                    .filter(e -> e.getSessionId().equals(targetSessionId))
                    .orElseThrow(() -> new IllegalArgumentException("Event not found for this proctoring session"));

            event.setReviewStatus(actionType == ProctorActionType.DISMISS_FLAG
                    ? ProctoringReviewStatus.DISMISSED
                    : ProctoringReviewStatus.CONFIRMED);
            eventRepo.save(event);
            recomputeAndSaveSessionRisk(session, config, LocalDateTime.now());
        } else {
            if (config.getProctoringStatus() != ProctoringStatus.LIVE) {
                throw new IllegalStateException("Live proctor interventions are only allowed while proctoring is LIVE");
            }
            switch (actionType) {
                case WARN:
                    break;
                case PAUSE:
                    if (session.getStatus() == ProctoringSessionStatus.TERMINATED || session.getStatus() == ProctoringSessionStatus.COMPLETED) {
                        throw new IllegalStateException("Cannot pause a terminated or completed session");
                    }
                    session.setStatus(ProctoringSessionStatus.PAUSED);
                    session = sessionRepo.save(session);
                    break;
                case RESUME:
                    if (session.getStatus() == ProctoringSessionStatus.PAUSED) {
                        session.setStatus(ProctoringSessionStatus.ACTIVE);
                        session = sessionRepo.save(session);
                    }
                    break;
                case TERMINATE:
                    session.setStatus(ProctoringSessionStatus.TERMINATED);
                    session.setEndedAt(LocalDateTime.now());
                    session = sessionRepo.save(session);
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported session action: " + actionType);
            }
        }

        ProctorAction action = recordAction(
                exam.getExam_id(),
                session.getId(),
                eventId,
                caller.getId(),
                authService.normalizeRole(caller.getRole()).toUpperCase(),
                actionType,
                reason);

        User student = userRepository.findById(session.getStudentId()).orElse(null);
        Map<String, Object> serializedSession = serializeSession(session, student);
        Map<String, Object> serializedAction = serializeAction(action);

        if (broadcastService != null) {
            broadcastService.broadcastExamEvent(exam.getExam_id(), "PROCTOR_ACTION",
                    Map.of("session", serializedSession, "action", serializedAction));
            if (!isFlagModeration && student != null) {
                broadcastService.sendStudentCommand(student.getUsername(), actionType.name(), reason,
                        Map.of("sessionUid", session.getSessionUid(), "sessionStatus", session.getStatus().name()));
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("session", serializedSession);
        res.put("action", serializedAction);
        return res;
    }

    public Map<String, Object> getSessionReport(String sessionUidOrId, User caller) {
        ProctoringSession session = resolveSession(sessionUidOrId);
        Exam exam = requireExam(session.getExamId());

        boolean isProctor = authService.canManageExamProctoring(caller, exam);
        boolean isSelfStudent = caller != null && session.getStudentId().equals(caller.getId());
        if (!isProctor && !isSelfStudent) {
            throw new SecurityException("You are not authorized to view this proctoring report");
        }

        User student = userRepository.findById(session.getStudentId()).orElse(null);
        List<ProctoringEvent> events = eventRepo.findBySessionIdOrderByOccurredAtDesc(session.getId());
        List<ProctorAction> actions = actionRepo.findBySessionIdOrderByCreatedAtDesc(session.getId());
        ProctorAppeal appeal = appealRepo.findBySessionId(session.getId()).orElse(null);

        Map<String, Long> eventCountsByType = events.stream()
                .filter(e -> e.getReviewStatus() != ProctoringReviewStatus.DISMISSED)
                .collect(Collectors.groupingBy(ProctoringEvent::getEventType, Collectors.counting()));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("examId", exam.getExam_id());
        res.put("examTitle", exam.getTitle());
        res.put("session", serializeSession(session, student));
        res.put("eventCountsByType", eventCountsByType);
        res.put("timeline", events.stream().map(this::serializeEvent).collect(Collectors.toList()));
        res.put("actions", actions.stream().map(this::serializeAction).collect(Collectors.toList()));
        res.put("appeal", appeal != null ? serializeAppeal(appeal) : null);
        return res;
    }


    public Map<String, Object> getMyExamSessionSummary(Long examId, User student) {
        if (student == null) {
            throw new SecurityException("Unauthorized");
        }
        ExamProctoringConfig config = configRepo.findById(examId).orElse(null);
        if (config == null || !config.isProctoringEnabled()) {
            return Map.of("proctoringEnabled", false, "hasSession", false);
        }
        ProctoringSession session = sessionRepo.findByExamIdAndStudentId(examId, student.getId()).orElse(null);
        if (session == null) {
            return Map.of("proctoringEnabled", true, "hasSession", false);
        }
        ProctorAppeal appeal = appealRepo.findBySessionId(session.getId()).orElse(null);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("proctoringEnabled", true);
        res.put("hasSession", true);
        res.put("session", serializeSession(session, student));
        res.put("appeal", appeal != null ? serializeAppeal(appeal) : null);
        return res;
    }

    @Transactional
    public Map<String, Object> submitAppeal(String sessionUidOrId, User student, String appealText) {
        if (appealText == null || appealText.trim().isEmpty()) {
            throw new IllegalArgumentException("Appeal text cannot be empty");
        }
        ProctoringSession session = resolveSession(sessionUidOrId);
        if (student == null || !session.getStudentId().equals(student.getId())) {
            throw new SecurityException("Only the student who took this session can submit an appeal");
        }
        if (appealRepo.findBySessionId(session.getId()).isPresent()) {
            throw new IllegalStateException("An appeal has already been submitted for this session");
        }

        ProctorAppeal appeal = new ProctorAppeal();
        appeal.setSessionId(session.getId());
        appeal.setExamId(session.getExamId());
        appeal.setStudentId(student.getId());
        appeal.setAppealText(appealText.trim());
        appeal.setStatus(AppealStatus.PENDING);
        appeal = appealRepo.save(appeal);
        return serializeAppeal(appeal);
    }

    @Transactional
    public Map<String, Object> reviewAppeal(Long appealId, User caller, AppealStatus decision, String comment) {
        if (decision == null || decision == AppealStatus.PENDING) {
            throw new IllegalArgumentException("Decision must be APPROVED or REJECTED");
        }
        ProctorAppeal appeal = appealRepo.findById(appealId)
                .orElseThrow(() -> new IllegalArgumentException("Appeal not found"));
        Exam exam = requireExam(appeal.getExamId());
        requireManagePermission(caller, exam);

        appeal.setStatus(decision);
        appeal.setReviewedByUserId(caller.getId());
        appeal.setReviewComment(comment != null ? comment.trim() : null);
        appeal.setReviewedAt(LocalDateTime.now());
        appeal = appealRepo.save(appeal);
        return serializeAppeal(appeal);
    }

    @Transactional
    public Map<String, Object> saveFaceEmbedding(User user, List<Double> embedding, String modelName) {
        if (user == null) {
            throw new SecurityException("Unauthorized");
        }
        if (embedding == null || embedding.size() < 64) {
            throw new IllegalArgumentException("Valid face embedding vector is required");
        }
        try {
            UserFaceEmbedding entity = faceEmbeddingRepo.findByUserId(user.getId()).orElseGet(() -> {
                UserFaceEmbedding created = new UserFaceEmbedding();
                created.setUserId(user.getId());
                return created;
            });
            entity.setEmbeddingJson(objectMapper.writeValueAsString(embedding));
            entity.setModelName(modelName != null && !modelName.isBlank() ? modelName.trim() : "buffalo_s");
            entity = faceEmbeddingRepo.save(entity);

            Map<String, Object> res = new LinkedHashMap<>();
            res.put("enrolled", true);
            res.put("modelName", entity.getModelName());
            res.put("vectorLength", embedding.size());
            res.put("updatedAt", entity.getUpdatedAt());
            return res;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Could not save face embedding", e);
        }
    }

    public Map<String, Object> getFaceEmbeddingStatus(User user) {
        if (user == null) {
            throw new SecurityException("Unauthorized");
        }
        UserFaceEmbedding entity = faceEmbeddingRepo.findByUserId(user.getId()).orElse(null);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("enrolled", entity != null);
        if (entity != null) {
            res.put("modelName", entity.getModelName());
            res.put("updatedAt", entity.getUpdatedAt());
        }
        return res;
    }

    public Map<String, Object> getInternalSessionEmbedding(String providedSecret, String sessionUid) {
        if (internalSecret == null || internalSecret.isBlank() || providedSecret == null
                || !java.security.MessageDigest.isEqual(
                        internalSecret.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        providedSecret.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            throw new SecurityException("Invalid internal proctor secret");
        }

        ProctoringSession session = resolveSession(sessionUid);
        ExamProctoringConfig config = configRepo.findById(session.getExamId()).orElse(null);
        UserFaceEmbedding entity = faceEmbeddingRepo.findByUserId(session.getStudentId()).orElse(null);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("sessionUid", session.getSessionUid());
        res.put("studentId", session.getStudentId());
        res.put("allowReadingAloud", config != null && config.isAllowReadingAloud());
        res.put("enrolled", entity != null);
        if (entity != null) {
            res.put("modelName", entity.getModelName());
            try {
                List<?> parsed = objectMapper.readValue(entity.getEmbeddingJson(), List.class);
                res.put("embedding", parsed);
            } catch (Exception e) {
                res.put("embedding", Collections.emptyList());
            }
        } else {
            res.put("embedding", null);
        }
        return res;
    }

    @SuppressWarnings("unchecked")
    @Transactional
    public Map<String, Object> captureAndEnrollFaceFromImage(User user, String imageBase64) {
        if (user == null) {
            throw new SecurityException("Unauthorized");
        }
        if (imageBase64 == null || imageBase64.isBlank()) {
            throw new IllegalArgumentException("Snapshot image is required for face enrollment");
        }
        if (aiInternalUrl == null || aiInternalUrl.isBlank()) {
            throw new IllegalStateException("AI_UNAVAILABLE: Proctoring AI service URL is not configured");
        }

        try {
            String targetUrl = aiInternalUrl.replaceAll("/+$", "") + "/internal/extract-embedding";
            String payloadJson = objectMapper.writeValueAsString(Map.of("imageBase64", imageBase64.trim()));
            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(targetUrl))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payloadJson));
            if (internalSecret != null && !internalSecret.isBlank()) {
                reqBuilder.header("X-Proctor-Internal-Secret", internalSecret);
            }

            HttpResponse<String> response = internalHttpClient.send(
                    reqBuilder.build(),
                    HttpResponse.BodyHandlers.ofString());

            int status = response.statusCode();
            Map<String, Object> parsedBody = Collections.emptyMap();
            if (response.body() != null && !response.body().isBlank()) {
                try {
                    parsedBody = objectMapper.readValue(response.body(), Map.class);
                } catch (Exception ignored) {
                    parsedBody = Collections.emptyMap();
                }
            }

            if (status == 400) {
                String detail = parsedBody.get("detail") != null
                        ? String.valueOf(parsedBody.get("detail"))
                        : "No clear face detected in the photo";
                throw new IllegalArgumentException(detail);
            }
            if (status >= 500) {
                String detail = parsedBody.get("detail") != null
                        ? String.valueOf(parsedBody.get("detail"))
                        : "AI face extraction engine is currently unavailable";
                throw new IllegalStateException("AI_UNAVAILABLE: " + detail);
            }
            if (status < 200 || status >= 300) {
                throw new IllegalStateException("Face enrollment service returned status " + status);
            }

            Object rawVec = parsedBody.get("embedding");
            if (!(rawVec instanceof List)) {
                throw new IllegalArgumentException("No face embedding returned by AI extractor");
            }
            List<Double> embedding = ((List<?>) rawVec).stream()
                    .filter(Number.class::isInstance)
                    .map(v -> ((Number) v).doubleValue())
                    .toList();
            String modelName = parsedBody.get("modelName") != null
                    ? String.valueOf(parsedBody.get("modelName"))
                    : "buffalo_s";

            Map<String, Object> saved = saveFaceEmbedding(user, embedding, modelName);
            saved.put("livenessScore", parsedBody.get("livenessScore"));
            saved.put("detScore", parsedBody.get("detScore"));
            return saved;
        } catch (IllegalArgumentException | SecurityException e) {
            throw e;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("Proctoring AI face extraction call failed (target={}): {}", aiInternalUrl, e.toString());
            throw new IllegalStateException("AI_UNAVAILABLE: Proctoring AI extraction service is unreachable right now", e);
        }
    }


    @Transactional
    public void deleteExamProctoringData(Long examId) {
        if (examId == null) {
            return;
        }
        try {
            appealRepo.deleteByExamId(examId);
            actionRepo.deleteByExamId(examId);
            List<ProctoringSession> sessions = sessionRepo.findByExamIdOrderByRiskScoreDescStartedAtDesc(examId);
            if (!sessions.isEmpty()) {
                List<Long> sessionIds = sessions.stream().map(ProctoringSession::getId).collect(Collectors.toList());
                eventRepo.deleteBySessionIdIn(sessionIds);
                sessionRepo.deleteByExamId(examId);
            }
            configRepo.deleteById(examId);
        } catch (Exception ex) {
            log.warn("Error cleaning proctoring data for exam {}: {}", examId, ex.getMessage());
        }
    }

    private ProctoringEvent persistNormalizedEvent(
            ProctoringSession session,
            ExamProctoringConfig config,
            Map<String, Object> raw,
            LocalDateTime now) {
        String eventType = String.valueOf(raw.getOrDefault("eventType", raw.getOrDefault("event_type", "unknown"))).trim();
        String module = String.valueOf(raw.getOrDefault("module", "behavioral")).trim();
        double confidence = parseDouble(raw.get("confidence"), 1.0);
        confidence = Math.max(0.1, Math.min(1.0, confidence));
        String severity = String.valueOf(raw.getOrDefault("severity", inferSeverity(eventType))).trim().toLowerCase();
        String evidenceUrl = raw.get("evidenceUrl") != null
                ? String.valueOf(raw.get("evidenceUrl"))
                : (raw.get("evidence_url") != null ? String.valueOf(raw.get("evidence_url")) : null);

        if ("tab_switch".equalsIgnoreCase(eventType) || "fullscreen_exit".equalsIgnoreCase(eventType)) {
            session.setTabSwitchCount(session.getTabSwitchCount() + 1);
        }

        String detailsJson = null;
        if (raw.get("details") != null) {
            try {
                detailsJson = raw.get("details") instanceof String
                        ? (String) raw.get("details")
                        : objectMapper.writeValueAsString(raw.get("details"));
            } catch (Exception ignored) {
                detailsJson = null;
            }
        }

        ProctoringEvent event = new ProctoringEvent();
        event.setEventUid("evt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        event.setSessionId(session.getId());
        event.setModule(module.length() > 32 ? module.substring(0, 32) : module);
        event.setEventType(eventType.length() > 64 ? eventType.substring(0, 64) : eventType);
        event.setConfidence(confidence);
        event.setSeverity(severity);
        event.setWeightApplied(riskFusionService.resolveWeight(eventType, config));
        event.setEvidenceUrl(evidenceUrl);
        event.setDetailsJson(detailsJson);
        event.setReviewStatus(ProctoringReviewStatus.ACTIVE);
        event.setOccurredAt(now);
        return eventRepo.save(event);
    }

    private void recomputeAndSaveSessionRisk(ProctoringSession session, ExamProctoringConfig config, LocalDateTime now) {
        List<ProctoringEvent> activeEvents = eventRepo.findBySessionIdAndReviewStatusNotOrderByOccurredAtAsc(
                session.getId(), ProctoringReviewStatus.DISMISSED);
        int score = riskFusionService.computeRiskScore(activeEvents, config, now);
        session.setRiskScore(score);
        session.setRiskLevel(riskFusionService.toRiskLevel(score));
        session.setActiveAlertCount(activeEvents.size());
        sessionRepo.save(session);
    }

    private ProctorAction recordAction(
            Long examId,
            Long sessionId,
            Long eventId,
            Long actorId,
            String actorRole,
            ProctorActionType type,
            String reason) {
        ProctorAction action = new ProctorAction();
        action.setExamId(examId);
        action.setSessionId(sessionId);
        action.setEventId(eventId);
        action.setActedByUserId(actorId);
        action.setActedByRole(actorRole);
        action.setActionType(type);
        action.setReason(reason != null && reason.length() > 500 ? reason.substring(0, 500) : reason);
        return actionRepo.save(action);
    }

    private Map<Long, long[]> summarizeSessionsByExam(List<Long> examIds) {
        if (examIds == null || examIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, long[]> map = new HashMap<>();
        for (Object[] row : sessionRepo.summarizeByExamIds(examIds)) {
            if (row != null && row.length >= 4 && row[0] instanceof Number) {
                long examId = ((Number) row[0]).longValue();
                long total = row[1] instanceof Number ? ((Number) row[1]).longValue() : 0L;
                long high = row[2] instanceof Number ? ((Number) row[2]).longValue() : 0L;
                long active = row[3] instanceof Number ? ((Number) row[3]).longValue() : 0L;
                map.put(examId, new long[]{total, high, active});
            }
        }
        return map;
    }

    private Exam requireExam(Long examId) {
        return examRepo.findById(examId)
                .orElseThrow(() -> new IllegalArgumentException("Exam not found: " + examId));
    }

    private void requireManagePermission(User caller, Exam exam) {
        if (!authService.canManageExamProctoring(caller, exam)) {
            throw new SecurityException("Only admin or the course instructor of this exam can access proctoring");
        }
    }

    private ProctoringSession resolveSession(String sessionUidOrId) {
        if (sessionUidOrId == null || sessionUidOrId.isBlank()) {
            throw new IllegalArgumentException("Session identifier is required");
        }
        String trimmed = sessionUidOrId.trim();
        Optional<ProctoringSession> byUid = sessionRepo.findBySessionUid(trimmed);
        if (byUid.isPresent()) {
            return byUid.get();
        }
        try {
            long numericId = Long.parseLong(trimmed);
            return sessionRepo.findById(numericId)
                    .orElseThrow(() -> new IllegalArgumentException("Proctoring session not found: " + trimmed));
        } catch (NumberFormatException ignored) {
            throw new IllegalArgumentException("Proctoring session not found: " + trimmed);
        }
    }

    private Map<String, Object> serializeSession(ProctoringSession s, User student) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("sessionUid", s.getSessionUid());
        m.put("examId", s.getExamId());
        m.put("studentId", s.getStudentId());
        if (student != null) {
            m.put("studentUsername", student.getUsername());
            m.put("studentName", student.getFullName() != null && !student.getFullName().isBlank() ? student.getFullName() : student.getUsername());
            m.put("studentEmail", student.getEmail());
        }
        m.put("status", s.getStatus().name());
        m.put("riskScore", s.getRiskScore());
        m.put("riskLevel", s.getRiskLevel().name());
        m.put("tabSwitchCount", s.getTabSwitchCount());
        m.put("activeAlertCount", s.getActiveAlertCount());
        m.put("lastThumbnailUrl", s.getLastThumbnailUrl());
        m.put("lastHeartbeatAt", s.getLastHeartbeatAt());
        m.put("startedAt", s.getStartedAt());
        m.put("endedAt", s.getEndedAt());
        return m;
    }

    private Map<String, Object> serializeEvent(ProctoringEvent e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("eventUid", e.getEventUid());
        m.put("sessionId", e.getSessionId());
        m.put("module", e.getModule());
        m.put("eventType", e.getEventType());
        m.put("confidence", e.getConfidence());
        m.put("severity", e.getSeverity());
        m.put("weightApplied", e.getWeightApplied());
        m.put("evidenceUrl", e.getEvidenceUrl());
        m.put("detailsJson", e.getDetailsJson());
        m.put("reviewStatus", e.getReviewStatus().name());
        m.put("occurredAt", e.getOccurredAt());
        return m;
    }

    private Map<String, Object> serializeAction(ProctorAction a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("examId", a.getExamId());
        m.put("sessionId", a.getSessionId());
        m.put("eventId", a.getEventId());
        m.put("actedByUserId", a.getActedByUserId());
        m.put("actedByRole", a.getActedByRole());
        m.put("actionType", a.getActionType().name());
        m.put("reason", a.getReason());
        m.put("createdAt", a.getCreatedAt());
        return m;
    }

    private Map<String, Object> serializeAppeal(ProctorAppeal appeal) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", appeal.getId());
        m.put("sessionId", appeal.getSessionId());
        m.put("examId", appeal.getExamId());
        m.put("studentId", appeal.getStudentId());
        m.put("appealText", appeal.getAppealText());
        m.put("status", appeal.getStatus().name());
        m.put("reviewedByUserId", appeal.getReviewedByUserId());
        m.put("reviewComment", appeal.getReviewComment());
        m.put("createdAt", appeal.getCreatedAt());
        m.put("reviewedAt", appeal.getReviewedAt());
        return m;
    }

    private static String inferSeverity(String eventType) {
        String key = eventType != null ? eventType.trim().toLowerCase() : "";
        if ("face_mismatch".equals(key) || "face_spoof_detected".equals(key)
                || "multiple_persons".equals(key) || "prohibited_object".equals(key)) {
            return "high";
        }
        if ("face_not_visible".equals(key) || "keyword_match".equals(key) || "suspicious_audio".equals(key)
                || "screen_share_stopped".equals(key) || "screen_share_denied".equals(key)
                || "multi_monitor_hint".equals(key)) {
            return "medium";
        }
        return "low";
    }

    private static boolean parseBoolean(Object val, boolean fallback) {
        if (val instanceof Boolean) return (Boolean) val;
        if (val instanceof String) return Boolean.parseBoolean(((String) val).trim());
        return fallback;
    }

    private static int parseInt(Object val, int fallback) {
        if (val instanceof Number) return ((Number) val).intValue();
        if (val instanceof String) {
            try {
                return Integer.parseInt(((String) val).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

    private static double parseDouble(Object val, double fallback) {
        if (val instanceof Number) return ((Number) val).doubleValue();
        if (val instanceof String) {
            try {
                return Double.parseDouble(((String) val).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
