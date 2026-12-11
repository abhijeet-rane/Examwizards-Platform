# Failure Handling & Resilience — ExamWizards

| Failure Scenario | System Behavior | Mechanism |
|---|---|---|
| **Redis Down** | `CacheErrorHandler` logs warning and falls back to MySQL (`200 OK` preserved). | `CacheConfig.java` |
| **Slow/Down SMTP** | `EmailService` runs on bounded `emailTaskExecutor` (`@Async`), preventing HTTP thread starvation. | `AsyncConfig.java`, `EmailService.java` |
| **Concurrent Edits** | `@Version` optimistic locking throws `ObjectOptimisticLockingFailureException` -> `409 Conflict` (`retryable: true`). | `Course`, `Exam`, `Enrollment`, `GlobalExceptionHandler` |
| **Network Drop During Exam** | `ExamInterface.tsx` auto-saves answers to `localStorage` (`exam_draft_${examId}`) and clears on submit. | `ExamInterface.tsx` |
| **Backend/DB Startup Ordering** | Compose waits on `mysql` & `redis` healthchecks; K8s separates `startupProbe`/`livenessProbe` (`/actuator/health/liveness`) from `readinessProbe` (`/actuator/health/readiness`). | `docker-compose.yml`, `deployment/deployment.yaml` |
| **API Failure on Dashboard** | `UserManagement.tsx` and `StudentDashboard.tsx` show error toasts & empty state instead of deceptive mock data. | `UserManagement.tsx`, `StudentDashboard.tsx` |
