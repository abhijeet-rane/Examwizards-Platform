package com.ExamPort.ExamPort.Service;

import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.ProctoringSession;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Security.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mints short-lived HS256 JWTs for:
 * 1) Student direct WSS authentication against the dedicated Python AI service (proctorJwt)
 * 2) Scoped LiveKit WebRTC room access (student publish-only, Admin/owning-Instructor subscribe-only)
 */
@Service
public class ProctoringTokenService {

    private static final Base64.Encoder BASE64_URL = Base64.getUrlEncoder().withoutPadding();

    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    @Value("${app.proctoring.ai.ws-url:ws://localhost:8090/ws/proctor}")
    private String aiWsUrl;

    @Value("${app.proctoring.livekit.url:ws://localhost:7880}")
    private String liveKitUrl;

    @Value("${app.proctoring.livekit.api-key:devkey}")
    private String liveKitApiKey;

    @Value("${app.proctoring.livekit.api-secret:devsecret-examwizards-local-livekit-32bytes}")
    private String liveKitApiSecret;

    public ProctoringTokenService(JwtUtil jwtUtil, ObjectMapper objectMapper) {
        this.jwtUtil = jwtUtil;
        this.objectMapper = objectMapper;
    }

    public String getAiWsUrl() {
        return aiWsUrl;
    }

    public String getLiveKitUrl() {
        return liveKitUrl;
    }

    public String buildRoomName(Long examId) {
        return "exam-" + examId;
    }

    public String generateProctorAiToken(User student, Exam exam, ProctoringSession session, int ttlMinutes) {
        long ttlMs = Math.max(15, ttlMinutes) * 60_000L;
        Map<String, Object> claims = new HashMap<>();
        claims.put("scope", "proctor_ai_ingest");
        claims.put("sessionUid", session.getSessionUid());
        claims.put("sessionId", session.getId());
        claims.put("examId", exam.getExam_id());
        claims.put("studentId", student.getId());
        claims.put("username", student.getUsername());

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(session.getSessionUid())
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + ttlMs))
                .signWith(jwtUtil.getKey())
                .compact();
    }

    public String generateLiveKitStudentToken(User student, Exam exam, ProctoringSession session, int ttlMinutes) {
        Map<String, Object> videoGrants = new LinkedHashMap<>();
        videoGrants.put("roomJoin", true);
        videoGrants.put("room", buildRoomName(exam.getExam_id()));
        videoGrants.put("canPublish", true);
        videoGrants.put("canSubscribe", false);
        videoGrants.put("canPublishData", true);
        videoGrants.put("roomAdmin", false);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("role", "student");
        metadata.put("userId", student.getId());
        metadata.put("username", student.getUsername());
        metadata.put("sessionUid", session.getSessionUid());

        String displayName = student.getFullName() != null && !student.getFullName().isBlank()
                ? student.getFullName()
                : student.getUsername();
        String identity = "student-" + student.getId();
        return signLiveKitJwt(identity, displayName, videoGrants, metadata, Math.max(30, ttlMinutes) * 60L);
    }

    public String generateLiveKitViewerToken(User proctor, Exam exam, String normalizedRole, int ttlSeconds) {
        Map<String, Object> videoGrants = new LinkedHashMap<>();
        videoGrants.put("roomJoin", true);
        videoGrants.put("room", buildRoomName(exam.getExam_id()));
        videoGrants.put("canPublish", false);
        videoGrants.put("canSubscribe", true);
        videoGrants.put("canPublishData", false);
        videoGrants.put("roomAdmin", true);

        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("role", normalizedRole);
        metadata.put("userId", proctor.getId());
        metadata.put("username", proctor.getUsername());

        String displayName = proctor.getFullName() != null && !proctor.getFullName().isBlank()
                ? proctor.getFullName()
                : proctor.getUsername();
        String identity = "proctor-" + normalizedRole + "-" + proctor.getId();
        return signLiveKitJwt(identity, displayName, videoGrants, metadata, Math.max(300, ttlSeconds));
    }

    private String signLiveKitJwt(
            String identity,
            String name,
            Map<String, Object> videoGrants,
            Map<String, Object> metadata,
            long ttlSeconds) {
        try {
            long nowSec = System.currentTimeMillis() / 1000L;

            Map<String, Object> header = new LinkedHashMap<>();
            header.put("alg", "HS256");
            header.put("typ", "JWT");

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("iss", liveKitApiKey);
            payload.put("sub", identity);
            payload.put("name", name);
            payload.put("nbf", nowSec - 5);
            payload.put("iat", nowSec);
            payload.put("exp", nowSec + ttlSeconds);
            payload.put("jti", identity + "-" + nowSec);
            payload.put("metadata", objectMapper.writeValueAsString(metadata));
            payload.put("video", videoGrants);

            String encodedHeader = BASE64_URL.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = BASE64_URL.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = encodedHeader + "." + encodedPayload;

            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(liveKitApiSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String signature = BASE64_URL.encodeToString(mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8)));

            return signingInput + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to sign LiveKit access token", ex);
        }
    }
}
