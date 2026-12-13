package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Entity.AppealStatus;
import com.ExamPort.ExamPort.Entity.ProctorActionType;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Service.ProctoringService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/proctoring")
public class ProctoringController {

    private final ProctoringService proctoringService;
    private final UserRepository userRepository;

    public ProctoringController(ProctoringService proctoringService, UserRepository userRepository) {
        this.proctoringService = proctoringService;
        this.userRepository = userRepository;
    }

    @GetMapping("/exams")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> listProctoredExams(Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.listProctoredExamsForCaller(caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/exams/{examId}/config")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getExamProctoringConfig(@PathVariable Long examId) {
        try {
            return ResponseEntity.ok(proctoringService.getConfigMapForExam(examId));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/exams/{examId}/start")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> startExamProctoring(@PathVariable Long examId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.startProctoring(examId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/exams/{examId}/stop")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> stopExamProctoring(@PathVariable Long examId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.stopProctoring(examId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/exams/{examId}/viewer-token")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> issueViewerToken(@PathVariable Long examId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.issueViewerToken(examId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/exams/{examId}/sessions")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> getExamSessions(@PathVariable Long examId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.getExamSessionsForProctor(examId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/sessions/{sessionId}/events")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> getSessionEvents(@PathVariable String sessionId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.getSessionEventsForProctor(sessionId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/sessions/{sessionId}/actions")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> applyAction(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            String typeStr = body != null && body.get("actionType") != null
                    ? String.valueOf(body.get("actionType")).trim().toUpperCase()
                    : "";
            ProctorActionType actionType;
            try {
                actionType = ProctorActionType.valueOf(typeStr);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid actionType: " + typeStr);
            }

            Long eventId = null;
            if (body != null && body.get("eventId") instanceof Number) {
                eventId = ((Number) body.get("eventId")).longValue();
            } else if (body != null && body.get("eventId") instanceof String && !((String) body.get("eventId")).isBlank()) {
                eventId = Long.parseLong(((String) body.get("eventId")).trim());
            }

            String reason = body != null && body.get("reason") != null ? String.valueOf(body.get("reason")) : null;
            return ResponseEntity.ok(proctoringService.applyProctorAction(sessionId, caller, actionType, eventId, reason));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/exams/{examId}/my-session")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getMyExamSession(@PathVariable Long examId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.getMyExamSessionSummary(examId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/sessions/{sessionId}/report")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getSessionReport(@PathVariable String sessionId, Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.getSessionReport(sessionId, caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/exams/{examId}/session/start")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> startStudentSession(
            @PathVariable Long examId,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            boolean consent = body != null && Boolean.TRUE.equals(body.get("consentAccepted"));
            return ResponseEntity.ok(proctoringService.startStudentSession(examId, caller, consent));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/sessions/{sessionId}/telemetry")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> recordTelemetry(
            @PathVariable String sessionId,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            boolean heartbeatOnly = body != null && Boolean.TRUE.equals(body.get("heartbeatOnly"));
            List<Map<String, Object>> events = body != null && body.get("events") instanceof List
                    ? (List<Map<String, Object>>) body.get("events")
                    : List.of();
            return ResponseEntity.ok(proctoringService.recordStudentTelemetry(sessionId, caller, events, heartbeatOnly));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/sessions/{sessionId}/appeals")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> submitAppeal(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            String appealText = body != null && body.get("appealText") != null
                    ? String.valueOf(body.get("appealText"))
                    : "";
            return ResponseEntity.ok(proctoringService.submitAppeal(sessionId, caller, appealText));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/appeals/{appealId}/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'INSTRUCTOR')")
    public ResponseEntity<?> reviewAppeal(
            @PathVariable Long appealId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            String decisionStr = body != null && body.get("status") != null
                    ? String.valueOf(body.get("status")).trim().toUpperCase()
                    : "";
            AppealStatus decision;
            try {
                decision = AppealStatus.valueOf(decisionStr);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid appeal decision: " + decisionStr);
            }
            String comment = body != null && body.get("reviewComment") != null
                    ? String.valueOf(body.get("reviewComment"))
                    : null;
            return ResponseEntity.ok(proctoringService.reviewAppeal(appealId, caller, decision, comment));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @SuppressWarnings("unchecked")
    @PostMapping("/face-enrollment")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> saveFaceEmbedding(
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            Object rawVec = body != null ? body.get("embedding") : null;
            if (!(rawVec instanceof List)) {
                throw new IllegalArgumentException("embedding array is required");
            }
            List<Double> embedding = ((List<?>) rawVec).stream()
                    .filter(Number.class::isInstance)
                    .map(v -> ((Number) v).doubleValue())
                    .toList();
            String modelName = body.get("modelName") != null ? String.valueOf(body.get("modelName")) : "buffalo_s";
            return ResponseEntity.ok(proctoringService.saveFaceEmbedding(caller, embedding, modelName));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/face-enrollment/status")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> getFaceEmbeddingStatus(Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            return ResponseEntity.ok(proctoringService.getFaceEmbeddingStatus(caller));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/face-enrollment/capture")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> captureFaceEmbedding(
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        try {
            User caller = requireCaller(authentication);
            String imageBase64 = body != null && body.get("imageBase64") != null
                    ? String.valueOf(body.get("imageBase64"))
                    : "";
            return ResponseEntity.ok(proctoringService.captureAndEnrollFaceFromImage(caller, imageBase64));
        } catch (IllegalStateException e) {
            if (e.getMessage() != null && e.getMessage().startsWith("AI_UNAVAILABLE:")) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(Map.of("error", e.getMessage().replaceFirst("^AI_UNAVAILABLE:\\s*", "")));
            }
            return mapError(e);
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @GetMapping("/internal/sessions/{sessionUid}/embedding")
    public ResponseEntity<?> getInternalSessionEmbedding(
            @PathVariable String sessionUid,
            @RequestHeader(value = "X-Proctor-Internal-Secret", required = false) String internalSecret) {
        try {
            return ResponseEntity.ok(proctoringService.getInternalSessionEmbedding(internalSecret, sessionUid));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    @PostMapping("/internal/events")
    public ResponseEntity<?> ingestInternalAiEvent(
            @RequestHeader(value = "X-Proctor-Internal-Secret", required = false) String internalSecret,
            @RequestBody Map<String, Object> payload) {
        try {
            return ResponseEntity.ok(proctoringService.ingestInternalAiEvent(internalSecret, payload));
        } catch (Exception e) {
            return mapError(e);
        }
    }

    private User requireCaller(Authentication authentication) {
        String username = authentication != null ? authentication.getName() : null;
        if (username == null) {
            throw new SecurityException("Unauthorized");
        }
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new SecurityException("User not found"));
    }

    private ResponseEntity<Map<String, Object>> mapError(Exception e) {
        if (e instanceof SecurityException) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", e.getMessage()));
        }
        if (e instanceof IllegalStateException) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", e.getMessage()));
        }
        if (e instanceof IllegalArgumentException) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("error", e.getMessage() != null ? e.getMessage() : "Proctoring operation failed"));
    }
}
