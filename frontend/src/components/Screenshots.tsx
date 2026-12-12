import { useState, useEffect } from 'react';
import { Maximize2, X } from 'lucide-react';
import instructorDashboard from '../assets/instructor_dashboard.png';
import exam from '../assets/exam.png';
import result from '../assets/result.png';
import adminDashboard from '../assets/admin_dashboard.png';

interface ScreenItem {
  id: string;
  title: string;
  role: string;
  description: string;
  image: string;
}

const SCREENS: ScreenItem[] = [
  {
    id: 'instructor',
    title: 'Instructor Console',
    role: 'Instructor View',
    description:
      'Create public or private courses, manage student enrollment rosters, schedule exams, and monitor completion rates.',
    image: instructorDashboard,
  },
  {
    id: 'exam',
    title: 'Student Exam Runner',
    role: 'Student View',
    description:
      'Distraction-free fullscreen workspace featuring question flagging, navigation grid, timer warnings, and per-user draft saving.',
    image: exam,
  },
  {
    id: 'result',
    title: 'Results & PDF Scorecards',
    role: 'Student View',
    description:
      'Immediate score calculation with answer explanations post-submission, grade badges, and downloadable report snapshots.',
    image: result,
  },
  {
    id: 'admin',
    title: 'Administrator Panel',
    role: 'Admin View',
    description:
      'Provision users across all roles, export time-range analytics CSVs, moderate reviews, and resolve support tickets.',
    image: adminDashboard,
  },
];

const Screenshots = () => {
  const [selectedId, setSelectedId] = useState<string>(SCREENS[0].id);
  const [modalScreen, setModalScreen] = useState<ScreenItem | null>(null);

  useEffect(() => {
    if (!modalScreen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setModalScreen(null);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [modalScreen]);

  const activeScreen = SCREENS.find((s) => s.id === selectedId) ?? SCREENS[0];

  return (
    <section id="preview" className="py-20 bg-slate-50 border-b border-slate-200">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="max-w-2xl mb-12">
          <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-2">
            Interface Walkthrough
          </p>
          <h2 className="text-3xl sm:text-4xl font-bold tracking-tight text-slate-950 mb-4">
            Consistent across every role.
          </h2>
          <p className="text-base sm:text-lg text-slate-600">
            Select a module below to inspect the live dashboard and examination layouts.
          </p>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
          {/* Selector Rail */}
          <div className="lg:col-span-4 space-y-2" role="tablist" aria-label="Platform screens">
            {SCREENS.map((screen) => {
              const selected = screen.id === activeScreen.id;
              return (
                <button
                  key={screen.id}
                  type="button"
                  role="tab"
                  aria-selected={selected}
                  onClick={() => setSelectedId(screen.id)}
                  className={`w-full text-left p-4 rounded-lg border transition-colors ${
                    selected
                      ? 'bg-white border-slate-900 shadow-sm'
                      : 'bg-transparent border-slate-200 hover:bg-white/70 hover:border-slate-300'
                  }`}
                >
                  <div className="flex items-center justify-between mb-1">
                    <span className="text-sm font-semibold text-slate-950">
                      {screen.title}
                    </span>
                    <span className="text-[11px] font-medium px-2 py-0.5 rounded bg-slate-100 text-slate-600">
                      {screen.role}
                    </span>
                  </div>
                  <p className="text-xs text-slate-600 leading-relaxed">
                    {screen.description}
                  </p>
                </button>
              );
            })}
          </div>

          {/* Active Screen Frame */}
          <div className="lg:col-span-8">
            <div className="rounded-xl border border-slate-200 bg-white p-3 shadow-sm">
              <div className="flex items-center justify-between px-2 pb-3 border-b border-slate-100 mb-3">
                <div>
                  <span className="text-sm font-semibold text-slate-900">{activeScreen.title}</span>
                  <span className="ml-2 text-xs text-slate-500">· {activeScreen.role}</span>
                </div>
                <button
                  type="button"
                  onClick={() => setModalScreen(activeScreen)}
                  aria-label={`Expand ${activeScreen.title} screenshot`}
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-md border border-slate-200 text-xs font-medium text-slate-700 hover:bg-slate-50 transition-colors"
                >
                  <Maximize2 className="h-3.5 w-3.5" aria-hidden="true" />
                  Expand
                </button>
              </div>
              <div
                onClick={() => setModalScreen(activeScreen)}
                className="overflow-hidden rounded-lg border border-slate-200 bg-white cursor-pointer"
              >
                <img
                  src={activeScreen.image}
                  alt={activeScreen.title}
                  loading="lazy"
                  decoding="async"
                  className="w-full h-auto block object-contain"
                />
              </div>
            </div>
          </div>
        </div>

        {/* Enlarged Modal */}
        {modalScreen && (
          <div
            role="dialog"
            aria-modal="true"
            aria-labelledby="preview-modal-title"
            className="fixed inset-0 bg-slate-950/75 flex items-center justify-center z-50 p-4"
            onClick={() => setModalScreen(null)}
          >
            <div
              className="max-w-5xl w-full bg-white rounded-xl border border-slate-200 p-4 sm:p-6 shadow-2xl"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="flex items-start justify-between gap-4 mb-4">
                <div>
                  <h3 id="preview-modal-title" className="text-lg font-semibold text-slate-950">
                    {modalScreen.title}
                  </h3>
                  <p className="text-sm text-slate-600">{modalScreen.description}</p>
                </div>
                <button
                  type="button"
                  onClick={() => setModalScreen(null)}
                  aria-label="Close preview"
                  className="p-2 rounded-md border border-slate-200 text-slate-600 hover:bg-slate-100 transition-colors"
                >
                  <X className="h-4 w-4" aria-hidden="true" />
                </button>
              </div>
              <div className="bg-white rounded-lg border border-slate-200 overflow-hidden flex items-center justify-center">
                <img
                  src={modalScreen.image}
                  alt={modalScreen.title}
                  decoding="async"
                  className="w-full h-auto max-h-[78vh] block object-contain"
                />
              </div>
            </div>
          </div>
        )}
      </div>
    </section>
  );
};

export default Screenshots;
