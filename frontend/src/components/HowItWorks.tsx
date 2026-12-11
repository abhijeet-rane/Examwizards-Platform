import { ArrowRight } from 'lucide-react';
import { useNavigate } from 'react-router-dom';

const STEPS = [
  {
    number: '01',
    title: 'Configure Courses & Access',
    description:
      'Instructors publish open/paid courses or private email rosters. Verified students enroll directly or complete Razorpay verification.',
  },
  {
    number: '02',
    title: 'Author & Deliver Exams',
    description:
      'Instructors schedule exam windows with MCQ and multi-select questions. Students take tests in fullscreen with per-user draft protection.',
  },
  {
    number: '03',
    title: 'Evaluate & Export Results',
    description:
      'Submissions lock against duplicates, compute deterministic scores server-side, update course leaderboards, and generate downloadable scorecards.',
  },
];

const ROLES = [
  {
    role: 'Students',
    summary: 'Enroll in courses, attempt scheduled exams with draft protection, inspect per-exam results, and track course ranks.',
  },
  {
    role: 'Instructors',
    summary: 'Manage course rosters, create/edit multi-question assessments, inspect student completion logs, and review analytics.',
  },
  {
    role: 'Administrators',
    summary: 'Provision user roles directly, monitor time-filtered system metrics with CSV export, moderate reviews, and triage support tickets.',
  },
];

const HowItWorks = () => {
  const navigate = useNavigate();

  return (
    <section id="workflow" className="py-20 bg-white border-b border-slate-200">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col md:flex-row md:items-end justify-between gap-6 mb-14">
          <div className="max-w-2xl">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-2">
              Workflow
            </p>
            <h2 className="text-3xl sm:text-4xl font-bold tracking-tight text-slate-950 mb-3">
              From course setup to verified scorecard.
            </h2>
            <p className="text-base sm:text-lg text-slate-600">
              Clear separation of duties keeps authoring, student assessment, and system oversight predictable.
            </p>
          </div>
          <button
            type="button"
            onClick={() => navigate('/auth')}
            className="inline-flex items-center self-start md:self-auto px-4 py-2 rounded-md border border-slate-300 text-sm font-medium text-slate-800 hover:bg-slate-50 transition-colors"
          >
            Sign in or register
            <ArrowRight className="ml-2 h-4 w-4" aria-hidden="true" />
          </button>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
          {STEPS.map((step) => (
            <div key={step.number} className="pt-6 border-t-2 border-slate-900">
              <div className="text-xs font-mono font-semibold text-slate-500 mb-2">
                STEP {step.number}
              </div>
              <h3 className="text-lg font-semibold text-slate-950 mb-2">
                {step.title}
              </h3>
              <p className="text-sm text-slate-600 leading-relaxed">
                {step.description}
              </p>
            </div>
          ))}
        </div>

        <div className="mt-14 grid grid-cols-1 md:grid-cols-3 gap-6">
          {ROLES.map((item) => (
            <div
              key={item.role}
              className="rounded-lg border border-slate-200 bg-slate-50 p-6"
            >
              <div className="text-sm font-semibold text-slate-950 mb-1.5">
                {item.role}
              </div>
              <p className="text-sm text-slate-600 leading-relaxed">
                {item.summary}
              </p>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
};

export default HowItWorks;
