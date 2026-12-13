package com.ExamPort.ExamPort.Config;

import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.ExamProctoringConfig;
import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Repository.ExamProctoringConfigRepository;
import com.ExamPort.ExamPort.Repository.Exam_repo;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Security.JwtUtil;
import com.ExamPort.ExamPort.Service.ProctoringAuthorizationService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Authenticates STOMP CONNECT frames via JWT and strictly guards SUBSCRIBE frames
 * so /topic/proctor/exam/{examId} is only accessible to ADMIN or the owning Course instructor
 * while proctoring is LIVE.
 */
@Component
public class ProctoringWebSocketAuthInterceptor implements ChannelInterceptor {

    private static final Pattern PROCTOR_EXAM_TOPIC = Pattern.compile("^/topic/proctor/exam/(\\d+)$");
    private static final String STUDENT_COMMAND_QUEUE = "/user/queue/proctor-commands";

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final Exam_repo examRepo;
    private final ExamProctoringConfigRepository configRepo;
    private final ProctoringAuthorizationService authService;

    public ProctoringWebSocketAuthInterceptor(
            JwtUtil jwtUtil,
            UserRepository userRepository,
            Exam_repo examRepo,
            ExamProctoringConfigRepository configRepo,
            ProctoringAuthorizationService authService) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
        this.examRepo = examRepo;
        this.configRepo = configRepo;
        this.authService = authService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        if (StompCommand.CONNECT.equals(command)) {
            authenticateConnectFrame(accessor);
        } else if (StompCommand.SUBSCRIBE.equals(command)) {
            authorizeSubscribeFrame(accessor);
        }
        return message;
    }

    @SuppressWarnings("unchecked")
    private void authenticateConnectFrame(StompHeaderAccessor accessor) {
        String rawHeader = firstNonBlank(
                accessor.getFirstNativeHeader("Authorization"),
                accessor.getFirstNativeHeader("authorization"),
                accessor.getFirstNativeHeader("token"));

        if (rawHeader == null) {
            throw new AccessDeniedException("Authorization header is required for STOMP connection");
        }

        String jwt = rawHeader.startsWith("Bearer ") ? rawHeader.substring(7).trim() : rawHeader.trim();
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(jwtUtil.getKey())
                    .build()
                    .parseClaimsJws(jwt)
                    .getBody();

            String username = claims.getSubject();
            if (username == null || username.isBlank()) {
                throw new AccessDeniedException("Invalid JWT subject");
            }

            List<String> roles = claims.get("roles", List.class);
            List<GrantedAuthority> authorities = new ArrayList<>();
            if (roles != null) {
                for (String role : roles) {
                    if (role != null && !role.isBlank()) {
                        authorities.add(new SimpleGrantedAuthority(role));
                    }
                }
            }
            accessor.setUser(new UsernamePasswordAuthenticationToken(username, null, authorities));
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new AccessDeniedException("Invalid or expired JWT for STOMP connection");
        }
    }

    private void authorizeSubscribeFrame(StompHeaderAccessor accessor) {
        Principal principal = accessor.getUser();
        if (principal == null || principal.getName() == null) {
            throw new AccessDeniedException("Unauthenticated STOMP subscription rejected");
        }

        String destination = accessor.getDestination();
        if (destination == null) {
            throw new AccessDeniedException("Subscription destination is required");
        }

        if (STUDENT_COMMAND_QUEUE.equals(destination)) {
            return;
        }

        Matcher matcher = PROCTOR_EXAM_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            throw new AccessDeniedException("Subscription destination is not permitted: " + destination);
        }

        long examId = Long.parseLong(matcher.group(1));
        User caller = userRepository.findByUsername(principal.getName()).orElse(null);
        Exam exam = examRepo.findById(examId).orElse(null);
        ExamProctoringConfig config = configRepo.findById(examId).orElse(null);

        if (!authService.canAccessLiveProctoring(caller, exam, config)) {
            throw new AccessDeniedException("Live proctoring feed is only accessible to Admin or the owning Instructor once proctoring has started");
        }
    }

    private static String firstNonBlank(String... candidates) {
        if (candidates == null) return null;
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c;
            }
        }
        return null;
    }
}
