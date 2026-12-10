# Method 2: Task-Based Usability Testing & SUS — ExamWizards

> **Status**: Testing protocol and templates prepared. **Participant execution and SUS data collection are PENDING** (conduct with 5–8 users before December 14; never fabricate results).

## 1. Testing Procedure
- **Target Participants**: 5–6 Students + 2 Instructors (peers/seniors/faculty not involved in coding).
- **Environment**: Local Docker Compose stack (`http://localhost:3000`).
- **Metrics Collected**:
  1. **Task Completion Rate (%)**: Completed independently / with minor hint / failed.
  2. **Task Completion Time (seconds)**: Measured from task start to confirmation screen.
  3. **Error Frequency**: Count of wrong clicks, validation errors, or retries.
  4. **User Satisfaction**: 10-question System Usability Scale (SUS) post-test.

## 2. Benchmark Tasks
| Task ID | Role | Task Description | Success Criteria |
|---|---|---|---|
| **T1** | Student | Register/login, browse public courses, and enroll in a free course. | Enrollment confirmed in `MyEnrollments`. |
| **T2** | Student | Open an active exam, answer 2 questions, and submit. | Redirected to `ExamSubmissionSuccess` + score shown. |
| **T3** | Student | View submitted exam result and check Leaderboard. | Result breakdown and rank visible. |
| **T4** | Instructor | Create a public course and add a 2-question timed exam. | Exam appears in `ExamList` as active/upcoming. |
| **T5** | Admin | Open `UserManagement`, filter by role, and inspect Contact Inbox. | User list & contact messages load cleanly. |

## 3. Participant Observation Log (Template — Fill During Testing)
| Participant | Role | T1 (Sec / Pass?) | T2 (Sec / Pass?) | T3 (Sec / Pass?) | T4 (Sec / Pass?) | T5 (Sec / Pass?) | Errors | Notes |
|---|---|---|---|---|---|---|---|---|
| P1 *[Pending]* | Student | | | | N/A | N/A | | |
| P2 *[Pending]* | Student | | | | N/A | N/A | | |
| P3 *[Pending]* | Instructor | N/A | N/A | N/A | | N/A | | |
| P4 *[Pending]* | Admin | N/A | N/A | N/A | N/A | | | |

## 4. Standard 10-Question System Usability Scale (SUS)
*(Scale: 1 = Strongly Disagree, 5 = Strongly Agree)*
1. I think that I would like to use this system frequently.
2. I found the system unnecessarily complex.
3. I thought the system was easy to use.
4. I think that I would need the support of a technical person to be able to use this system.
5. I found the various functions in this system were well integrated.
6. I thought there was too much inconsistency in this system.
7. I would imagine that most people would learn to use this system very quickly.
8. I found the system very cumbersome to use.
9. I felt very confident using the system.
10. I needed to learn a lot of things before I could get going with this system.

### SUS Scoring Methodology
- For odd-numbered items (1, 3, 5, 7, 9): `score = response - 1`.
- For even-numbered items (2, 4, 6, 8, 10): `score = 5 - response`.
- Sum all 10 converted scores and multiply by `2.5` to obtain a **0–100 SUS score** (industry average benchmark: **68**).

## 5. Improvement Loop
`Initial Heuristic Inspection -> Identified Issues (mock fallbacks, window.confirm, chatbot leak, missing exam draft save) -> Implemented Fixes -> Re-evaluation (Pending human testing before Dec 14)`.
