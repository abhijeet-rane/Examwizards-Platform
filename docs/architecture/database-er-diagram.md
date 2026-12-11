# Database ER Diagram — ExamWizards (MySQL 8)

Schema source: `backend/src/main/resources/db/manual/examwizards_full_schema_mysql8.sql` and JPA entities under `Entity/`.

```mermaid
erDiagram
    USERS ||--o{ COURSES : "instructs (instructor_id)"
    USERS ||--o{ ENROLLMENTS : "enrolls (student_id)"
    USERS ||--o{ REVIEWS : "writes (user_id)"
    USERS ||--o{ VERIFICATION_TOKENS : "owns (user_id)"
    COURSES ||--o{ COURSE_ALLOWED_EMAILS : "whitelists"
    COURSES ||--o{ ENROLLMENTS : "has"
    COURSES ||--o{ EXAM : "contains"
    EXAM ||--o{ QUESTION : "has (ex_id)"
    QUESTION ||--o{ EXAM_OPTION : "has (qid)"
    QUESTION ||--o{ QUESTION_CORRECT_OPTIONS : "has"
    USERS ||--o{ RESULT : "submits (user_id)"
    EXAM ||--o{ RESULT : "graded_in (exam_exam_id)"

    USERS {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar role
        boolean email_verified
    }
    COURSES {
        bigint id PK
        varchar name UK
        bigint instructor_id FK
        varchar visibility
        varchar pricing
        decimal price
        bigint version "Optimistic Lock"
    }
    ENROLLMENTS {
        bigint id PK
        bigint student_id FK "UK(student_id, course_id)"
        bigint course_id FK
        varchar status
        varchar payment_transaction_id
        varchar razorpay_order_id
        bigint version "Optimistic Lock"
    }
    EXAM {
        bigint exam_id PK
        bigint course_id FK
        varchar title
        int duration
        boolean isactive
        bigint version "Optimistic Lock"
    }
    RESULT {
        bigint id PK
        bigint user_id FK "UK(user_id, exam_exam_id)"
        bigint exam_exam_id FK
        double score
        boolean passed
    }
```
