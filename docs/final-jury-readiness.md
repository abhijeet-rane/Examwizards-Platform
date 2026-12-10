# Final Jury Readiness Report — ExamWizards (December 14, 2026)

## A. Completed Improvements (`system-design-hardening` Branch)
- **Security & RBAC**:
  - Enabled `@EnableGlobalMethodSecurity(prePostEnabled = true)`, `HttpStatusEntryPoint(401)`, restricted CORS, `/api/contact/admin/**` (`ROLE_ADMIN`), `/api/payment/**` (`SecurityConfig.java`).
  - Enforced instructor ownership & role checks in `ResultController.java`.
  - Removed hardcoded secrets from `Dockerfile` and `backend/Dockerfile`; added non-root `appuser` and `HEALTHCHECK`.
- **Exam & Payment Integrity**:
  - Fixed 8 `CourseVisibility` enum-vs-String bugs and enforced server-side course access + time-window checks in `ApiExamController.submitExam`.
  - Added `@UniqueConstraint` on `Enrollment(student_id, course_id)` and `Result(user_id, exam_exam_id)` in JPA entities, `DatabaseMigrationService.java`, and `examwizards_full_schema_mysql8.sql`.
  - Bound `razorpayOrderId` on `Enrollment` and added idempotency guard in `PaymentService.java`.
  - Isolated `chatbot/server.js` conversation history per request (eliminating cross-user data leaks).
- **System Design Depth**:
  - **Redis Cache-Aside + Graceful Degradation**: `CacheConfig.java`, `CourseCatalogService.java`, `StatisticsService.java`, `docker-compose.yml`.
  - **Optimistic Locking (`@Version`)**: `Course.java`, `Exam.java`, `Enrollment.java`, mapped to `409 Conflict` in `GlobalExceptionHandler.java`.
  - **Asynchronous Emails (`@Async`)**: `AsyncConfig.java`, `EmailService.java`.
  - **Observability & K8s Probes**: `spring-boot-starter-actuator`, `springdoc-openapi-ui` (`OpenApiConfig.java`), `deployment/deployment.yaml` (`startupProbe`, `readinessProbe`, `livenessProbe`, `RollingUpdate`, `replicas: 2`), `deployment/configmap.yaml`, `services/service.yaml`.
- **Frontend HCI & Resilience**:
  - Created accessible `<ConfirmModal />` (`ConfirmModal.tsx`) and replaced `window.confirm()` in `AdminReviews.tsx`, `ContactRequests.tsx`, `ExamList.tsx`, `MyEnrollments.tsx`, `InstructorDashboard.tsx`, `Reviews.tsx`.
  - Added skip-to-content link & landmarks in `DashboardLayout.tsx`.
  - Removed silent mock fallbacks in `UserManagement.tsx` and `StudentDashboard.tsx`; added `localStorage` exam draft recovery in `ExamInterface.tsx`.
- **Testing & Documentation**:
  - Added `SystemDesignHardeningTest.java` & `SecurityAndIntegrityIntegrationTest.java` (11/11 passing), enabled `./mvnw -B test` in `.github/workflows/ci.yml`, and created the `docs/` suite.

## B. System Design Concepts Demonstrated
- **Cache-Aside & Graceful Degradation**: `CourseCatalogService`, `StatisticsService`, `CacheConfig`
- **Optimistic Concurrency Control**: `@Version` + `409 Conflict`
- **Asynchronous Non-Blocking I/O**: `@Async("emailTaskExecutor")`
- **Stateless Auth & RBAC**: HS256 JWT + `JwtAuthenticationFilter` + `@EnableGlobalMethodSecurity`
- **Idempotency & DB Constraints**: `PaymentService`, `UNIQUE` keys on `enrollments` and `result`
- **Containerization & Orchestration**: Multi-stage Dockerfiles, non-root user, Compose healthchecks, K8s probes & rolling updates

## C. Rubric Evaluation (Realistic Current Estimate)
| Criterion | Maximum Marks | Estimated Readiness | Notes |
|---|---:|---:|---|
| Problem Definition & Objectives | 15 | 13 | Formalized in `docs/problem-definition.md` & `docs/srs.md`. |
| System Architecture & Design | 15 | 14 | Caching, `@Version`, `@Async`, Actuator, OpenAPI, Security all implemented & tested. |
| UI/UX and HCI | 15 | 12 | `<ConfirmModal />`, honest error states, draft recovery, skip link (`EditCourse` & `InstructorCourseDetails` still use `window.confirm`). |
| Usability Testing & Evaluation | 15 | 6 | Templates & heuristic inspection ready (`docs/testing/`); **human evaluation pending**. |
| Presentation Quality | 15 | 12 | Accurate diagrams & demo guide ready; live demo rehearsal pending. |
| Jury Q&A and Report | 15 | 13 | Complete `docs/` + OpenAPI + 11 passing tests. |
| **TOTAL** | **90** | **70 / 90** | Reaches **80+** once manual usability testing & rehearsal are completed. |

## D. Remaining Manual Activities (Before December 14)
1. Conduct **Method 1 (Heuristic Evaluation)** with 3–4 peers/faculty and fill `docs/testing/heuristic-evaluation.md`.
2. Conduct **Method 2 (Task-Based Testing + SUS)** with 5–8 users and record real scores in `docs/testing/usability-testing.md`.
3. Run `docker compose up -d --build` locally and capture updated screenshots.
4. Practice the 8–10 minute live demonstration sequence.
5. Review `README.md` and commit/push `system-design-hardening`.

## E. Demonstration Checklist
1. Show `docs/architecture/system-architecture.md` & `http://localhost:8080/swagger-ui.html`.
2. Show student/instructor/admin RBAC (`403` on unauthorized endpoints).
3. Show timed exam attempt + `localStorage` draft recovery + submission.
4. Show Redis caching (`docker exec examport-redis redis-cli KEYS "*"`) and graceful fallback (`docker stop examport-redis` -> API still returns `200 OK`).
5. Show `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, and `deployment/deployment.yaml`.

## F. Top 5 Remaining Actions Before December 14
1. Execute the 2 usability evaluation methods and record genuine results.
2. Replace the remaining 2 `window.confirm()` calls in `EditCourse.tsx` and `InstructorCourseDetails.tsx` (optional polish).
3. Verify `docker compose up -d --build` end-to-end with your `.env` credentials.
4. Prepare slide deck using the verified Mermaid diagrams in `docs/architecture/`.
5. Rehearse jury Q&A (especially caching, `@Version`, `@Async`, security fixes, and DB constraints).
