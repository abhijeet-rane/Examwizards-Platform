import { Shield, Server, Accessibility } from 'lucide-react';

const PILLARS = [
  {
    icon: Shield,
    title: 'Strict Access Boundaries',
    description:
      'Method-level RBAC, ownership verification on courses/results, and server-side answer-key redaction until exams are submitted.',
  },
  {
    icon: Server,
    title: 'Resilient Persistence & Caching',
    description:
      'Spring Boot and MySQL 8 backed by Redis cache-aside with graceful DB fallback, optimistic locking, and unique submission constraints.',
  },
  {
    icon: Accessibility,
    title: 'Accessible Assessment UX',
    description:
      'Consistent modal confirmations, honest retry states, keyboard navigation landmarks, and clear exam timer/flag indicators.',
  },
];

const ARCHITECTURE_SPECS = [
  { label: 'Core Backend', value: 'Java 17 · Spring Boot · JPA' },
  { label: 'Persistence & Cache', value: 'MySQL 8 · Redis Cache-Aside' },
  { label: 'Payment Verification', value: 'Razorpay Order & HMAC Verify' },
  { label: 'Frontend Client', value: 'React 18 · TypeScript · Tailwind' },
];

const About = () => {
  return (
    <section id="about" className="py-20 bg-white border-b border-slate-200">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-start">
          <div className="lg:col-span-5">
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-2">
              Engineering Foundation
            </p>
            <h2 className="text-3xl sm:text-4xl font-bold tracking-tight text-slate-950 mb-4">
              Designed for reliable assessment under load.
            </h2>
            <p className="text-base text-slate-600 leading-relaxed mb-8">
              ExamWizards separates course administration, payment settlement, timed exam delivery,
              and scoring behind explicit API contracts so concurrent submissions stay consistent.
            </p>

            <div className="border border-slate-200 rounded-xl divide-y divide-slate-200 bg-slate-50">
              {ARCHITECTURE_SPECS.map((spec) => (
                <div key={spec.label} className="px-4 py-3 flex items-center justify-between gap-4 text-sm">
                  <span className="text-slate-500 font-medium">{spec.label}</span>
                  <span className="text-slate-900 font-mono text-xs sm:text-sm text-right">{spec.value}</span>
                </div>
              ))}
            </div>
          </div>

          <div className="lg:col-span-7 space-y-4">
            {PILLARS.map((pillar) => (
              <div
                key={pillar.title}
                className="rounded-xl border border-slate-200 bg-white p-6 flex items-start gap-4"
              >
                <div className="w-10 h-10 rounded-lg border border-slate-200 bg-slate-50 flex items-center justify-center shrink-0 text-slate-800">
                  <pillar.icon className="h-5 w-5" aria-hidden="true" />
                </div>
                <div>
                  <h3 className="text-base font-semibold text-slate-950 mb-1.5">
                    {pillar.title}
                  </h3>
                  <p className="text-sm text-slate-600 leading-relaxed">
                    {pillar.description}
                  </p>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
};

export default About;
