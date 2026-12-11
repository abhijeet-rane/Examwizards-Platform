import { useState, useEffect } from 'react';
import { Menu, X, BookOpen } from 'lucide-react';
import { useNavigate } from 'react-router-dom';

const NAV_ITEMS = [
  { name: 'Overview', href: '#home' },
  { name: 'Features', href: '#features' },
  { name: 'Workflow', href: '#workflow' },
  { name: 'Preview', href: '#preview' },
  { name: 'Reviews', href: '#reviews' },
  { name: 'Contact', href: '#contact' },
];

const Header = () => {
  const [isMenuOpen, setIsMenuOpen] = useState(false);
  const [isScrolled, setIsScrolled] = useState(false);
  const [activeSection, setActiveSection] = useState('Overview');
  const navigate = useNavigate();

  useEffect(() => {
    const handleScroll = () => {
      setIsScrolled(window.scrollY > 16);

      const offsets = NAV_ITEMS.map((item) => {
        const el = document.querySelector(item.href);
        if (!el) return { name: item.name, top: Infinity };
        return { name: item.name, top: el.getBoundingClientRect().top };
      });

      const current = offsets.reduce(
        (closest, item) => (item.top <= 120 && item.top > -450 ? item : closest),
        { name: 'Overview', top: Infinity }
      );

      if (current.top !== Infinity) {
        setActiveSection(current.name);
      }
    };

    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => window.removeEventListener('scroll', handleScroll);
  }, []);

  const handleNavClick = (item: { name: string; href: string }) => {
    setActiveSection(item.name);
    const target = document.querySelector(item.href);
    if (target) {
      target.scrollIntoView({ behavior: 'smooth' });
    }
    setIsMenuOpen(false);
  };

  return (
    <header
      className={`fixed inset-x-0 top-0 z-50 transition-colors duration-200 border-b ${
        isScrolled
          ? 'bg-white/95 backdrop-blur border-slate-200'
          : 'bg-white/90 backdrop-blur border-slate-100'
      }`}
    >
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex h-16 items-center justify-between">
          <a
            href="#home"
            onClick={(e) => {
              e.preventDefault();
              handleNavClick(NAV_ITEMS[0]);
            }}
            className="flex items-center gap-2.5 text-slate-900 font-semibold tracking-tight text-lg"
          >
            <span className="inline-flex h-8 w-8 items-center justify-center rounded-md bg-slate-900 text-white">
              <BookOpen className="h-4 w-4" aria-hidden="true" />
            </span>
            <span>ExamWizards</span>
          </a>

          <nav aria-label="Landing navigation" className="hidden md:flex items-center gap-1">
            {NAV_ITEMS.map((item) => {
              const active = activeSection === item.name;
              return (
                <a
                  key={item.name}
                  href={item.href}
                  onClick={(e) => {
                    e.preventDefault();
                    handleNavClick(item);
                  }}
                  className={`px-3 py-1.5 rounded-md text-sm font-medium transition-colors ${
                    active
                      ? 'bg-slate-100 text-slate-950'
                      : 'text-slate-600 hover:text-slate-900 hover:bg-slate-50'
                  }`}
                >
                  {item.name}
                </a>
              );
            })}
          </nav>

          <div className="hidden md:flex items-center gap-3">
            <button
              type="button"
              onClick={() => navigate('/auth')}
              className="px-3 py-1.5 text-sm font-medium text-slate-700 hover:text-slate-950 transition-colors"
            >
              Sign in
            </button>
            <button
              type="button"
              onClick={() => navigate('/auth')}
              className="px-4 py-2 rounded-md bg-slate-900 text-white text-sm font-medium hover:bg-slate-800 transition-colors"
            >
              Get started
            </button>
          </div>

          <button
            type="button"
            aria-label={isMenuOpen ? 'Close navigation menu' : 'Open navigation menu'}
            aria-expanded={isMenuOpen}
            onClick={() => setIsMenuOpen(!isMenuOpen)}
            className="md:hidden p-2 rounded-md text-slate-700 hover:bg-slate-100 transition-colors"
          >
            {isMenuOpen ? (
              <X className="h-5 w-5" aria-hidden="true" />
            ) : (
              <Menu className="h-5 w-5" aria-hidden="true" />
            )}
          </button>
        </div>

        {isMenuOpen && (
          <div className="md:hidden border-t border-slate-200 py-4 space-y-1 bg-white">
            {NAV_ITEMS.map((item) => {
              const active = activeSection === item.name;
              return (
                <a
                  key={item.name}
                  href={item.href}
                  onClick={(e) => {
                    e.preventDefault();
                    handleNavClick(item);
                  }}
                  className={`block px-3 py-2 rounded-md text-sm font-medium transition-colors ${
                    active
                      ? 'bg-slate-100 text-slate-950'
                      : 'text-slate-600 hover:text-slate-900 hover:bg-slate-50'
                  }`}
                >
                  {item.name}
                </a>
              );
            })}
            <div className="pt-3 mt-3 border-t border-slate-200 flex flex-col gap-2 px-1">
              <button
                type="button"
                onClick={() => {
                  navigate('/auth');
                  setIsMenuOpen(false);
                }}
                className="w-full py-2 px-3 rounded-md border border-slate-300 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Sign in
              </button>
              <button
                type="button"
                onClick={() => {
                  navigate('/auth');
                  setIsMenuOpen(false);
                }}
                className="w-full py-2 px-3 rounded-md bg-slate-900 text-white text-sm font-medium hover:bg-slate-800"
              >
                Get started
              </button>
            </div>
          </div>
        )}
      </div>
    </header>
  );
};

export default Header;
