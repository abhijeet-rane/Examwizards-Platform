# Problem Definition & Objectives — ExamWizards

## 1. Problem Statement
Educational institutions, coaching centers, and independent instructors often rely on disconnected tools for course distribution, fee collection, timed online assessments, and student support (e.g., Google Forms for quizzes, spreadsheets for whitelists, separate payment links, and manual email grading). This fragmentation causes:
- Weak access control for private/paid batches.
- Lack of server-enforced exam windows and duplicate-submission protection.
- Manual grading overhead and delayed result feedback.
- No centralized auditability or role-isolated dashboards.

## 2. Proposed Solution
**ExamWizards** is a modular-monolith web platform (React + TypeScript SPA, Spring Boot 2.7 REST API, MySQL 8, Redis cache, and an isolated Node.js/Gemini AI assistant) that unifies course management, Razorpay-verified paid enrollments, timed online examinations, automated grading, and role-based administration.

## 3. Stakeholders & Responsibilities
| Stakeholder | Role Code | Responsibilities |
|---|---|---|
| **Student** | `student` | Register/verify email, browse public courses, enroll (free) or purchase (paid), attempt timed exams, view results & leaderboard, submit reviews. |
| **Instructor** | `instructor` | Create/edit/delete courses (`PUBLIC`/`PRIVATE`, `FREE`/`PAID`), upload CSV student email whitelists, create/manage exams & questions, view enrollments & exam results. |
| **Administrator** | `admin` | Manage users & deletion impact, moderate reviews, triage/reply to contact inbox messages, monitor platform statistics. |

## 4. Scope & Limitations
- **In Scope**: JWT authentication & RBAC, email verification/password reset, course catalog & enrollment, Razorpay payment order/signature verification, MCQ/multiple-select/text exam delivery & auto-grading, leaderboard, contact/review workflows, Gemini AI guidance chatbot.
- **Limitations**: Subjective/essay answers require manual instructor review; anti-cheat fullscreen/shortcut blocking is client-side (supplemented by server-side time-window and enrollment checks); no live video proctoring.
