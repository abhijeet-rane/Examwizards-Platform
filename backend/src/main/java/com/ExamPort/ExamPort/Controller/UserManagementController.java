package com.ExamPort.ExamPort.Controller;

import com.ExamPort.ExamPort.Entity.User;
import com.ExamPort.ExamPort.Repository.UserRepository;
import com.ExamPort.ExamPort.Service.AuthService;
import com.ExamPort.ExamPort.Service.UserManagementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserManagementController {

    private static final Logger logger = LoggerFactory.getLogger(UserManagementController.class);
    private static final Set<String> ALLOWED_ROLES = Set.of("admin", "instructor", "student");

    @Autowired
    private UserRepository userRepository;
    
    @Autowired
    private UserManagementService userManagementService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private AuthService authService;

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> getAllUsers() {
        try {
            logger.debug("Fetching all users for admin management");

            List<User> users = userRepository.findAll();

            List<Map<String, Object>> userList = users.stream()
                .map(this::mapUserToResponse)
                .collect(Collectors.toList());

            return ResponseEntity.ok(userList);
        } catch (Exception e) {
            logger.error("Error fetching users: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(List.of());
        }
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getUserStats() {
        try {
            logger.debug("Fetching user role statistics");

            long totalUsers = userRepository.count();

            // Count users by role
            List<Object[]> usersByRoleRaw = userRepository.countUsersByRole();
            Map<String, Long> roleStats = new HashMap<>();
            roleStats.put("admin", 0L);
            roleStats.put("instructor", 0L);
            roleStats.put("student", 0L);

            for (Object[] row : usersByRoleRaw) {
                String role = ((String) row[0]).toLowerCase();
                Long count = (Long) row[1];
                roleStats.put(role, count);
            }

            Map<String, Object> stats = new HashMap<>();
            stats.put("totalUsers", totalUsers);
            stats.put("adminCount", roleStats.get("admin"));
            stats.put("instructorCount", roleStats.get("instructor"));
            stats.put("studentCount", roleStats.get("student"));

            return ResponseEntity.ok(stats);
        } catch (Exception e) {
            logger.error("Error fetching user stats: {}", e.getMessage(), e);
            return ResponseEntity.status(500).body(Map.of("error", "Failed to load user statistics"));
        }
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Map<String, Object>> deleteUser(
            @PathVariable Long userId,
            org.springframework.security.core.Authentication authentication) {
        try {
            logger.info("UserManagementController: deleteUser called for ID: {}", userId);

            User targetUser = userRepository.findById(userId).orElse(null);
            if (targetUser == null) {
                Map<String, Object> errorResponse = new HashMap<>();
                errorResponse.put("success", false);
                errorResponse.put("message", "User not found");
                return ResponseEntity.badRequest().body(errorResponse);
            }

            if (authentication != null && targetUser.getUsername().equals(authentication.getName())) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Administrators cannot delete their own account"
                ));
            }
            
            // Get deletion impact before deletion
            UserManagementService.UserDeletionImpact impact = userManagementService.getUserDeletionImpact(userId);
            if (impact != null) {
                logger.info("Deletion impact for user {}: {}", userId, impact);
            }
            
            // Perform safe deletion
            boolean deleted = userManagementService.deleteUserSafely(userId);
            
            if (deleted) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", true);
                response.put("message", "User and all related data deleted successfully");
                if (impact != null) {
                    response.put("deletionImpact", Map.of(
                        "verificationTokens", impact.getVerificationTokens(),
                        "enrollments", impact.getEnrollments(),
                        "results", impact.getResults(),
                        "courses", impact.getCourses(),
                        "reviews", impact.getReviews()
                    ));
                }
                
                logger.info("User {} deleted successfully", userId);
                return ResponseEntity.ok(response);
            } else {
                Map<String, Object> errorResponse = new HashMap<>();
                errorResponse.put("success", false);
                errorResponse.put("message", "Failed to delete user");
                return ResponseEntity.badRequest().body(errorResponse);
            }
            
        } catch (Exception e) {
            logger.error("Error deleting user {}: {}", userId, e.getMessage(), e);
            
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("success", false);
            errorResponse.put("message", "Failed to delete user: " + e.getMessage());
            
            return ResponseEntity.badRequest().body(errorResponse);
        }
    }
    
    @PostMapping
    public ResponseEntity<Map<String, Object>> createUser(@RequestBody Map<String, Object> request) {
        try {
            String username = request.get("username") != null ? request.get("username").toString().trim() : "";
            String email = request.get("email") != null ? request.get("email").toString().trim() : "";
            String password = request.get("password") != null ? request.get("password").toString() : "";
            String role = request.get("role") != null
                    ? request.get("role").toString().replace("ROLE_", "").trim().toLowerCase()
                    : "student";
            String fullName = request.get("fullName") != null ? request.get("fullName").toString().trim() : "";
            String phoneNumber = request.get("phoneNumber") != null ? request.get("phoneNumber").toString().trim() : "";
            String gender = request.get("gender") != null ? request.get("gender").toString().trim() : "";
            boolean emailVerified = request.get("emailVerified") == null
                    || Boolean.parseBoolean(request.get("emailVerified").toString());

            if (username.length() < 3) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Username must be at least 3 characters"));
            }
            if (email.isEmpty() || !email.contains("@")) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "A valid email address is required"));
            }
            if (password.length() < 6) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Password must be at least 6 characters"));
            }
            if (!ALLOWED_ROLES.contains(role)) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Role must be admin, instructor, or student"));
            }
            if (!phoneNumber.isEmpty() && !phoneNumber.matches("\\d{10}")) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Phone number must be exactly 10 digits"));
            }
            if (userRepository.existsByUsername(username)) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Username already exists"));
            }
            if (userRepository.existsByEmail(email)) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Email already exists"));
            }
            if (!phoneNumber.isEmpty() && userRepository.existsByPhoneNumber(phoneNumber)) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Phone number already exists"));
            }

            User newUser = new User();
            newUser.setUsername(username);
            newUser.setEmail(email);
            newUser.setPassword(passwordEncoder.encode(password));
            newUser.setRole(role);
            newUser.setFullName(fullName.isEmpty() ? username : fullName);
            newUser.setPhoneNumber(phoneNumber.isEmpty() ? null : phoneNumber);
            newUser.setGender(gender.isEmpty() ? "Other" : gender);
            newUser.setEmailVerified(emailVerified);

            User savedUser = userRepository.save(newUser);

            if (!emailVerified && authService != null) {
                try {
                    authService.sendEmailVerification(savedUser);
                } catch (Exception ex) {
                    logger.warn("Verification email skipped/failed for admin-created user {}: {}", email, ex.getMessage());
                }
            }

            logger.info("Admin provisioned user {} with role {} (verified={})", savedUser.getUsername(), savedUser.getRole(), emailVerified);
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "success", true,
                "message", "User created successfully",
                "user", mapUserToResponse(savedUser)
            ));
        } catch (Exception e) {
            logger.error("Error creating user via admin endpoint: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "message", "Failed to create user: " + e.getMessage()));
        }
    }

    @PutMapping("/{userId}")
    public ResponseEntity<Map<String, Object>> updateUser(
            @PathVariable Long userId,
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            Optional<User> targetOpt = userRepository.findById(userId);
            if (targetOpt.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("success", false, "message", "User not found"));
            }

            User target = targetOpt.get();
            boolean isSelf = authentication != null && target.getUsername().equals(authentication.getName());

            if (request.containsKey("role") && request.get("role") != null) {
                String newRole = request.get("role").toString().replace("ROLE_", "").trim().toLowerCase();
                if (!ALLOWED_ROLES.contains(newRole)) {
                    return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Invalid role"));
                }
                if (isSelf && !"admin".equals(newRole)) {
                    return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Administrators cannot remove their own admin role"));
                }
                target.setRole(newRole);
            }

            if (request.containsKey("emailVerified") && request.get("emailVerified") != null) {
                boolean verified = Boolean.parseBoolean(request.get("emailVerified").toString());
                if (isSelf && !verified) {
                    return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Administrators cannot deactivate their own account"));
                }
                target.setEmailVerified(verified);
            }

            if (request.containsKey("fullName") && request.get("fullName") != null) {
                target.setFullName(request.get("fullName").toString().trim());
            }

            if (request.containsKey("phoneNumber") && request.get("phoneNumber") != null) {
                String phone = request.get("phoneNumber").toString().trim();
                if (!phone.isEmpty() && !phone.matches("\\d{10}")) {
                    return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Phone number must be exactly 10 digits"));
                }
                if (!phone.isEmpty() && !phone.equals(target.getPhoneNumber()) && userRepository.existsByPhoneNumber(phone)) {
                    return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Phone number already exists"));
                }
                target.setPhoneNumber(phone.isEmpty() ? null : phone);
            }

            User updated = userRepository.save(target);
            logger.info("Admin updated user {} (role={}, verified={})", updated.getUsername(), updated.getRole(), updated.isEmailVerified());
            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "User updated successfully",
                "user", mapUserToResponse(updated)
            ));
        } catch (Exception e) {
            logger.error("Error updating user {}: {}", userId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "message", "Failed to update user: " + e.getMessage()));
        }
    }

    @GetMapping("/{userId}/deletion-impact")
    public ResponseEntity<Map<String, Object>> getUserDeletionImpact(@PathVariable Long userId) {
        try {
            logger.info("Getting deletion impact for user: {}", userId);
            
            UserManagementService.UserDeletionImpact impact = userManagementService.getUserDeletionImpact(userId);
            
            if (impact == null) {
                Map<String, Object> errorResponse = new HashMap<>();
                errorResponse.put("success", false);
                errorResponse.put("message", "User not found");
                return ResponseEntity.badRequest().body(errorResponse);
            }
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("impact", Map.of(
                "userId", impact.getUserId(),
                "username", impact.getUsername(),
                "email", impact.getEmail(),
                "verificationTokens", impact.getVerificationTokens(),
                "enrollments", impact.getEnrollments(),
                "results", impact.getResults(),
                "courses", impact.getCourses(),
                "reviews", impact.getReviews()
            ));
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            logger.error("Error getting deletion impact for user {}: {}", userId, e.getMessage(), e);
            
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("success", false);
            errorResponse.put("message", "Failed to get deletion impact: " + e.getMessage());
            
            return ResponseEntity.badRequest().body(errorResponse);
        }
    }

    private Map<String, Object> mapUserToResponse(User user) {
        Map<String, Object> userMap = new HashMap<>();
        userMap.put("id", user.getId().toString());
        userMap.put("username", user.getUsername());
        userMap.put("email", user.getEmail());
        userMap.put("role", user.getRole() != null ? user.getRole().replace("ROLE_", "").toLowerCase() : "student");
        userMap.put("fullName", user.getFullName());
        userMap.put("phoneNumber", user.getPhoneNumber());
        userMap.put("gender", user.getGender());
        userMap.put("emailVerified", user.isEmailVerified());
        userMap.put("status", user.isEmailVerified() ? "active" : "inactive");
        
        return userMap;
    }
}