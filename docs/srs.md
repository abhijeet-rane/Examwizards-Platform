# Software Requirements Specification (SRS) — ExamWizards

## 1. Functional Requirements
| ID | Requirement | Implementing Components |
|---|---|---|
| **FR-1** | Users can register, verify email via 24h token, log in (JWT), and reset password via 30m token. | `AuthController`, `AuthService`, `VerificationToken` |
| **FR-2** | Instructors can create/update/delete courses (`PUBLIC`/`PRIVATE`, `FREE`/`PAID`) and upload CSV email whitelists. | `CourseController`, `Course`, `ValidationService` |
| **FR-3** | Students can enroll in free public courses or purchase paid courses via Razorpay with server-side signature & order-ID verification. | `CourseController`, `PaymentService`, `Enrollment` |
| **FR-4** | Instructors can create exams with questions (`mcq`, `multiple`), options, marks, duration, and start/end date-time windows. | `ApiExamController`, `TaskService`, `Exam`, `Question` |
| **FR-5** | Students can attempt active exams in a timed fullscreen UI with draft auto-save and submit once; server enforces access, time window, and uniqueness. | `ExamInterface.tsx`, `ApiExamController.submitExam`, `Result` |
| **FR-6** | Backend auto-grades objective questions, persists results, and dispatches HTML result/receipt emails asynchronously. | `ApiExamController`, `EmailService` (`@Async`) |
| **FR-7** | Admins can manage users, moderate reviews, and triage/reply to contact messages. | `UserManagementController`, `ReviewController`, `ContactMessageController` |
| **FR-8** | Users can query an isolated Gemini-powered AI assistant for platform guidance. | `chatbot/server.js`, `Chatbot.tsx` |

## 2. Non-Functional Requirements
| ID | Category | Target / Design Guarantee | Verification |
|---|---|---|---|
| **NFR-1** | **Security** | Stateless HS256 JWT, BCrypt password hashing, method-level `@PreAuthorize` + URL RBAC, no hardcoded container secrets. | `SecurityAndIntegrityIntegrationTest` |
| **NFR-2** | **Data Consistency** | ACID transactions (`@Transactional`), DB `UNIQUE` keys on `(student_id, course_id)` and `(user_id, exam_exam_id)`, `@Version` optimistic locking (`409 Conflict`). | `SecurityAndIntegrityIntegrationTest` |
| **NFR-3** | **Performance & Caching** | Redis Cache-Aside on public catalog (10m TTL) & stats (2m TTL) with graceful DB fallback; `@Async` SMTP email thread pool. | `CacheConfig`, `AsyncConfig`, `SystemDesignHardeningTest` |
| **NFR-4** | **Observability** | Spring Boot Actuator `/actuator/health` (liveness/readiness probes), rotating log files (`logs/examport.log`). | `SecurityAndIntegrityIntegrationTest`, `deployment.yaml` |
| **NFR-5** | **Usability & Accessibility** | Shneiderman's 8 Golden Rules, accessible `<ConfirmModal />` dialogs, skip-to-content link, `:focus-visible` outlines. | `ConfirmModal.tsx`, `DashboardLayout.tsx` |
