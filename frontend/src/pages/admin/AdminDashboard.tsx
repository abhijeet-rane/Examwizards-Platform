import { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import {
  Users,
  FileText,
  BarChart3,
  TrendingUp,
  BookOpen,
  MessageSquare,
  Star,
  Clock,
  ArrowRight,
  CheckCircle,
} from 'lucide-react';
import {
  PieChart,
  Pie,
  Cell,
  ResponsiveContainer,
  Tooltip,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
} from 'recharts';
import { motion } from 'framer-motion';
import DashboardLayout from '../../components/layout/DashboardLayout';
import { apiService } from '../../services/apiService';

interface UserRoleStat {
  name: string;
  value: number;
  color: string;
}

interface DashboardStats {
  totalExams: number;
  completedExams: number;
  averageScore: number;
  rank: number;
}

interface PlatformSummary {
  totalCourses: number;
  publicCourses: number;
  privateCourses: number;
  totalEnrollments: number;
  verifiedUsers: number;
  unverifiedUsers: number;
  activeExams: number;
  pendingContactMessages: number;
  inProgressContactMessages: number;
  approvedReviews: number;
  averageRating: number;
}

interface ExamPerformanceItem {
  subject: string;
  avgScore: number;
  attempts: number;
}

interface RecentResultItem {
  id: number;
  studentName: string;
  examTitle: string;
  courseName: string;
  score: number;
  totalMarks: number;
  percentage: number;
  passed: boolean;
  date: string;
}

interface UpcomingExamItem {
  id: number;
  title: string;
  courseName: string;
  duration: number;
  totalMarks: number;
  startDate: string;
  endDate: string;
  status: string;
}

interface TopPerformerItem {
  name: string;
  score: number;
  exams: number;
}

interface DashboardData {
  stats: DashboardStats;
  totalUsers: number;
  usersByRole: UserRoleStat[];
  upcomingExams: UpcomingExamItem[];
  recentResults: RecentResultItem[];
  performanceData: ExamPerformanceItem[];
  examPerformance?: ExamPerformanceItem[];
  topPerformers?: TopPerformerItem[];
  platformSummary?: PlatformSummary;
}

const EMPTY_PLATFORM_SUMMARY: PlatformSummary = {
  totalCourses: 0,
  publicCourses: 0,
  privateCourses: 0,
  totalEnrollments: 0,
  verifiedUsers: 0,
  unverifiedUsers: 0,
  activeExams: 0,
  pendingContactMessages: 0,
  inProgressContactMessages: 0,
  approvedReviews: 0,
  averageRating: 0,
};

const AdminDashboard = () => {
  const [dashboardData, setDashboardData] = useState<DashboardData>({
    stats: { totalExams: 0, completedExams: 0, averageScore: 0, rank: 0 },
    totalUsers: 0,
    usersByRole: [],
    upcomingExams: [],
    recentResults: [],
    performanceData: [],
    examPerformance: [],
    topPerformers: [],
    platformSummary: EMPTY_PLATFORM_SUMMARY,
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string>('');

  useEffect(() => {
    fetchDashboardData();
  }, []);

  const fetchDashboardData = async () => {
    try {
      setError('');
      const data: DashboardData = await apiService.getAdminDashboardData('all');
      setDashboardData({
        stats: data?.stats || { totalExams: 0, completedExams: 0, averageScore: 0, rank: 0 },
        totalUsers: data?.totalUsers || 0,
        usersByRole: data?.usersByRole || [],
        upcomingExams: data?.upcomingExams || [],
        recentResults: data?.recentResults || [],
        performanceData: data?.performanceData || [],
        examPerformance: data?.examPerformance || data?.performanceData || [],
        topPerformers: data?.topPerformers || [],
        platformSummary: data?.platformSummary || EMPTY_PLATFORM_SUMMARY,
      });
    } catch (err: unknown) {
      console.error('Failed to fetch admin dashboard data:', err);
      const message =
        err instanceof Error ? err.message : 'Unable to load admin dashboard statistics from server.';
      setError(message);
      setDashboardData({
        stats: { totalExams: 0, completedExams: 0, averageScore: 0, rank: 0 },
        totalUsers: 0,
        usersByRole: [],
        upcomingExams: [],
        recentResults: [],
        performanceData: [],
        examPerformance: [],
        topPerformers: [],
        platformSummary: EMPTY_PLATFORM_SUMMARY,
      });
    } finally {
      setLoading(false);
    }
  };

  const summary = dashboardData.platformSummary ?? EMPTY_PLATFORM_SUMMARY;
  const chartPerformance = dashboardData.examPerformance ?? dashboardData.performanceData ?? [];

  const stats = [
    {
      name: 'Total Users',
      value: dashboardData.totalUsers?.toLocaleString() || '0',
      subtitle: `${summary.verifiedUsers} verified · ${summary.unverifiedUsers} unverified`,
      icon: Users,
      color: 'from-purple-500 to-purple-600',
    },
    {
      name: 'Total Exams',
      value: dashboardData.stats?.totalExams?.toString() || '0',
      subtitle: `${summary.activeExams} active across ${summary.totalCourses} courses`,
      icon: FileText,
      color: 'from-teal-500 to-teal-600',
    },
    {
      name: 'Exam Attempts',
      value: dashboardData.stats?.completedExams?.toLocaleString() || '0',
      subtitle: `${summary.totalEnrollments} active course enrollments`,
      icon: BarChart3,
      color: 'from-blue-500 to-blue-600',
    },
    {
      name: 'Average Score',
      value: `${dashboardData.stats?.averageScore ?? 0}%`,
      subtitle: `${summary.approvedReviews} reviews (${summary.averageRating}/5 avg)`,
      icon: TrendingUp,
      color: 'from-green-500 to-green-600',
    },
  ];

  if (loading) {
    return (
      <DashboardLayout>
        <div className="flex items-center justify-center h-64">
          <div className="animate-spin rounded-full h-32 w-32 border-b-2 border-purple-600"></div>
        </div>
      </DashboardLayout>
    );
  }

  return (
    <DashboardLayout>
      <div className="space-y-6">
        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <h1 className="text-3xl font-bold text-gray-900">Admin Dashboard</h1>
            <p className="text-gray-600">Monitor system performance, courses, assessments, and support activity</p>
          </div>
          <div className="flex items-center gap-3">
            <Link
              to="/admin/analytics"
              className="inline-flex items-center px-4 py-2 rounded-xl bg-white border border-gray-200 text-sm font-semibold text-gray-700 hover:bg-gray-50 shadow-sm transition-colors"
            >
              <BarChart3 className="h-4 w-4 mr-2 text-purple-600" />
              Detailed Analytics
            </Link>
            <Link
              to="/admin/users"
              className="inline-flex items-center px-4 py-2 rounded-xl bg-gradient-to-r from-purple-600 to-indigo-600 text-sm font-semibold text-white hover:shadow-md transition-all"
            >
              <Users className="h-4 w-4 mr-2" />
              Manage Users
            </Link>
          </div>
        </div>

        {error && (
          <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 flex items-center justify-between text-red-800">
            <span className="text-sm font-medium">{error}</span>
            <button
              type="button"
              onClick={() => {
                setLoading(true);
                fetchDashboardData();
              }}
              className="rounded-lg bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-700"
            >
              Retry
            </button>
          </div>
        )}

        {/* Stats Grid (4 cards matching existing theme palette) */}
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
          {stats.map((stat, index) => (
            <motion.div
              key={stat.name}
              initial={{ opacity: 0, y: 20 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.5, delay: index * 0.1 }}
              className={`rounded-2xl p-6 shadow-xl border-2 transform hover:scale-105 transition-all duration-300 ${
                index === 0
                  ? 'bg-gradient-to-br from-purple-50 to-indigo-100 border-purple-200'
                  : index === 1
                    ? 'bg-gradient-to-br from-teal-50 to-cyan-100 border-teal-200'
                    : index === 2
                      ? 'bg-gradient-to-br from-blue-50 to-indigo-100 border-blue-200'
                      : 'bg-gradient-to-br from-green-50 to-emerald-100 border-green-200'
              }`}
            >
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-bold text-gray-700">{stat.name}</p>
                  <p className="text-3xl font-bold text-gray-900 mt-2">{stat.value}</p>
                  <p className="text-xs text-gray-600 mt-1">{stat.subtitle}</p>
                </div>
                <div className={`w-14 h-14 rounded-xl bg-gradient-to-br ${stat.color} flex items-center justify-center shadow-lg shrink-0`}>
                  <stat.icon className="h-7 w-7 text-white" />
                </div>
              </div>
            </motion.div>
          ))}
        </div>

        {/* Platform Operations Strip */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100 flex items-center justify-between">
            <div>
              <p className="text-sm font-semibold text-gray-600">Courses &amp; Enrollments</p>
              <p className="text-2xl font-bold text-gray-900 mt-1">
                {summary.totalCourses} Courses
              </p>
              <p className="text-xs text-gray-500 mt-1">
                {summary.publicCourses} Public · {summary.privateCourses} Private · {summary.totalEnrollments} Enrolled
              </p>
            </div>
            <div className="w-12 h-12 rounded-xl bg-indigo-50 flex items-center justify-center">
              <BookOpen className="h-6 w-6 text-indigo-600" />
            </div>
          </div>

          <Link
            to="/admin/contact-requests"
            className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100 flex items-center justify-between hover:border-purple-200 transition-colors"
          >
            <div>
              <p className="text-sm font-semibold text-gray-600">Support Requests</p>
              <p className="text-2xl font-bold text-gray-900 mt-1">
                {summary.pendingContactMessages} Pending
              </p>
              <p className="text-xs text-gray-500 mt-1">
                {summary.inProgressContactMessages} currently in progress
              </p>
            </div>
            <div className="w-12 h-12 rounded-xl bg-amber-50 flex items-center justify-center">
              <MessageSquare className="h-6 w-6 text-amber-600" />
            </div>
          </Link>

          <Link
            to="/admin/reviews"
            className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100 flex items-center justify-between hover:border-purple-200 transition-colors"
          >
            <div>
              <p className="text-sm font-semibold text-gray-600">Platform Reviews</p>
              <p className="text-2xl font-bold text-gray-900 mt-1">
                {summary.averageRating.toFixed(1)} / 5.0
              </p>
              <p className="text-xs text-gray-500 mt-1">
                Based on {summary.approvedReviews} approved user reviews
              </p>
            </div>
            <div className="w-12 h-12 rounded-xl bg-emerald-50 flex items-center justify-center">
              <Star className="h-6 w-6 text-emerald-600" />
            </div>
          </Link>
        </div>

        {/* Charts Row */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Users by Role Chart */}
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
            <h3 className="text-xl font-bold text-gray-900 mb-6">Users by Role</h3>
            <ResponsiveContainer width="100%" height={300}>
              <PieChart>
                <Pie
                  data={dashboardData.usersByRole}
                  cx="50%"
                  cy="50%"
                  innerRadius={60}
                  outerRadius={100}
                  paddingAngle={5}
                  dataKey="value"
                >
                  {(dashboardData.usersByRole ?? []).map((entry, index) => (
                    <Cell key={`cell-${index}`} fill={entry.color} />
                  ))}
                </Pie>
                <Tooltip />
              </PieChart>
            </ResponsiveContainer>
            <div className="flex flex-wrap justify-center gap-6 mt-4">
              {(dashboardData.usersByRole ?? []).map((entry, index) => (
                <div key={index} className="flex items-center">
                  <div
                    className="w-3 h-3 rounded-full mr-2"
                    style={{ backgroundColor: entry.color }}
                  ></div>
                  <span className="text-sm text-gray-700 font-medium">
                    {entry.name}: {entry.value}
                  </span>
                </div>
              ))}
            </div>
          </div>

          {/* Course / Subject Exam Performance */}
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
            <div className="flex items-center justify-between mb-6">
              <h3 className="text-xl font-bold text-gray-900">Average Score by Course</h3>
              <Link
                to="/admin/analytics"
                className="text-xs font-semibold text-purple-600 hover:text-purple-800 inline-flex items-center"
              >
                Full analytics <ArrowRight className="h-3.5 w-3.5 ml-1" />
              </Link>
            </div>
            {chartPerformance.length === 0 ? (
              <div className="h-[300px] flex items-center justify-center text-sm text-gray-500">
                No exam submissions recorded yet.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height={300}>
                <BarChart data={chartPerformance}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="subject" />
                  <YAxis domain={[0, 100]} />
                  <Tooltip />
                  <Bar dataKey="avgScore" name="Avg Score (%)" fill="#8B5CF6" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        {/* Recent Activity & Scheduled Exams */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* Recent Exam Submissions */}
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
            <div className="flex items-center justify-between mb-5">
              <h3 className="text-xl font-bold text-gray-900">Recent Exam Submissions</h3>
              <Link
                to="/leaderboard"
                className="text-xs font-semibold text-purple-600 hover:text-purple-800 inline-flex items-center"
              >
                Leaderboard <ArrowRight className="h-3.5 w-3.5 ml-1" />
              </Link>
            </div>
            {dashboardData.recentResults.length === 0 ? (
              <p className="text-sm text-gray-500 py-6 text-center">No student submissions recorded yet.</p>
            ) : (
              <div className="space-y-3">
                {dashboardData.recentResults.map((result) => (
                  <div
                    key={result.id}
                    className="flex items-center justify-between p-3.5 rounded-xl bg-gray-50 border border-gray-100"
                  >
                    <div className="min-w-0 pr-3">
                      <p className="text-sm font-semibold text-gray-900 truncate">
                        {result.studentName}
                      </p>
                      <p className="text-xs text-gray-500 truncate">
                        {result.examTitle} · {result.courseName}
                      </p>
                    </div>
                    <div className="text-right shrink-0">
                      <span
                        className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold ${
                          result.passed
                            ? 'bg-green-100 text-green-800'
                            : 'bg-red-100 text-red-800'
                        }`}
                      >
                        {result.passed && <CheckCircle className="h-3 w-3 mr-1" />}
                        {result.percentage}% ({result.score}/{result.totalMarks})
                      </span>
                      <p className="text-[11px] text-gray-400 mt-1">{result.date}</p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Active & Scheduled Exams */}
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
            <div className="flex items-center justify-between mb-5">
              <h3 className="text-xl font-bold text-gray-900">Active Exams</h3>
              <span className="text-xs font-medium text-gray-500">
                {summary.activeExams} active total
              </span>
            </div>
            {dashboardData.upcomingExams.length === 0 ? (
              <p className="text-sm text-gray-500 py-6 text-center">No active exams currently published.</p>
            ) : (
              <div className="space-y-3">
                {dashboardData.upcomingExams.map((exam) => (
                  <div
                    key={exam.id}
                    className="flex items-center justify-between p-3.5 rounded-xl bg-gray-50 border border-gray-100"
                  >
                    <div className="min-w-0 pr-3">
                      <p className="text-sm font-semibold text-gray-900 truncate">{exam.title}</p>
                      <p className="text-xs text-gray-500 truncate">
                        {exam.courseName} · {exam.totalMarks} marks
                      </p>
                    </div>
                    <div className="text-right shrink-0">
                      <span className="inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-semibold bg-purple-100 text-purple-800">
                        <Clock className="h-3 w-3 mr-1" />
                        {exam.duration} min
                      </span>
                      <p className="text-[11px] text-gray-400 mt-1">
                        {exam.startDate}
                        {exam.endDate ? ` -> ${exam.endDate}` : ''}
                      </p>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </DashboardLayout>
  );
};

export default AdminDashboard;
