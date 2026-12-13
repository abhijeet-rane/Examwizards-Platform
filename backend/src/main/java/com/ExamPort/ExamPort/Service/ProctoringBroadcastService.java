package com.ExamPort.ExamPort.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ProctoringBroadcastService {

    private static final Logger log = LoggerFactory.getLogger(ProctoringBroadcastService.class);

    @Autowired(required = false)
    private SimpMessagingTemplate messagingTemplate;

    public void broadcastExamEvent(Long examId, String eventCategory, Map<String, Object> payload) {
        if (messagingTemplate == null || examId == null) {
            return;
        }
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("type", eventCategory);
            envelope.put("examId", examId);
            envelope.put("timestamp", Instant.now().toString());
            if (payload != null) {
                envelope.putAll(payload);
            }
            messagingTemplate.convertAndSend("/topic/proctor/exam/" + examId, envelope);
        } catch (Exception ex) {
            log.warn("Failed to broadcast proctor update for exam {}: {}", examId, ex.getMessage());
        }
    }

    public void sendStudentCommand(String studentUsername, String commandType, String reason, Map<String, Object> metadata) {
        if (messagingTemplate == null || studentUsername == null || studentUsername.isBlank()) {
            return;
        }
        try {
            Map<String, Object> envelope = new LinkedHashMap<>();
            envelope.put("command", commandType);
            envelope.put("reason", reason);
            envelope.put("timestamp", Instant.now().toString());
            if (metadata != null) {
                envelope.putAll(metadata);
            }
            messagingTemplate.convertAndSendToUser(studentUsername, "/queue/proctor-commands", envelope);
        } catch (Exception ex) {
            log.warn("Failed to send proctor command {} to student {}: {}", commandType, studentUsername, ex.getMessage());
        }
    }
}
