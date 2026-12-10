# Security Design — ExamWizards

## 1. Authentication & Token Security
- **Password Hashing**: `BCryptPasswordEncoder` bean in `SecurityConfig.java`.
- **Stateless JWT**: `JwtUtil.java` signs HS256 tokens (`5h` expiry) with `roles` claim (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`). `SecurityConfig` sets `SessionCreationPolicy.STATELESS` and `HttpStatusEntryPoint(401)`.
- **Client Handling**: `apiService.ts` validates 3-part JWT structure before sending `Authorization: Bearer` and clears `localStorage` on `401`.

## 2. Authorization & RBAC
- **URL + Method Security**: `SecurityConfig` enables `@EnableGlobalMethodSecurity(prePostEnabled = true)` so `@PreAuthorize` on `ReviewController` and `ContactMessageController` is enforced alongside URL matchers (`/api/admin/**`, `/api/contact/admin/**`, `/api/courses/create`).
- **Ownership Checks**: `ResultController.getExamResults` verifies `instructor` role and course ownership (`exam.getCourse().getInstructor().getId().equals(user.getId())`); `getResultById` enforces result ownership or instructor/admin role.
- **Exam Integrity**: `ApiExamController.submitExam` enforces server-side course access (`isExamAccessibleToStudent`), exam active/time window (`determineExamStatus`), and single-submission uniqueness.

## 3. Transport, CORS, SQLi, XSS & Secrets
- **CORS**: Restricted to `app.cors.allowed-origin-patterns` (no wildcard `*`).
- **CSRF**: Disabled intentionally because authentication uses `Authorization: Bearer` headers, not cookies.
- **SQLi / XSS**: Parameterized JPA/native queries prevent SQLi; React JSX auto-escapes output.
- **Secrets**: Removed all hardcoded credentials from `Dockerfile` and `backend/Dockerfile`; injected at runtime via `.env` / K8s `Secret`.
