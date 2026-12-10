# HCI & Accessibility Evaluation — ExamWizards

## 1. Shneiderman's Eight Golden Rules Mapping
| # | Golden Rule | Existing Implementation Evidence | Improvements Made |
|---|---|---|---|
| 1 | **Strive for consistency** | Shared `DashboardLayout.tsx`, Tailwind + MUI theme, `react-hot-toast` feedback. | Replaced inconsistent `window.confirm()` dialogs with reusable `<ConfirmModal />` (`ConfirmModal.tsx`) in `AdminReviews.tsx`, `ContactRequests.tsx`, `ExamList.tsx`, `MyEnrollments.tsx`, `InstructorDashboard.tsx`, `Reviews.tsx`. |
| 2 | **Enable frequent users to use shortcuts** | Keyboard shortcut blocking in `ExamInterface.tsx` (anti-cheat); `Escape` closes `<ConfirmModal />`. | Added `Escape` key dismissal and initial focus on `<ConfirmModal />`. |
| 3 | **Offer informative feedback** | `ErrorHandler.ts` + `LoadingStates.tsx` skeletons + `ExamSubmissionSuccess.tsx`. | Removed deceptive silent mock-data fallbacks in `UserManagement.tsx` and `StudentDashboard.tsx` so users see genuine error feedback. |
| 4 | **Design dialogs to yield closure** | `PaymentModal.tsx`, `ExamSubmissionSuccess.tsx`, `UserManagement.tsx` delete modal. | Standardized destructive actions on `<ConfirmModal />` with clear processing state. |
| 5 | **Prevent errors** | `CreateExam.tsx` duplicate-question & date-range checks; `FormValidator` in `validation.ts`. | Added confirmation dialogs before irreversible deletes/cancellations. |
| 6 | **Permit easy reversal of actions** | `ReviewService` uses soft-delete (`isActive=false`); `ExamInterface.tsx` allows flagging & changing answers before submit. | Added `localStorage` draft recovery (`exam_draft_${examId}`) in `ExamInterface.tsx`. |
| 7 | **Support internal locus of control** | Clear role-based sidebar navigation in `DashboardLayout.tsx`; cancel buttons on all modals. | Focus returns/stays predictable; explicit Cancel on `<ConfirmModal />`. |
| 8 | **Reduce short-term memory load** | Role-filtered navigation, question palette in `ExamInterface.tsx`, countdown timer. | Preserved answered state across accidental reloads via `localStorage`. |

## 2. WCAG Accessibility Audit & Fixes
- **Keyboard Navigation & Focus**: `:focus-visible` outlines in `frontend/src/index.css`; `<ConfirmModal />` supports `Escape` key and focuses Cancel button on open.
- **Skip Link & Landmarks**: Added a "Skip to main content" link, `aria-label="Primary navigation"`, and `<main id="main-content">` in `DashboardLayout.tsx`.
- **Accessible Dialogs**: `<ConfirmModal />` uses `role="dialog"`, `aria-modal="true"`, `aria-labelledby`, and `aria-describedby`.
- **Remaining Manual Audit**: Full screen-reader (NVDA/JAWS) and Lighthouse contrast verification on all secondary pages is recommended before final presentation.
