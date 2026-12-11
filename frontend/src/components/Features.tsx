import {
  Users,
  Clock,
  CheckSquare,
  BarChart3,
  ShieldCheck,
  CreditCard,
  Trophy,
  MessageSquare,
} from 'lucide-react';

const FEATURES = [
  {
    icon: Users,
    title: 'Role-Based Workspaces',
    description:
      'Dedicated portals for Administrators, Instructors, and Students, plus direct admin provisioning and role management.',
  },
  {
    icon: CreditCard,
    title: 'Public & Private Courses',
    description:
      'Publish open or paid courses integrated with Razorpay checkout, or restrict private cohorts by uploaded CSV/XLSX email lists.',
  },
  {
    icon: Clock,
    title: 'Timed Fullscreen Delivery',
    description:
      'Countdown timers, per-user local draft auto-save, question flagging, and automatic submission when exam duration expires.',
  },
  {
    icon: CheckSquare,
    title: 'Deterministic Grading',
    description:
      'Objective evaluation on the server for single-choice MCQs and partial-credit multi-select questions with custom mark weights.',
  },
  {
    icon: BarChart3,
    title: 'Analytics & CSV/PDF Reports',
    description:
      'Instructor exam breakdowns, admin system analytics across selectable ranges, CSV exports, and printable student scorecards.',
  },
  {
    icon: ShieldCheck,
    title: 'Exam Integrity & RBAC',
    description:
      'Stateless JWT auth, email verification, optimistic locking (@Version), and answer-key redaction until exams are submitted.',
  },
  {
    icon: Trophy,
    title: 'Privacy-Safe Leaderboards',
    description:
      'Course-authorized rankings sorted by percentage and completion time without exposing participant emails or submitted answers.',
  },
  {
    icon: MessageSquare,
    title: 'Support & AI Assistance',
    description:
      'Tracked reference-numbered contact inquiries for administrators alongside a rate-limited Gemini assistant for navigation help.',
  },
];

const Features = () => {
  return (
    <section id="features" className="py-20 bg-slate-50 border-b border-slate-200">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="max-w-2xl mb-14">
          <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-2">
            Core Capabilities
          </p>
          <h2 className="text-3xl sm:text-4xl font-bold tracking-tight text-slate-950 mb-4">
            Built around real academic workflows.
          </h2>
          <p className="text-base sm:text-lg text-slate-600 leading-relaxed">
            Every workflow connects course access, secure assessment delivery, automated grading,
            and institutional reporting under strict server validation.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 border border-slate-200 rounded-xl bg-white overflow-hidden divide-y md:divide-y-0 md:divide-x divide-slate-200">
          {FEATURES.map((feature, index) => (
            <div
              key={feature.title}
              className={`p-6 sm:p-7 ${index >= 4 ? 'lg:border-t lg:border-slate-200' : ''} ${
                index >= 2 && index < 4 ? 'md:border-t lg:border-t-0 md:border-slate-200' : ''
              }`}
            >
              <div className="w-10 h-10 rounded-lg border border-slate-200 bg-slate-50 flex items-center justify-center mb-5 text-slate-800">
                <feature.icon className="h-5 w-5" aria-hidden="true" />
              </div>
              <h3 className="text-base font-semibold text-slate-950 mb-2">
                {feature.title}
              </h3>
              <p className="text-sm text-slate-600 leading-relaxed">
                {feature.description}
              </p>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
};

export default Features;
