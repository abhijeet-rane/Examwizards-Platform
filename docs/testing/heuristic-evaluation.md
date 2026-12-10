# Method 1: Nielsen's Heuristic Evaluation — ExamWizards

> **Status**: Initial code-level heuristic inspection completed; **human evaluator sign-off & severity scoring are PENDING** (complete with 3–5 peer/faculty evaluators before December 14).

## Evaluation Scale (Nielsen Severity)
`0` = Not a usability problem | `1` = Cosmetic | `2` = Minor | `3` = Major | `4` = Usability catastrophe

## Heuristic Evaluation Table
| # | Nielsen Heuristic | Evaluation Criteria | Page / Component | Identified Issue (Code Inspection) | Severity (0–4) | Improvement & Status |
|---|---|---|---|---|---|---|
| 1 | **Visibility of system status** | Clear loading, error, and cache/submission states. | `StudentDashboard.tsx`, `UserManagement.tsx` | Previously showed silent mock data on API failure, hiding real errors. | **3** | **Resolved**: Removed mock fallbacks; added error toasts & empty states. |
| 2 | **Match between system and real world** | Familiar academic terms (Courses, Exams, Results, Ranks). | `DashboardLayout.tsx`, `ExamInterface.tsx` | Uses clear academic terminology and countdown timer. | **0** | Verified; pending peer confirmation. |
| 3 | **User control and freedom** | Easy exit/cancel from modals & flows. | `AdminReviews.tsx`, `MyEnrollments.tsx`, `ExamList.tsx` | Native `window.confirm()` blocked custom styling/keyboard escape. | **2** | **Resolved**: Replaced with `<ConfirmModal />` (`Escape` + Cancel). |
| 4 | **Consistency and standards** | Uniform dialogs, buttons, and navigation across roles. | Multiple pages | Mixed `window.confirm()` vs. custom delete modal (`UserManagement.tsx`). | **2** | **Resolved**: Standardized on `<ConfirmModal />` across 6 pages (`EditCourse.tsx` & `InstructorCourseDetails.tsx` remaining). |
| 5 | **Error prevention** | Confirmations & validation before destructive/invalid actions. | `CreateExam.tsx`, `ApiExamController.java` | Duplicate questions & date validation exist; exam answers lost on refresh. | **3** | **Resolved**: Added `localStorage` draft persistence in `ExamInterface.tsx`. |
| 6 | **Recognition rather than recall** | Visible navigation, question palette, and status badges. | `ExamInterface.tsx`, `ContactRequests.tsx` | Question palette shows answered/flagged status clearly. | **1** | Pending evaluator review. |
| 7 | **Flexibility and efficiency of use** | Pagination, search/filters, keyboard support. | `UserManagement.tsx`, `ExamList.tsx` | Good search/filter; `<ConfirmModal />` supports `Escape`. | **1** | Pending evaluator review. |
| 8 | **Aesthetic and minimalist design** | Clean layout without clutter. | `AdminDashboard.tsx`, `InstructorDashboard.tsx` | Dense cards on smaller screens. | **1** | Pending evaluator review. |
| 9 | **Help users recognize, diagnose, and recover from errors** | Human-readable messages & retry guidance. | `ErrorHandler.ts`, `GlobalExceptionHandler.java` | Standardized `ErrorResponse` + toast notifications. | **1** | Pending evaluator review. |
| 10 | **Help and documentation** | In-app guidance & AI support. | `Chatbot.tsx`, `HowItWorks.tsx` | Gemini chatbot provides role-aware help; fixed cross-user context leak. | **2** | **Resolved**: `chatbot/server.js` now uses request-scoped history. |

## Evaluator Sign-Off Template (Complete Manually)
| Evaluator Name | Role (Student / Faculty) | Date | Total Issues Logged | Comments |
|---|---|---|---|---|
| *[Pending]* | | | | |
| *[Pending]* | | | | |
| *[Pending]* | | | | |
