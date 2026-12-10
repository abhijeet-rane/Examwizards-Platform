# Automated Test Cases — ExamWizards

## Backend Automated Test Suite (`backend/src/test/java/com/ExamPort/ExamPort/`)
Executed via `.\mvnw.cmd -B test` (using H2 in-memory MySQL-mode DB + Spring Security MockMvc):

| Test Class | Test Method | What It Verifies |
|---|---|---|
| `SystemDesignHardeningTest` | `resultController_rejectsStudentForExamResults` | Student role receives `403 Forbidden` on `GET /api/results/exam/{id}`. |
| `SystemDesignHardeningTest` | `paymentService_isIdempotentWhenAlreadyEnrolled` | Duplicate `processSuccessfulPayment` does not re-save or re-send receipt email. |
| `SystemDesignHardeningTest` | `cacheErrorHandler_degradesGracefullyWhenRedisDown` | `CacheErrorHandler` swallows Redis connection errors without failing request. |
| `SystemDesignHardeningTest` | `globalExceptionHandler_returns409OnOptimisticLockConflict` | `ObjectOptimisticLockingFailureException` maps to HTTP `409 Conflict` (`retryable: true`). |
| `SecurityAndIntegrityIntegrationTest` | `rbac_studentBlockedFromAdminAndInstructorEndpoints` | Student JWT receives `403` on `/api/contact/admin/messages`, `/api/courses/create`, `/api/results/exam/1`. |
| `SecurityAndIntegrityIntegrationTest` | `rbac_instructorBlockedFromOtherInstructorsExamResults` | Instructor cannot read another instructor's exam results (`403`), while owner gets `200`. |
| `SecurityAndIntegrityIntegrationTest` | `jwt_invalidTokenRejected` | Invalid Bearer JWT returns `401 Unauthorized`. |
| `SecurityAndIntegrityIntegrationTest` | `examIntegrity_rejectsUnenrolledAndOutsideWindowAndDuplicateSubmit` | Rejects unenrolled submit, upcoming exam submit, and duplicate submit; allows active enrolled submit once. |
| `SecurityAndIntegrityIntegrationTest` | `concurrency_optimisticLockingAndUniqueEnrollmentEnforced` | `@Version` throws `ObjectOptimisticLockingFailureException`; duplicate enrollment throws `DataIntegrityViolationException`. |
| `SecurityAndIntegrityIntegrationTest` | `payment_orderMismatchRejected` | Tampered `orderId` mismatched with `Enrollment.razorpayOrderId` is rejected. |
| `SecurityAndIntegrityIntegrationTest` | `observability_actuatorHealthAndOpenApiLoad` | `/actuator/health` returns `200 UP` and `/v3/api-docs` returns valid OpenAPI JSON. |
