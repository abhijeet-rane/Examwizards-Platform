import { useState, useEffect } from 'react';
import { Star, ChevronLeft, ChevronRight } from 'lucide-react';
import { apiService } from '../services/apiService';

interface Review {
  id: number;
  content: string;
  rating: number;
  createdAt: string;
  user: {
    id: number;
    fullName: string;
    username: string;
    role: string;
    avatarUrl?: string;
  };
}

interface ReviewStats {
  totalReviews: number;
  averageRating: number;
}

const Testimonials = () => {
  const [currentIndex, setCurrentIndex] = useState(0);
  const [reviews, setReviews] = useState<Review[]>([]);
  const [stats, setStats] = useState<ReviewStats | null>(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let mounted = true;
    const fetchReviews = async () => {
      try {
        setLoading(true);
        const [reviewsResponse, statsResponse] = await Promise.all([
          apiService.getRecentReviews(6),
          apiService.getReviewStatistics(),
        ]);

        if (!mounted) return;
        if (reviewsResponse.success && Array.isArray(reviewsResponse.reviews)) {
          setReviews(reviewsResponse.reviews);
        }
        if (statsResponse.success && statsResponse.statistics) {
          setStats(statsResponse.statistics);
        }
      } catch (error) {
        console.error('Error fetching reviews:', error);
      } finally {
        if (mounted) {
          setLoading(false);
        }
      }
    };

    fetchReviews();
    return () => {
      mounted = false;
    };
  }, []);

  const getRoleDisplay = (role: string) => {
    switch (role.toLowerCase()) {
      case 'student':
        return 'Student';
      case 'instructor':
        return 'Instructor';
      case 'admin':
        return 'Administrator';
      default:
        return role;
    }
  };

  const truncateText = (text: string, maxLength = 260) => {
    if (text.length <= maxLength) return text;
    const sliced = text.substring(0, maxLength);
    const lastSpace = sliced.lastIndexOf(' ');
    return (lastSpace > maxLength * 0.7 ? sliced.substring(0, lastSpace) : sliced) + '...';
  };

  const nextTestimonial = () => {
    if (reviews.length === 0) return;
    setCurrentIndex((prev) => (prev + 1) % reviews.length);
  };

  const prevTestimonial = () => {
    if (reviews.length === 0) return;
    setCurrentIndex((prev) => (prev - 1 + reviews.length) % reviews.length);
  };

  const currentReview = reviews[currentIndex];

  return (
    <section id="reviews" className="py-20 bg-slate-50 border-b border-slate-200">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="flex flex-col md:flex-row md:items-end justify-between gap-6 mb-12">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-2">
              Community Feedback
            </p>
            <h2 className="text-3xl sm:text-4xl font-bold tracking-tight text-slate-950 mb-3">
              Verified platform reviews.
            </h2>
            <p className="text-base text-slate-600 max-w-xl">
              Feedback submitted directly by authenticated students and instructors using ExamWizards.
            </p>
          </div>

          <div className="inline-flex items-center gap-3 px-4 py-2.5 rounded-lg border border-slate-200 bg-white self-start md:self-auto">
            <div className="flex items-center gap-0.5" aria-hidden="true">
              {[...Array(5)].map((_, i) => (
                <Star key={i} className="h-4 w-4 text-amber-500 fill-current" />
              ))}
            </div>
            <span className="text-sm font-semibold text-slate-900 tabular-nums">
              {stats ? stats.averageRating.toFixed(1) : '0.0'} / 5.0
            </span>
            <span className="text-xs text-slate-500 border-l border-slate-200 pl-3">
              {stats ? stats.totalReviews : 0} reviews
            </span>
          </div>
        </div>

        {loading && (
          <div className="rounded-xl border border-slate-200 bg-white p-8">
            <div className="h-5 w-40 bg-slate-100 rounded mb-4 animate-pulse" />
            <div className="h-4 w-full bg-slate-100 rounded mb-2 animate-pulse" />
            <div className="h-4 w-3/4 bg-slate-100 rounded animate-pulse" />
          </div>
        )}

        {!loading && reviews.length === 0 && (
          <div className="rounded-xl border border-slate-200 bg-white p-8 text-center">
            <h3 className="text-base font-semibold text-slate-900 mb-1">No reviews submitted yet</h3>
            <p className="text-sm text-slate-600">
              Reviews submitted by registered students and instructors appear here automatically.
            </p>
          </div>
        )}

        {!loading && currentReview && (
          <div className="rounded-xl border border-slate-200 bg-white p-6 sm:p-10 shadow-sm">
            <div className="flex items-center justify-between gap-4 pb-6 mb-6 border-b border-slate-100">
              <div className="flex items-center gap-1" aria-label={`Rated ${currentReview.rating} out of 5`}>
                {[...Array(5)].map((_, i) => (
                  <Star
                    key={i}
                    className={`h-4 w-4 ${
                      i < currentReview.rating
                        ? 'text-amber-500 fill-current'
                        : 'text-slate-200 fill-current'
                    }`}
                    aria-hidden="true"
                  />
                ))}
              </div>

              {reviews.length > 1 && (
                <div className="flex items-center gap-2">
                  <span className="text-xs text-slate-500 mr-1 tabular-nums">
                    {currentIndex + 1} / {reviews.length}
                  </span>
                  <button
                    type="button"
                    onClick={prevTestimonial}
                    aria-label="Previous review"
                    className="p-2 rounded-md border border-slate-200 text-slate-700 hover:bg-slate-50 transition-colors"
                  >
                    <ChevronLeft className="h-4 w-4" aria-hidden="true" />
                  </button>
                  <button
                    type="button"
                    onClick={nextTestimonial}
                    aria-label="Next review"
                    className="p-2 rounded-md border border-slate-200 text-slate-700 hover:bg-slate-50 transition-colors"
                  >
                    <ChevronRight className="h-4 w-4" aria-hidden="true" />
                  </button>
                </div>
              )}
            </div>

            <blockquote className="text-lg sm:text-xl text-slate-800 leading-relaxed font-normal mb-8">
              &ldquo;{truncateText(currentReview.content)}&rdquo;
            </blockquote>

            <div className="flex flex-wrap items-center justify-between gap-4">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-full bg-slate-900 text-white flex items-center justify-center text-sm font-semibold">
                  {(currentReview.user.fullName || currentReview.user.username).charAt(0).toUpperCase()}
                </div>
                <div>
                  <div className="text-sm font-semibold text-slate-950">
                    {currentReview.user.fullName || currentReview.user.username}
                  </div>
                  <div className="text-xs text-slate-500">
                    Verified {getRoleDisplay(currentReview.user.role)}
                  </div>
                </div>
              </div>

              <div className="text-xs text-slate-500">
                {new Date(currentReview.createdAt).toLocaleDateString('en-US', {
                  month: 'short',
                  year: 'numeric',
                })}
              </div>
            </div>
          </div>
        )}
      </div>
    </section>
  );
};

export default Testimonials;
