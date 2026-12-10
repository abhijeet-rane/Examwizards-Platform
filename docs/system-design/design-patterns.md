# Design Patterns Used in ExamWizards

| Pattern | Where Implemented | Purpose |
|---|---|---|
| **Chain of Responsibility** | `JwtAuthenticationFilter` in `SecurityFilterChain` | Intercepts every HTTP request once (`OncePerRequestFilter`), validates Bearer JWT, and populates `SecurityContextHolder`. |
| **Builder** | `ErrorResponse.builder()` in `GlobalExceptionHandler` | Constructs consistent, immutable-style error payloads with optional `validationErrors` and `retryable` flags. |
| **Singleton** | `ApiService` in `frontend/src/services/apiService.ts` | Shares a single `axios` instance with centralized JWT request/response interceptors and 30s timeout. |
| **Repository** | `UserRepository`, `CourseRepository`, `EnrollmentRepository`, etc. | Abstracts MySQL/JPA persistence behind Spring Data interfaces. |
| **Cache-Aside** | `CourseCatalogService` + `StatisticsService` + `CacheConfig` | Checks Redis before querying MySQL, populates on miss, and evicts on mutations. |
| **Centralized Exception Translation** | `GlobalExceptionHandler` (`@RestControllerAdvice`) | Translates domain, validation, DB constraint, and optimistic-locking exceptions into standard HTTP status codes (`400`/`401`/`403`/`404`/`409`/`402`). |
