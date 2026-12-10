# Sequence Diagrams — ExamWizards

## 1. Authentication Flow
```mermaid
sequenceDiagram
    actor User
    participant SPA as React SPA (apiService)
    participant Filter as JwtAuthenticationFilter
    participant Auth as AuthController
    participant DB as MySQL (users)

    User->>SPA: Submit credentials
    SPA->>Auth: POST /api/auth/login
    Auth->>DB: findByUsername / email
    Auth->>Auth: BCryptPasswordEncoder.matches()
    Auth->>Auth: JwtUtil.generateToken(username, roles, 5h)
    Auth-->>SPA: 200 OK { token, user }
    SPA->>SPA: Store JWT in localStorage
    User->>SPA: Navigate to protected route
    SPA->>Filter: GET /api/courses/instructor (Authorization: Bearer JWT)
    Filter->>Filter: Validate signature & expiry, populate SecurityContext
    Filter-->>SPA: 200 OK (or 401 if invalid/expired)
```

## 2. Exam Submission Flow
```mermaid
sequenceDiagram
    actor Student
    participant UI as ExamInterface.tsx
    participant API as ApiExamController
    participant DB as MySQL (exam, result)
    participant Mail as EmailService (@Async)

    Student->>UI: Select answers (auto-saved to localStorage)
    Student->>UI: Click Submit Exam
    UI->>API: POST /api/exams/{id}/submit
    API->>API: Verify isExamAccessibleToStudent() & determineExamStatus() == active
    API->>DB: Check duplicate & INSERT result (UK user_id, exam_exam_id)
    API->>Mail: sendExamResultNotificationHtml() [Non-blocking @Async]
    API-->>UI: 200 OK { success, score, percentage }
    UI->>UI: Clear localStorage draft
```

## 3. Payment Verification Flow
```mermaid
sequenceDiagram
    actor Student
    participant Modal as PaymentModal.tsx
    participant Ctrl as CourseController
    participant Pay as PaymentService
    participant RZP as Razorpay API
    participant DB as MySQL (enrollments)

    Student->>Modal: Click Purchase Course
    Modal->>Ctrl: POST /api/courses/{id}/purchase
    Ctrl->>Pay: createPaymentOrder(course, student)
    Pay->>RZP: orders.create(serverPriceInPaise)
    RZP-->>Pay: order_id
    Pay->>DB: Save Enrollment(PAYMENT_PENDING, razorpayOrderId)
    Pay-->>Modal: PaymentOrderResponse
    Student->>RZP: Complete Checkout
    Modal->>Ctrl: POST /api/courses/payment/verify (orderId, paymentId, signature)
    Ctrl->>Pay: verifyPaymentSignature() & processSuccessfulPayment()
    Pay->>Pay: Check idempotency (already ENROLLED?) & razorpayOrderId match
    Pay->>DB: Update Enrollment(ENROLLED, paymentTransactionId)
    Ctrl-->>Modal: 200 OK
```

## 4. Redis Caching Flow
```mermaid
sequenceDiagram
    participant Client
    participant Ctrl as CourseController
    participant Svc as CourseCatalogService
    participant Redis as Redis 7
    participant DB as MySQL 8

    Client->>Ctrl: GET /api/courses/public
    Ctrl->>Svc: getPublicCoursesWithStats()
    Svc->>Redis: GET publicCourses::all
    alt Cache Hit
        Redis-->>Svc: Cached JSON
    else Cache Miss or Redis Down (CacheErrorHandler)
        Svc->>DB: SELECT public courses + enrollment counts
        DB-->>Svc: Course list
        Svc-->>Redis: SET publicCourses::all (TTL 10m)
    end
    Svc-->>Client: 200 OK
```

## 5. CI/CD Workflow (`.github/workflows/ci.yml`)
```mermaid
flowchart LR
    Push["Git Push / PR (main, master)"] --> BE["Backend: ./mvnw -B test"]
    Push --> FE["Frontend: npm ci && npm run build"]
    Push --> CB["Chatbot: npm ci && node --check server.js"]
    Push --> TF["Terraform: fmt -check && validate (AWS + Azure)"]
```
