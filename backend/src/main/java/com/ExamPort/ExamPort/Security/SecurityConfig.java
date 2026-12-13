package com.ExamPort.ExamPort.Security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableGlobalMethodSecurity(prePostEnabled = true)
public class SecurityConfig {
    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.cors.allowed-origin-patterns:http://localhost:5173,http://localhost:3000}")
    private String allowedOriginPatterns;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        List<String> origins = Arrays.stream(allowedOriginPatterns.split(","))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .collect(Collectors.toList());

        http
            .cors(cors -> cors.configurationSource(request -> {
                org.springframework.web.cors.CorsConfiguration corsConfig = new org.springframework.web.cors.CorsConfiguration();
                corsConfig.setAllowedOriginPatterns(origins);
                corsConfig.setAllowedMethods(java.util.Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
                corsConfig.setAllowedHeaders(java.util.Arrays.asList("*"));
                corsConfig.setAllowCredentials(true);
                corsConfig.setMaxAge(3600L);
                return corsConfig;
            }))
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex.authenticationEntryPoint(
                new org.springframework.security.web.authentication.HttpStatusEntryPoint(org.springframework.http.HttpStatus.UNAUTHORIZED)))
            .authorizeRequests(auth -> auth
                // Public endpoints - no authentication required
                .antMatchers("/api/auth/**", "/welcome", "/health", "/actuator/health", "/actuator/health/**", "/actuator/info", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/public/stats", "/api/public/health").permitAll()
                .antMatchers("/api/public/**", "/api/test/**").hasRole("ADMIN")
                .antMatchers(org.springframework.http.HttpMethod.OPTIONS, "/**").permitAll()
                
                // Review endpoints - public access for landing page
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/reviews/public", "/api/reviews/recent", "/api/reviews/statistics").permitAll()
                
                // Course endpoints
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/courses/public").permitAll()
                .antMatchers(org.springframework.http.HttpMethod.POST, "/api/courses/create").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.PUT, "/api/courses/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.DELETE, "/api/courses/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.POST, "/api/courses/*/unenroll-all").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers("/api/courses/**").authenticated()
                
                // Exam & Question endpoints - strictly enforce instructor/admin for writes & question bank
                .antMatchers("/exam", "/exam/**", "/api/questions", "/api/questions/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.POST, "/api/exams").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.PUT, "/api/exams/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.DELETE, "/api/exams/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.POST, "/api/exams/*/submit").hasAnyRole("ADMIN", "STUDENT", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/exams/instructor").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/exams", "/api/exams/**").hasAnyRole("ADMIN", "STUDENT", "INSTRUCTOR")
                
                // User & Dashboard endpoints
                .antMatchers("/api/users/me").authenticated()
                .antMatchers("/api/dashboard/student").hasAnyRole("STUDENT", "ADMIN")
                .antMatchers("/api/dashboard", "/api/dashboard/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers("/api/instructor/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers("/api/student/**").hasAnyRole("ADMIN", "STUDENT")
                
                // Enrollment endpoints
                .antMatchers("/api/enrollments/**").authenticated()
                
                // Payment endpoints
                .antMatchers("/api/payment/**", "/api/payments/**").authenticated()
                
                // Contact endpoints
                .antMatchers(org.springframework.http.HttpMethod.POST, "/api/contact").permitAll()
                .antMatchers("/api/contact/admin/**").hasRole("ADMIN")
                
                // Review endpoints - authenticated access for user actions
                .antMatchers("/api/reviews/submit", "/api/reviews/update", "/api/reviews/my-review", "/api/reviews/delete").authenticated()
                .antMatchers("/api/reviews/pending", "/api/reviews/*/approve", "/api/reviews/*/reject").hasRole("ADMIN")

                // Results & Leaderboard endpoints
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/results/exam/**").hasAnyRole("ADMIN", "INSTRUCTOR")
                .antMatchers(org.springframework.http.HttpMethod.GET, "/api/results/leaderboard/**").authenticated()
                
                // Admin endpoints
                .antMatchers("/api/admin/**").hasRole("ADMIN")

                // AI Proctoring endpoints (REST + STOMP WebSocket handshake, auth enforced in ChannelInterceptor)
                .antMatchers("/ws/proctoring", "/ws/proctoring/**").permitAll()
                .antMatchers("/api/proctoring/internal/**").permitAll()
                .antMatchers("/api/proctoring/**").authenticated()

                // All other requests require authentication
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
