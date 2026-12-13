import { Suspense, lazy } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';
import { Toaster } from 'react-hot-toast';
import { AuthProvider } from './contexts/AuthContext';
import ProtectedRoute from './components/ProtectedRoute';

// Keep landing entrypoint eager for fastest first paint; lazy-load secondary routes & chatbot
import LandingPage from './pages/LandingPage';

const Chatbot = lazy(() => import('./components/Chatbot/Chatbot'));
const AuthPage = lazy(() => import('./pages/auth/AuthPage'));
const ForgotPassword = lazy(() => import('./pages/auth/ForgotPassword'));
const ResetPassword = lazy(() => import('./pages/auth/ResetPassword'));
const VerifyEmail = lazy(() => import('./pages/auth/VerifyEmail'));

// Dashboard Pages
const AdminDashboard = lazy(() => import('./pages/admin/AdminDashboard'));
const InstructorDashboard = lazy(() => import('./pages/instructor/InstructorDashboard'));
const StudentDashboard = lazy(() => import('./pages/student/StudentDashboard'));

// Admin Pages
const UserManagement = lazy(() => import('./pages/admin/UserManagement'));
const ContactRequests = lazy(() => import('./pages/admin/ContactRequests'));
const AdminReviews = lazy(() => import('./pages/admin/AdminReviews'));
const SystemAnalytics = lazy(() => import('./pages/admin/SystemAnalytics'));

// Instructor Pages
const CreateExam = lazy(() => import('./pages/instructor/CreateExam'));
const ExamList = lazy(() => import('./pages/instructor/ExamList'));
const ExamResults = lazy(() => import('./pages/instructor/ExamResults'));
const CreateCourse = lazy(() => import('./pages/instructor/CreateCourse'));
const EditCourse = lazy(() => import('./pages/instructor/EditCourse'));
const InstructorCourseDetails = lazy(() => import('./pages/instructor/InstructorCourseDetails'));

// Student Pages
const AvailableExams = lazy(() => import('./pages/student/AvailableExams'));
const ExamInterface = lazy(() => import('./pages/student/ExamInterface'));
const ExamSubmissionSuccess = lazy(() => import('./pages/student/ExamSubmissionSuccess'));
const MyResults = lazy(() => import('./pages/student/MyResults'));
const ExamResult = lazy(() => import('./pages/student/ExamResult'));
const StudentCourseCatalog = lazy(() => import('./pages/student/StudentCourseCatalog'));
const MyEnrollments = lazy(() => import('./pages/student/MyEnrollments'));
const CourseDetails = lazy(() => import('./pages/student/CourseDetails'));

// Shared Pages
const Leaderboard = lazy(() => import('./pages/shared/Leaderboard'));
const ProctorMonitorHub = lazy(() => import('./pages/shared/ProctorMonitorHub'));
const Profile = lazy(() => import('./pages/shared/Profile'));
const Reviews = lazy(() => import('./pages/shared/Reviews'));
const NotFound = lazy(() => import('./pages/NotFound'));

function RouteLoader() {
  return (
    <div className="min-h-screen flex items-center justify-center bg-gray-50">
      <div
        className="w-8 h-8 rounded-full border-2 border-indigo-600 border-t-transparent animate-spin"
        aria-label="Loading page"
      />
    </div>
  );
}

function App() {
  return (
    <AuthProvider>
      <Router>
        <div className="min-h-screen bg-gray-50">
          <Suspense fallback={<RouteLoader />}>
            <Routes>
            {/* Public Routes */}
            <Route path="/" element={<LandingPage />} />
            <Route path="/auth" element={<AuthPage />} />
            <Route path="/login" element={<AuthPage />} />
            <Route path="/register" element={<AuthPage />} />
            <Route path="/forgot-password" element={<ForgotPassword />} />
            <Route path="/reset-password" element={<ResetPassword />} />
            <Route path="/verify-email" element={<VerifyEmail />} />

            {/* Admin Routes */}
            <Route path="/admin" element={
              <ProtectedRoute allowedRoles={['admin']}>
                <AdminDashboard />
              </ProtectedRoute>
            } />
            <Route path="/admin/users" element={
              <ProtectedRoute allowedRoles={['admin']}>
                <UserManagement />
              </ProtectedRoute>
            } />
            <Route path="/admin/contact-requests" element={
              <ProtectedRoute allowedRoles={['admin']}>
                <ContactRequests />
              </ProtectedRoute>
            } />
            <Route path="/admin/reviews" element={
              <ProtectedRoute allowedRoles={['admin']}>
                <AdminReviews />
              </ProtectedRoute>
            } />
            <Route path="/admin/analytics" element={
              <ProtectedRoute allowedRoles={['admin']}>
                <SystemAnalytics />
              </ProtectedRoute>
            } />
            <Route path="/admin/proctoring" element={
              <ProtectedRoute allowedRoles={['admin']}>
                <ProctorMonitorHub />
              </ProtectedRoute>
            } />

            {/* Instructor Routes */}
            <Route path="/instructor" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <InstructorDashboard />
              </ProtectedRoute>
            } />
            <Route path="/instructor/create-exam" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <CreateExam />
              </ProtectedRoute>
            } />
            <Route path="/instructor/create-course" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <CreateCourse />
              </ProtectedRoute>
            } />
            <Route path="/instructor/edit-course/:courseId" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <EditCourse />
              </ProtectedRoute>
            } />
            <Route path="/instructor/course/:courseId" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <InstructorCourseDetails />
              </ProtectedRoute>
            } />
            <Route path="/instructor/exams" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <ExamList />
              </ProtectedRoute>
            } />
            <Route path="/instructor/results/:examId" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <ExamResults />
              </ProtectedRoute>
            } />
            <Route path="/instructor/proctoring" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <ProctorMonitorHub />
              </ProtectedRoute>
            } />
            <Route path="/instructor/reviews" element={
              <ProtectedRoute allowedRoles={['instructor']}>
                <Reviews />
              </ProtectedRoute>
            } />

            {/* Student Routes */}
            <Route path="/student" element={
              <ProtectedRoute allowedRoles={['student']}>
                <StudentDashboard />
              </ProtectedRoute>
            } />
            <Route path="/student/exams" element={
              <ProtectedRoute allowedRoles={['student']}>
                <AvailableExams />
              </ProtectedRoute>
            } />
            <Route path="/student/exam-submission-success" element={
              <ProtectedRoute allowedRoles={['student']}>
                <ExamSubmissionSuccess />
              </ProtectedRoute>
            } />
            <Route path="/student/exam-result/:examId" element={
              <ProtectedRoute allowedRoles={['student']}>
                <ExamResult />
              </ProtectedRoute>
            } />
            <Route path="/student/exam/:examId" element={
              <ProtectedRoute allowedRoles={['student']}>
                <ExamInterface />
              </ProtectedRoute>
            } />
            <Route path="/student/results" element={
              <ProtectedRoute allowedRoles={['student']}>
                <MyResults />
              </ProtectedRoute>
            } />
            <Route path="/student/courses" element={
              <ProtectedRoute allowedRoles={['student']}>
                <StudentCourseCatalog />
              </ProtectedRoute>
            } />
            <Route path="/student/enrollments" element={
              <ProtectedRoute allowedRoles={['student']}>
                <MyEnrollments />
              </ProtectedRoute>
            } />
            <Route path="/student/course/:courseId" element={
              <ProtectedRoute allowedRoles={['student']}>
                <CourseDetails />
              </ProtectedRoute>
            } />
            <Route path="/student/reviews" element={
              <ProtectedRoute allowedRoles={['student']}>
                <Reviews />
              </ProtectedRoute>
            } />

            {/* Shared Routes */}
            <Route path="/leaderboard" element={
              <ProtectedRoute allowedRoles={['admin', 'instructor', 'student']}>
                <Leaderboard />
              </ProtectedRoute>
            } />
            <Route path="/profile" element={
              <ProtectedRoute allowedRoles={['admin', 'instructor', 'student']}>
                <Profile />
              </ProtectedRoute>
            } />

            {/* Fallback Routes */}
            <Route path="/404" element={<NotFound />} />
            <Route path="*" element={<Navigate to="/404" replace />} />
            </Routes>
          </Suspense>
          <Toaster position="top-right" />
          <Suspense fallback={null}>
            <Chatbot />
          </Suspense>
        </div>
      </Router>
    </AuthProvider>
  );
}

export default App;
