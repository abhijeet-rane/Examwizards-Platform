import { useState, useEffect } from 'react';
import { BarChart3, Users, FileText, Activity, Download } from 'lucide-react';
import { BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, LineChart, Line, PieChart, Pie, Cell } from 'recharts';
import DashboardLayout from '../../components/layout/DashboardLayout';
import { apiService } from '../../services/apiService';
import toast from 'react-hot-toast';

const SystemAnalytics = () => {
  const [analyticsData, setAnalyticsData] = useState<{
    overview: {
      totalUsers: number;
      totalExams: number;
      totalAttempts: number;
      averageScore: number;
    };
    userGrowth: Array<{ month: string; users: number }>;
    examPerformance: Array<{ subject: string; avgScore: number; attempts: number }>;
    topPerformers: Array<{ name: string; score: number; exams: number }>;
    systemUsage: Array<{ name: string; value: number; color: string }>;
  }>({
    overview: {
      totalUsers: 0,
      totalExams: 0,
      totalAttempts: 0,
      averageScore: 0
    },
    userGrowth: [],
    examPerformance: [],
    topPerformers: [],
    systemUsage: []
  });
  const [loading, setLoading] = useState(true);
  const [timeRange, setTimeRange] = useState('30d');
  const [error, setError] = useState<string>('');

  useEffect(() => {
    fetchAnalyticsData();
  }, [timeRange]);

  const fetchAnalyticsData = async () => {
    try {
      setError('');
      const data = await apiService.getAdminDashboardData(timeRange);
      setAnalyticsData({
        overview: {
          totalUsers: data?.totalUsers || 0,
          totalExams: data?.stats?.totalExams || 0,
          totalAttempts: data?.stats?.completedExams || 0,
          averageScore: data?.stats?.averageScore || 0
        },
        userGrowth: data?.userGrowth || [],
        examPerformance: data?.examPerformance || data?.performanceData || [],
        topPerformers: data?.topPerformers || [],
        systemUsage: data?.usersByRole || []
      });
    } catch (err: unknown) {
      console.error('Failed to fetch analytics data:', err);
      setError(err instanceof Error ? err.message : 'Unable to load system analytics from server.');
    } finally {
      setLoading(false);
    }
  };

  const handleExportReport = () => {
    const rows: string[][] = [
      ['Section', 'Metric / Label', 'Value', 'Extra'],
      ['Overview', 'Time Range', timeRange, ''],
      ['Overview', 'Total Users', String(analyticsData.overview.totalUsers), ''],
      ['Overview', 'Total Exams', String(analyticsData.overview.totalExams), ''],
      ['Overview', 'Exam Attempts', String(analyticsData.overview.totalAttempts), ''],
      ['Overview', 'Average Score (%)', String(analyticsData.overview.averageScore), ''],
      ...analyticsData.systemUsage.map(u => ['Users by Role', u.name, String(u.value), '']),
      ...analyticsData.examPerformance.map(e => ['Exam Performance', e.subject, String(e.avgScore), `${e.attempts} attempts`]),
      ...analyticsData.topPerformers.map(p => ['Top Performers', p.name, `${p.score}%`, `${p.exams} exams`]),
    ];

    const csv = rows
      .map(cols => cols.map(c => `"${String(c).replace(/"/g, '""')}"`).join(','))
      .join('\n');

    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = `examwizards-analytics-${timeRange}.csv`;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
    toast.success('Analytics report exported');
  };

  const stats = [
    {
      name: 'Total Users',
      value: analyticsData.overview.totalUsers.toLocaleString(),
      icon: Users,
      color: 'from-purple-500 to-purple-600'
    },
    {
      name: 'Total Exams',
      value: analyticsData.overview.totalExams.toString(),
      icon: FileText,
      color: 'from-teal-500 to-teal-600'
    },
    {
      name: 'Exam Attempts',
      value: analyticsData.overview.totalAttempts.toLocaleString(),
      icon: Activity,
      color: 'from-blue-500 to-blue-600'
    },
    {
      name: 'Average Score',
      value: `${analyticsData.overview.averageScore}%`,
      icon: BarChart3,
      color: 'from-green-500 to-green-600'
    }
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
        <div className="flex items-center justify-between">
          <div>
            <h1 className="text-3xl font-bold text-gray-900">System Analytics</h1>
            <p className="text-gray-600">Comprehensive system performance and usage analytics</p>
          </div>
          <div className="flex items-center space-x-4">
            <select
              aria-label="Analytics time range"
              value={timeRange}
              onChange={(e) => setTimeRange(e.target.value)}
              className="px-4 py-2 border border-gray-300 rounded-xl focus:ring-2 focus:ring-purple-500 focus:border-transparent"
            >
              <option value="7d">Last 7 days</option>
              <option value="30d">Last 30 days</option>
              <option value="90d">Last 90 days</option>
              <option value="1y">Last year</option>
            </select>
            <button
              type="button"
              onClick={handleExportReport}
              className="bg-gradient-to-r from-purple-600 to-teal-500 text-white px-6 py-2 rounded-xl font-semibold hover:shadow-lg transition-all duration-200 flex items-center"
            >
              <Download className="h-5 w-5 mr-2" />
              Export Report
            </button>
          </div>
        </div>

        {error && (
          <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 flex items-center justify-between text-red-800">
            <span className="text-sm font-medium">{error}</span>
            <button
              type="button"
              onClick={() => {
                setLoading(true);
                fetchAnalyticsData();
              }}
              className="rounded-lg bg-red-600 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-700"
            >
              Retry
            </button>
          </div>
        )}

        {/* Stats Grid */}
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
          {stats.map((stat) => (
            <div key={stat.name} className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-medium text-gray-600">{stat.name}</p>
                  <p className="text-3xl font-bold text-gray-900 mt-2">{stat.value}</p>
                </div>
                <div className={`w-12 h-12 rounded-xl bg-gradient-to-br ${stat.color} flex items-center justify-center`}>
                  <stat.icon className="h-6 w-6 text-white" />
                </div>
              </div>
            </div>
          ))}
        </div>

        {/* Charts Grid */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {/* User Growth Chart */}
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
            <h3 className="text-xl font-bold text-gray-900 mb-6">Monthly Active Learners</h3>
            {analyticsData.userGrowth.length === 0 ? (
              <div className="h-[300px] flex items-center justify-center text-sm text-gray-500">
                No enrollment or exam activity recorded in this time range.
              </div>
            ) : (
              <ResponsiveContainer width="100%" height={300}>
                <LineChart data={analyticsData.userGrowth}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="month" />
                  <YAxis />
                  <Tooltip />
                  <Line
                    type="monotone"
                    dataKey="users"
                    stroke="#8B5CF6"
                    strokeWidth={3}
                    dot={{ fill: '#8B5CF6', strokeWidth: 2, r: 6 }}
                  />
                </LineChart>
              </ResponsiveContainer>
            )}
          </div>

          {/* System Usage Chart */}
          <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
            <h3 className="text-xl font-bold text-gray-900 mb-6">System Usage</h3>
            <ResponsiveContainer width="100%" height={300}>
              <PieChart>
                <Pie
                  data={analyticsData.systemUsage}
                  cx="50%"
                  cy="50%"
                  innerRadius={60}
                  outerRadius={100}
                  paddingAngle={5}
                  dataKey="value"
                >
                  {analyticsData.systemUsage.map((entry, index) => (
                    <Cell key={`cell-${index}`} fill={entry.color} />
                  ))}
                </Pie>
                <Tooltip />
              </PieChart>
            </ResponsiveContainer>
            <div className="flex justify-center space-x-6 mt-4">
              {analyticsData.systemUsage.map((entry, index) => (
                <div key={index} className="flex items-center">
                  <div
                    className="w-3 h-3 rounded-full mr-2"
                    style={{ backgroundColor: entry.color }}
                  ></div>
                  <span className="text-sm text-gray-600">{entry.name}: {entry.value}</span>
                </div>
              ))}
            </div>
          </div>
        </div>

        {/* Exam Performance Chart */}
        <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
          <h3 className="text-xl font-bold text-gray-900 mb-6">Exam Performance by Subject</h3>
          {analyticsData.examPerformance.length === 0 ? (
            <div className="h-[300px] flex items-center justify-center text-sm text-gray-500">
              No exam submissions available for this time range.
            </div>
          ) : (
            <ResponsiveContainer width="100%" height={400}>
              <BarChart data={analyticsData.examPerformance}>
                <CartesianGrid strokeDasharray="3 3" />
                <XAxis dataKey="subject" />
                <YAxis />
                <Tooltip />
                <Bar dataKey="avgScore" fill="#8B5CF6" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          )}
        </div>

        {/* Top Performers */}
        <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
          <h3 className="text-xl font-bold text-gray-900 mb-6">Top Performers</h3>
          {analyticsData.topPerformers.length === 0 ? (
            <p className="text-sm text-gray-500">No completed student exam attempts in this time range.</p>
          ) : (
            <div className="space-y-4">
              {analyticsData.topPerformers.map((performer, index) => (
                <div key={index} className="flex items-center justify-between p-4 bg-gray-50 rounded-xl">
                  <div className="flex items-center space-x-4">
                    <div className="w-10 h-10 bg-gradient-to-r from-purple-500 to-teal-500 rounded-full flex items-center justify-center">
                      <span className="text-white font-medium">
                        {performer.name.split(' ').map(n => n[0]).join('')}
                      </span>
                    </div>
                    <div>
                      <h4 className="font-semibold text-gray-900">{performer.name}</h4>
                      <p className="text-sm text-gray-600">{performer.exams} exams completed</p>
                    </div>
                  </div>
                  <div className="text-right">
                    <div className="text-2xl font-bold text-purple-600">{performer.score}%</div>
                    <div className="text-sm text-gray-500">Average Score</div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </DashboardLayout>
  );
};

export default SystemAnalytics;