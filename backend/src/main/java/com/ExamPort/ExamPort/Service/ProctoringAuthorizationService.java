package com.ExamPort.ExamPort.Service;

import com.ExamPort.ExamPort.Entity.Course;
import com.ExamPort.ExamPort.Entity.CourseVisibility;
import com.ExamPort.ExamPort.Entity.Exam;
import com.ExamPort.ExamPort.Entity.ExamProctoringConfig;
import com.ExamPort.ExamPort.Entity.ProctoringStatus;
import com.ExamPort.ExamPort.Entity.User;
import org.springframework.stereotype.Service;

/**
 * Central RBAC and ownership guard for AI Proctoring and Live WebRTC rooms.
 * Enforces that proctoring controls, live streams, alerts, and reports for an exam
 * are strictly scoped to ADMIN or that exam's owning Course instructor.
 */
@Service
public class ProctoringAuthorizationService {

    private final EnrollmentService enrollmentService;

    public ProctoringAuthorizationService(EnrollmentService enrollmentService) {
        this.enrollmentService = enrollmentService;
    }

    public String normalizeRole(String role) {
        return role != null ? role.replace("ROLE_", "").trim().toLowerCase() : "";
    }

    public boolean isAdmin(User user) {
        return user != null && "admin".equals(normalizeRole(user.getRole()));
    }

    public boolean isInstructor(User user) {
        return user != null && "instructor".equals(normalizeRole(user.getRole()));
    }

    public boolean isStudent(User user) {
        return user != null && "student".equals(normalizeRole(user.getRole()));
    }

    /**
     * Only ADMIN or the instructor who owns the exam's course can manage or moderate proctoring.
     */
    public boolean canManageExamProctoring(User caller, Exam exam) {
        if (caller == null || exam == null) {
            return false;
        }
        if (isAdmin(caller)) {
            return true;
        }
        if (!isInstructor(caller)) {
            return false;
        }
        Course course = exam.getCourse();
        return course != null
                && course.getInstructor() != null
                && course.getInstructor().getId() != null
                && course.getInstructor().getId().equals(caller.getId());
    }

    /**
     * Live Proctor Grid & WebRTC video subscription requires ownership/admin AND started/live proctoring.
     */
    public boolean canAccessLiveProctoring(User caller, Exam exam, ExamProctoringConfig config) {
        return canManageExamProctoring(caller, exam)
                && config != null
                && config.isProctoringEnabled()
                && config.getProctoringStatus() == ProctoringStatus.LIVE;
    }

    /**
     * Post-exam proctoring report, evidence review, and appeals are accessible while LIVE or ENDED.
     */
    public boolean canReviewProctoringHistory(User caller, Exam exam, ExamProctoringConfig config) {
        return canManageExamProctoring(caller, exam)
                && config != null
                && config.isProctoringEnabled()
                && (config.getProctoringStatus() == ProctoringStatus.LIVE
                    || config.getProctoringStatus() == ProctoringStatus.ENDED);
    }

    /**
     * Mirrors ApiExamController exam access eligibility for enrolled / allowed-email students.
     */
    public boolean isStudentEligibleForExam(User student, Exam exam) {
        if (student == null || exam == null || exam.getCourse() == null) {
            return false;
        }
        Course course = exam.getCourse();
        if (course.getVisibility() == CourseVisibility.PRIVATE) {
            if (course.getAllowedEmails() == null || student.getEmail() == null) {
                return false;
            }
            String targetEmail = student.getEmail().trim();
            return course.getAllowedEmails().stream()
                    .anyMatch(e -> e != null && e.trim().equalsIgnoreCase(targetEmail));
        }
        if (course.getVisibility() == CourseVisibility.PUBLIC && course.getId() != null && student.getId() != null) {
            return enrollmentService.isStudentEnrolledInCourse(student.getId(), course.getId());
        }
        return false;
    }
}
