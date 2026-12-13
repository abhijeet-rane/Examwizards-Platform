package com.ExamPort.ExamPort.Service;

import com.ExamPort.ExamPort.Entity.ExamProctoringConfig;
import com.ExamPort.ExamPort.Entity.ProctoringEvent;
import com.ExamPort.ExamPort.Entity.ProctoringReviewStatus;
import com.ExamPort.ExamPort.Entity.RiskLevel;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Weighted time-decaying multi-modal risk fusion engine (rule-based, zero training).
 */
@Service
public class RiskFusionService {

    private static final double DECAY_LAMBDA_PER_MINUTE = 0.025;
    private static final Map<String, Integer> DEFAULT_WEIGHTS;

    static {
        Map<String, Integer> weights = new HashMap<>();
        weights.put("face_mismatch", 30);
        weights.put("face_spoof_detected", 30);
        weights.put("multiple_persons", 25);
        weights.put("prohibited_object", 25);
        weights.put("prohibited_object_candidate", 15);
        weights.put("face_not_visible", 15);
        weights.put("looking_away", 10);
        weights.put("speech_detected", 10);
        weights.put("suspicious_audio", 15);
        weights.put("keyword_match", 20);
        weights.put("tab_switch", 10);
        weights.put("window_blur", 8);
        weights.put("fullscreen_exit", 10);
        weights.put("copy_paste_attempt", 10);
        weights.put("screen_share_stopped", 20);
        weights.put("screen_share_denied", 15);
        weights.put("partial_screen_denied", 15);
        weights.put("navigation_attempt", 15);
        weights.put("face_missing_auto_submit", 30);
        weights.put("multi_monitor_hint", 15);
        weights.put("typing_anomaly", 5);
        DEFAULT_WEIGHTS = Collections.unmodifiableMap(weights);
    }

    private final ObjectMapper objectMapper;

    public RiskFusionService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public int resolveWeight(String eventType, ExamProctoringConfig config) {
        if (eventType == null) {
            return 5;
        }
        String key = eventType.trim().toLowerCase();
        if ("speech_detected".equals(key) && config != null && config.isAllowReadingAloud()) {
            return 0;
        }
        Map<String, Integer> overrides = parseWeightOverrides(config);
        if (overrides.containsKey(key)) {
            return Math.max(0, overrides.get(key));
        }
        return DEFAULT_WEIGHTS.getOrDefault(key, 5);
    }

    public int computeRiskScore(List<ProctoringEvent> events, ExamProctoringConfig config, LocalDateTime referenceTime) {
        if (events == null || events.isEmpty()) {
            return 0;
        }
        LocalDateTime now = referenceTime != null ? referenceTime : LocalDateTime.now();
        double total = 0.0;

        for (ProctoringEvent event : events) {
            if (event == null || event.getReviewStatus() == ProctoringReviewStatus.DISMISSED) {
                continue;
            }
            int weight = event.getWeightApplied() > 0
                    ? event.getWeightApplied()
                    : resolveWeight(event.getEventType(), config);
            if (weight <= 0) {
                continue;
            }
            double confidence = Math.max(0.1, Math.min(1.0, event.getConfidence()));
            double severityMultiplier = resolveSeverityMultiplier(event.getSeverity());
            long ageMinutes = 0L;
            if (event.getOccurredAt() != null && event.getOccurredAt().isBefore(now)) {
                ageMinutes = Duration.between(event.getOccurredAt(), now).toMinutes();
            }
            double decay = Math.exp(-DECAY_LAMBDA_PER_MINUTE * Math.max(0L, ageMinutes));
            total += weight * confidence * severityMultiplier * decay;
        }

        return (int) Math.min(100L, Math.round(total));
    }

    public RiskLevel toRiskLevel(int score) {
        if (score >= 61) {
            return RiskLevel.HIGH;
        }
        if (score >= 31) {
            return RiskLevel.MEDIUM;
        }
        return RiskLevel.LOW;
    }

    private double resolveSeverityMultiplier(String severity) {
        if (severity == null) {
            return 0.85;
        }
        switch (severity.trim().toLowerCase()) {
            case "high":
                return 1.0;
            case "medium":
                return 0.9;
            default:
                return 0.8;
        }
    }

    private Map<String, Integer> parseWeightOverrides(ExamProctoringConfig config) {
        if (config == null || config.getWeightsJson() == null || config.getWeightsJson().isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(config.getWeightsJson(), new TypeReference<Map<String, Integer>>() {});
        } catch (Exception ignored) {
            return Collections.emptyMap();
        }
    }
}
