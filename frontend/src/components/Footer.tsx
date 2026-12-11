import { BookOpen, ArrowUp } from 'lucide-react';
import { Link } from 'react-router-dom';

const Footer = () => {
  const scrollToTop = () => {
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  return (
    <footer className="bg-slate-950 text-slate-400 border-t border-slate-800">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-12">
        <div className="grid grid-cols-1 md:grid-cols-12 gap-8">
          <div className="md:col-span-5">
            <div className="flex items-center gap-2.5 text-white font-semibold text-base mb-3">
              <span className="inline-flex h-7 w-7 items-center justify-center rounded-md bg-slate-800 border border-slate-700">
                <BookOpen className="h-3.5 w-3.5" aria-hidden="true" />
              </span>
              <span>ExamWizards</span>
            </div>
            <p className="text-sm text-slate-400 leading-relaxed max-w-sm">
              Online examination and course management platform built with Spring Boot, React, MySQL, and Redis.
            </p>
          </div>

          <div className="md:col-span-3">
            <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-300 mb-3">
              Platform
            </h4>
            <ul className="space-y-2 text-sm">
              <li><a href="#home" className="hover:text-white transition-colors">Overview</a></li>
              <li><a href="#features" className="hover:text-white transition-colors">Capabilities</a></li>
              <li><a href="#workflow" className="hover:text-white transition-colors">Workflow</a></li>
              <li><a href="#preview" className="hover:text-white transition-colors">Interface Preview</a></li>
            </ul>
          </div>

          <div className="md:col-span-4">
            <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-300 mb-3">
              Account &amp; Support
            </h4>
            <ul className="space-y-2 text-sm">
              <li><Link to="/auth" className="hover:text-white transition-colors">Sign In / Register</Link></li>
              <li><Link to="/forgot-password" className="hover:text-white transition-colors">Reset Password</Link></li>
              <li><a href="#reviews" className="hover:text-white transition-colors">Verified Reviews</a></li>
              <li><a href="#contact" className="hover:text-white transition-colors">Support Inquiry</a></li>
            </ul>
          </div>
        </div>

        <div className="mt-10 pt-6 border-t border-slate-800 flex flex-col sm:flex-row items-center justify-between gap-4 text-xs text-slate-500">
          <div>&copy; {new Date().getFullYear()} ExamWizards. All rights reserved.</div>
          <button
            type="button"
            onClick={scrollToTop}
            className="inline-flex items-center gap-1.5 text-slate-400 hover:text-white transition-colors"
          >
            <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Back to top</span>
          </button>
        </div>
      </div>
    </footer>
  );
};

export default Footer;
