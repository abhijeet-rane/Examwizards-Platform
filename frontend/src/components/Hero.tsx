import { useState, useEffect } from 'react';
import { ArrowRight, CheckCircle2 } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { apiService } from '../services/apiService';
import examPreview from '../assets/exam.png';
import instructorPreview from '../assets/instructor_dashboard.png';
import resultPreview from '../assets/result.png';

interface PublicStats {
  activeUsers: number;
  examsCompleted: number;
  totalCourses: number;
  totalEnrollments: number;
  totalExams: number;
}

const PREVIEW_TABS = [
  { id: 'exam', label: 'Exam Runner', image: examPreview, caption: 'Timed fullscreen workspace with question palette and auto-save' },
  { id: 'instructor', label: 'Instructor Portal', image: instructorPreview, caption: 'Course rosters, exam scheduling, and response analytics' },
  { id: 'result', label: 'Instant Results', image: resultPreview, caption: 'Per-exam scorecards with exportable PDF score summaries' },
] as const;

const Hero = () => {
  const navigate = useNavigate();
  const [activeTab, setActiveTab] = useState<'exam' | 'instructor' | 'result'>('exam');
  const [stats, setStats] = useState<PublicStats>({
    activeUsers: 0,
    examsCompleted: 0,
    totalCourses: 0,
    totalEnrollments: 0,
    totalExams: 0,
  });
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    const fetchStats = async () => {
      try {
        const data = await apiService.getPublicStats();
        if (mounted && data) {
          setStats({
            activeUsers: Number(data.activeUsers) || 0,
            examsCompleted: Number(data.examsCompleted) || 0,
            totalCourses: Number(data.totalCourses) || 0,
            totalEnrollments: Number(data.totalEnrollments) || 0,
            totalExams: Number(data.totalExams) || 0,
          });
        }
      } catch (error: unknown) {
        console.error('Failed to fetch live stats:', error);
      } finally {
        if (mounted) {
          setLoading(false);
        }
      }
    };

    fetchStats();
    const interval = setInterval(() => {
      if (!document.hidden) {
        fetchStats();
      }
    }, 30000);
    return () => {
      mounted = false;
      clearInterval(interval);
    };
  }, []);

  const currentPreview = PREVIEW_TABS.find((t) => t.id === activeTab) ?? PREVIEW_TABS[0];

  const statItems = [
    { label: 'Registered users', value: stats.activeUsers },
    { label: 'Exam submissions', value: stats.examsCompleted },
    { label: 'Courses', value: stats.totalCourses },
    { label: 'Published exams', value: stats.totalExams },
  ];

  return (
    <section id="home" className="pt-28 pb-16 md:pt-32 md:pb-24 bg-white border-b border-slate-200">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-center">
          {/* Left column: clear copy & actions */}
          <div className="lg:col-span-6 space-y-6">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-md border border-slate-200 bg-slate-50 text-xs font-medium text-slate-700">
              <span className="h-1.5 w-1.5 rounded-full bg-emerald-600" aria-hidden="true" />
              <span>Course-Gated Online Examination Platform</span>
            </div>

            <h1 className="text-4xl sm:text-5xl font-bold tracking-tight text-slate-950 leading-[1.1]">
              Structured exams and instant evaluation for academic teams.
            </h1>

            <p className="text-lg text-slate-600 leading-relaxed max-w-xl">
              Manage public catalogs, private CSV-whitelisted cohorts, paid enrollments via Razorpay,
              and timed fullscreen assessments in one unified workspace for administrators, instructors, and students.
            </p>

            <ul className="space-y-2.5 text-sm text-slate-600 pt-1">
              <li className="flex items-center gap-2.5">
                <CheckCircle2 className="h-4 w-4 text-slate-800 shrink-0" aria-hidden="true" />
                <span>Server-enforced exam windows, single-attempt locks, and redacted answer keys</span>
              </li>
              <li className="flex items-center gap-2.5">
                <CheckCircle2 className="h-4 w-4 text-slate-800 shrink-0" aria-hidden="true" />
                <span>Instant MCQ &amp; multi-select partial-credit grading with downloadable PDFs</span>
              </li>
            </ul>

            <div className="flex flex-wrap items-center gap-3 pt-2">
              <button
                type="button"
                onClick={() => navigate('/auth')}
                className="inline-flex items-center justify-center px-5 py-2.5 rounded-md bg-slate-900 text-white text-sm font-medium hover:bg-slate-800 transition-colors"
              >
                Start with your account
                <ArrowRight className="ml-2 h-4 w-4" aria-hidden="true" />
              </button>
              <a
                href="#features"
                className="inline-flex items-center justify-center px-5 py-2.5 rounded-md border border-slate-300 bg-white text-slate-700 text-sm font-medium hover:bg-slate-50 hover:text-slate-900 transition-colors"
              >
                Explore capabilities
              </a>
            </div>
          </div>

          {/* Right column: grounded UI preview switcher */}
          <div className="lg:col-span-6">
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-2 sm:p-3 shadow-sm">
              <div className="flex items-center justify-between gap-2 pb-2.5 px-1">
                <div className="flex items-center gap-1.5" aria-hidden="true">
                  <span className="h-2.5 w-2.5 rounded-full bg-slate-300" />
                  <span className="h-2.5 w-2.5 rounded-full bg-slate-300" />
                  <span className="h-2.5 w-2.5 rounded-full bg-slate-300" />
                </div>
                <div className="flex items-center gap-1 rounded-md bg-white border border-slate-200 p-0.5">
                  {PREVIEW_TABS.map((tab) => (
                    <button
                      key={tab.id}
                      type="button"
                      onClick={() => setActiveTab(tab.id)}
                      className={`px-2.5 py-1 rounded text-xs font-medium transition-colors ${
                        activeTab === tab.id
                          ? 'bg-slate-900 text-white'
                          : 'text-slate-600 hover:text-slate-900'
                      }`}
                    >
                      {tab.label}
                    </button>
                  ))}
                </div>
              </div>

              <div className="overflow-hidden rounded-lg border border-slate-200 bg-white aspect-[16/10]">
                <img
                  src={currentPreview.image}
                  alt={currentPreview.label}
                  loading="eager"
                  decoding="async"
                  className="w-full h-full object-cover object-top"
                />
              </div>

              <p className="mt-2.5 px-1 text-xs text-slate-500">
                {currentPreview.caption}
              </p>
            </div>
          </div>
        </div>

        {/* Live Platform Metrics */}
        <div className="mt-14 pt-8 border-t border-slate-200 grid grid-cols-2 md:grid-cols-4 gap-8">
          {statItems.map((item) => (
            <div key={item.label}>
              <div className="text-2xl sm:text-3xl font-semibold tracking-tight text-slate-950 tabular-nums">
                {loading ? (
                  <span className="inline-block h-8 w-14 rounded bg-slate-100 animate-pulse" />
                ) : (
                  item.value.toLocaleString()
                )}
              </div>
              <div className="mt-1 text-sm text-slate-500">{item.label}</div>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
};

export default Hero;
