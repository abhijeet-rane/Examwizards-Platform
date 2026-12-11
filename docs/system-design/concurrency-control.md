# Concurrency Control — ExamWizards

## 1. Optimistic Locking (`@Version`)
- **Entities Protected**: `Course`, `Exam`, and `Enrollment` each carry `@Version private Long version = 0L;`.
- **Behavior**: If two instructors/admins load the same `Course` or `Exam` concurrently and both attempt to save, the second transaction fails with `ObjectOptimisticLockingFailureException`.
- **API Response**: `GlobalExceptionHandler.handleOptimisticLockingFailure` maps this to **HTTP `409 Conflict`** with `errorCode: "OPTIMISTIC_LOCK_CONFLICT"` and `retryable: true`.

## 2. Database Unique Constraints (Preventing Race Conditions)
- **Enrollments**: `UNIQUE KEY unique_enrollment (student_id, course_id)` on `enrollments` guarantees that simultaneous enrollment requests cannot create duplicate rows even if they bypass application-level `exists` checks. Mapped to `409 Conflict`.
- **Exam Submissions**: `UNIQUE KEY uk_result_user_exam (user_id, exam_exam_id)` on `result` prevents duplicate result rows under concurrent double-click submissions.

## 3. Payment Idempotency & Order Binding
- `PaymentService.createPaymentOrder` persists `razorpayOrderId` on `Enrollment`.
- `PaymentService.processSuccessfulPayment` checks `enrollment.getStatus() == EnrollmentStatus.ENROLLED && paymentTransactionId != null` to short-circuit duplicate `/payment/verify` calls, and verifies `orderId` matches `enrollment.getRazorpayOrderId()`.
