# ExamWizards — Final Presentation & Jury Quick Reference (Dec 14, 2026)

> Branch: `system-design-hardening`

---

## 1. What Was Missing or Broken Previously vs. What Is Fixed Now

| Area | Previously Missing / Broken | Now Fixed & Verified | Evidence File(s) |
|---|---|---|---|
| **Redis Caching** | No Redis dependency, config, or caching in backend; `README.md` only had it in a diagram. | Implemented **Cache-Aside** (`@Cacheable` on public courses 10m TTL & stats 2m TTL, `@CacheEvict` on mutations) + `CacheErrorHandler` **graceful DB fallback** + `redis:7-alpine` in Compose. | `backend/src/main/java/com/ExamPort/ExamPort/Config/CacheConfig.java`, `CourseCatalogService.java`, `StatisticsService.java`, `docker-compose.yml` |
| **Concurrency Control** | Zero `@Version` or `@Lock` anywhere; concurrent edits caused silent lost updates. | Added **`@Version` optimistic locking** on `Course`, `Exam`, and `Enrollment`, mapped to **HTTP `409 Conflict`** (`OPTIMISTIC_LOCK_CONFLICT`). | `Course.java`, `Exam.java`, `Enrollment.java`, `GlobalExceptionHandler.java` |
| **Async Processing** | `EmailService` sent Gmail SMTP synchronously inside exam submit & payment HTTP threads. | Added `@EnableAsync` + bounded `ThreadPoolTaskExecutor` (`emailTaskExecutor`) in `AsyncConfig` and `@Async` on `EmailService`. | `AsyncConfig.java`, `EmailService.java`, `ExamPortApplication.java` |
| **RBAC & Security** | `@EnableGlobalMethodSecurity` missing (`@PreAuthorize` ignored, exposing `/api/contact/admin/**`); `ResultController` lacked instructor ownership check & checked `"ROLE_INSTRUCTOR"` vs `"instructor"`; wildcard CORS `*`. | Enabled `@EnableGlobalMethodSecurity(prePostEnabled = true)`, `HttpStatusEntryPoint(401)`, `/api/contact/admin/**` restricted to `ROLE_ADMIN`, restricted CORS, enforced instructor course ownership in `ResultController`. | `SecurityConfig.java`, `ResultController.java` |
| **Exam Integrity** | `ApiExamController.submitExam` did not check enrollment or start/end time window; 8 `CourseVisibility` enum-vs-String bugs; no DB unique constraint on `result`. | Fixed all 8 `CourseVisibility` enum checks, enforced server-side course access + time window in `submitExam`, added `UNIQUE(user_id, exam_exam_id)` on `Result` & `UNIQUE(student_id, course_id)` on `Enrollment`. | `ApiExamController.java`, `Result.java`, `Enrollment.java`, `DatabaseMigrationService.java`, `examwizards_full_schema_mysql8.sql` |
| **Payment Integrity** | `razorpayOrderId` not stored on `Enrollment`; duplicate `/payment/verify` re-sent receipt emails. | Persisted `razorpayOrderId` on `Enrollment`, verified order binding, and added idempotency guard in `processSuccessfulPayment`. | `PaymentService.java`, `Enrollment.java` |
| **Chatbot Isolation** | `chatbot/server.js` used a global `const History = []` shared across all concurrent users. | Replaced global array with request-scoped `history` + input validation. | `chatbot/server.js` |
| **Container Secrets & Probes** | Hardcoded DB/Email/Razorpay/Gemini/JWT secrets in `Dockerfile` & `backend/Dockerfile`; no Actuator; K8s YAML had `replicas: 1`, port `3000`, no probes/limits. | Removed hardcoded `ENV` secrets, added non-root `appuser` & `HEALTHCHECK`, added Spring Boot Actuator (`/actuator/health/liveness`, `/readiness`), upgraded K8s `deployment.yaml` (`replicas: 2`, `RollingUpdate`, `startup/readiness/liveness` probes, resource limits) + `configmap.yaml`. | `Dockerfile`, `backend/Dockerfile`, `application.properties`, `deployment/deployment.yaml`, `deployment/configmap.yaml`, `services/service.yaml` |
| **API Documentation** | No Swagger/OpenAPI spec. | Added `springdoc-openapi-ui` (`1.7.0`) + JWT Bearer config (`/swagger-ui.html`, `/v3/api-docs`). | `backend/pom.xml`, `OpenApiConfig.java` |
| **Frontend HCI & Resilience** | Silent hardcoded mock fallbacks on API errors (`UserManagement`, `StudentDashboard`); `window.confirm()` dialogs; exam answers lost on refresh; no skip link. | Removed deceptive mock fallbacks, added `<ConfirmModal />` (with `Escape` + focus + ARIA) across 6 pages, added `localStorage` exam draft recovery (`exam_draft_${examId}`), added skip-to-content link & landmarks. | `ConfirmModal.tsx`, `DashboardLayout.tsx`, `ExamInterface.tsx`, `UserManagement.tsx`, `StudentDashboard.tsx` |
| **Automated Tests & CI** | `backend/src/test/` missing (broken tests in `test_backup/`); CI ran `-DskipTests`. | Added `SystemDesignHardeningTest` & `SecurityAndIntegrityIntegrationTest` (**11/11 passing** on H2); updated CI to run `./mvnw -B test`. | `backend/src/test/`, `.github/workflows/ci.yml` |
| **Project & Usability Docs** | No `docs/` folder, no SRS, no ER/Sequence diagrams, no usability evaluation templates. | Created complete `docs/` suite (SRS, Architecture/ER/Sequence diagrams, Caching/Concurrency/Security/HCI/Failure docs, Heuristic & Task/SUS templates). | `docs/` |

---

## 2. Files to Keep Open / Use on Final Presentation Day (Dec 14)

### A. Architecture & Diagrams (For Explaining Design)
- [docs/architecture/system-architecture.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/architecture/system-architecture.md) — Overall architecture (Implemented vs. Proposed).
- [docs/architecture/component-diagram.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/architecture/component-diagram.md) — Frontend, Backend, and Deployment components.
- [docs/architecture/database-er-diagram.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/architecture/database-er-diagram.md) — Complete MySQL 8 ER diagram with PKs, FKs, Unique keys, and `@Version`.
- [docs/architecture/sequence-diagrams.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/architecture/sequence-diagrams.md) — Auth, Exam Submission, Razorpay Payment Verification, Redis Caching, and CI/CD flows.

### B. System Design Deep-Dive (For Defending Jury Questions)
- [docs/system-design/caching-strategy.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/system-design/caching-strategy.md) — Cache-Aside, TTLs, invalidation, and Redis failure demo steps.
- [docs/system-design/concurrency-control.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/system-design/concurrency-control.md) — `@Version` optimistic locking (`409`), DB unique constraints, payment idempotency.
- [docs/system-design/security-design.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/system-design/security-design.md) — JWT, `@EnableGlobalMethodSecurity`, RBAC, ownership checks, secrets hygiene.
- [docs/system-design/failure-handling.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/system-design/failure-handling.md) — How the system degrades gracefully under Redis, SMTP, network, or concurrency failures.
- [docs/system-design/design-patterns.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/system-design/design-patterns.md) — Concrete design patterns mapped to classes.

### C. Requirements, HCI & Usability Evidence (For 90-Mark Rubric)
- [docs/problem-definition.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/problem-definition.md) & [docs/srs.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/srs.md) — Problem statement, stakeholders, FRs, and measurable NFRs.
- [docs/system-design/hci-evaluation.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/system-design/hci-evaluation.md) — Shneiderman's 8 Golden Rules & WCAG evidence.
- [docs/testing/heuristic-evaluation.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/testing/heuristic-evaluation.md) — **Fill evaluator sign-offs before Dec 14**.
- [docs/testing/usability-testing.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/testing/usability-testing.md) — **Fill real participant task metrics & SUS scores before Dec 14**.

### D. Live Demo, Testing & Deployment Commands
- [docs/deployment/deployment-guide.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/deployment/deployment-guide.md) — Exact commands for `docker compose up`, Redis CLI check, `/actuator/health` probes, Swagger UI (`http://localhost:8080/swagger-ui.html`), and Kubernetes rolling updates.
- [docs/testing/test-cases.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/testing/test-cases.md) — Summary of all 11 automated tests (`.\mvnw.cmd -B clean test`).
- [docs/final-jury-readiness.md](file:///c:/Users/wanir/OneDrive/Desktop/College_stuff/SD/Examwizards-Platform/docs/final-jury-readiness.md) — Rubric scorecard, demo sequence, and final checklist.
