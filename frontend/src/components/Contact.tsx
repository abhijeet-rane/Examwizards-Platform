import { useState } from 'react';
import { Mail, MapPin, Send, CheckCircle2, Clock } from 'lucide-react';
import { apiService } from '../services/apiService';

const INQUIRY_TYPES = [
  { value: '', label: 'Select inquiry type' },
  { value: 'support', label: 'Technical Support' },
  { value: 'partnership', label: 'Institutional Partnership' },
  { value: 'bug-report', label: 'Bug Report' },
  { value: 'feature-request', label: 'Feature Request' },
  { value: 'demo', label: 'Platform Walkthrough' },
  { value: 'other', label: 'General Inquiry' },
];

const Contact = () => {
  const [formData, setFormData] = useState({
    name: '',
    email: '',
    inquiryType: '',
    message: '',
  });
  const [isSubmitted, setIsSubmitted] = useState(false);
  const [referenceNumber, setReferenceNumber] = useState('');
  const [errors, setErrors] = useState({
    name: '',
    email: '',
    inquiryType: '',
    message: '',
    general: '',
  });
  const [isLoading, setIsLoading] = useState(false);

  const validateEmail = (email: string): boolean => {
    const emailRegex =
      /^[a-zA-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)*$/;
    return emailRegex.test(email);
  };

  const validate = () => {
    let valid = true;
    const nextErrors = { name: '', email: '', inquiryType: '', message: '', general: '' };

    if (!formData.name.trim()) {
      nextErrors.name = 'Name is required.';
      valid = false;
    } else if (!/^[A-Za-z\s]+$/.test(formData.name.trim())) {
      nextErrors.name = 'Name may only contain letters and spaces.';
      valid = false;
    }

    if (!formData.email.trim()) {
      nextErrors.email = 'Email is required.';
      valid = false;
    } else if (!validateEmail(formData.email.trim())) {
      nextErrors.email = 'Please enter a valid email address.';
      valid = false;
    }

    if (!formData.inquiryType) {
      nextErrors.inquiryType = 'Please select an inquiry type.';
      valid = false;
    }

    if (!formData.message.trim()) {
      nextErrors.message = 'Message is required.';
      valid = false;
    }

    setErrors(nextErrors);
    return valid;
  };

  const handleSubmit = async (e: React.FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    setErrors({ name: '', email: '', inquiryType: '', message: '', general: '' });
    if (!validate()) return;
    setIsLoading(true);

    try {
      const payload = {
        name: formData.name,
        email: formData.email,
        subject:
          INQUIRY_TYPES.find((type) => type.value === formData.inquiryType)?.label ||
          'General Inquiry',
        message: formData.message,
      };

      const response = await apiService.submitContactForm(payload);

      if (!response.success) {
        setErrors((prev) => ({
          ...prev,
          general: response.message || 'Failed to send message.',
        }));
        return;
      }

      const refNumber =
        response.referenceNumber || response.data?.referenceNumber || `REF-${Date.now()}`;
      setReferenceNumber(refNumber);
      setIsSubmitted(true);
      setFormData({ name: '', email: '', inquiryType: '', message: '' });
    } catch {
      setErrors((prev) => ({
        ...prev,
        general: 'Failed to send message. Please try again later.',
      }));
    } finally {
      setIsLoading(false);
    }
  };

  const handleChange = (
    e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement | HTMLTextAreaElement>
  ) => {
    setFormData({
      ...formData,
      [e.target.name]: e.target.value,
    });
    setErrors({ ...errors, [e.target.name]: '' });
  };

  return (
    <section id="contact" className="py-20 bg-white">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 items-start">
          {/* Contact Details */}
          <div className="lg:col-span-5 space-y-8">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wider text-slate-500 mb-2">
                Contact &amp; Support
              </p>
              <h2 className="text-3xl sm:text-4xl font-bold tracking-tight text-slate-950 mb-4">
                Reach the support team.
              </h2>
              <p className="text-base text-slate-600 leading-relaxed">
                Every submission generates a tracked ticket ID (`REF-...`) stored directly in the
                administrator support queue.
              </p>
            </div>

            <div className="space-y-4 border-t border-slate-200 pt-6">
              <div className="flex items-start gap-3.5">
                <div className="w-9 h-9 rounded-md border border-slate-200 bg-slate-50 flex items-center justify-center shrink-0 text-slate-700">
                  <Mail className="h-4 w-4" aria-hidden="true" />
                </div>
                <div>
                  <div className="text-sm font-semibold text-slate-900">Support Email</div>
                  <div className="text-sm text-slate-600">support@examwizards.com</div>
                </div>
              </div>

              <div className="flex items-start gap-3.5">
                <div className="w-9 h-9 rounded-md border border-slate-200 bg-slate-50 flex items-center justify-center shrink-0 text-slate-700">
                  <MapPin className="h-4 w-4" aria-hidden="true" />
                </div>
                <div>
                  <div className="text-sm font-semibold text-slate-900">Location</div>
                  <div className="text-sm text-slate-600">Pune, Maharashtra, India</div>
                </div>
              </div>

              <div className="flex items-start gap-3.5">
                <div className="w-9 h-9 rounded-md border border-slate-200 bg-slate-50 flex items-center justify-center shrink-0 text-slate-700">
                  <Clock className="h-4 w-4" aria-hidden="true" />
                </div>
                <div>
                  <div className="text-sm font-semibold text-slate-900">Ticket Tracking</div>
                  <div className="text-sm text-slate-600">
                    Reference ID provided immediately on submission
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* Contact Form */}
          <div className="lg:col-span-7">
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-6 sm:p-8">
              <h3 className="text-lg font-semibold text-slate-950 mb-6">Send a support ticket</h3>

              {isSubmitted && (
                <div
                  role="status"
                  className="mb-6 rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-emerald-900"
                >
                  <div className="flex items-start gap-3">
                    <CheckCircle2 className="h-5 w-5 text-emerald-700 shrink-0 mt-0.5" aria-hidden="true" />
                    <div className="space-y-1 text-sm">
                      <p className="font-semibold">Inquiry submitted successfully.</p>
                      <p className="text-emerald-800">
                        Reference number:{' '}
                        <span className="font-mono font-semibold">{referenceNumber}</span>
                      </p>
                    </div>
                  </div>
                </div>
              )}

              <form onSubmit={handleSubmit} className="space-y-5" noValidate>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-5">
                  <div>
                    <label htmlFor="name" className="block text-sm font-medium text-slate-700 mb-1.5">
                      Name
                    </label>
                    <input
                      type="text"
                      id="name"
                      name="name"
                      value={formData.name}
                      onChange={handleChange}
                      required
                      className="w-full px-3.5 py-2.5 rounded-md border border-slate-300 bg-white text-sm text-slate-900 placeholder-slate-400 focus:border-slate-900 focus:ring-1 focus:ring-slate-900"
                      placeholder="Full name"
                    />
                    {errors.name && <p className="text-red-600 text-xs mt-1">{errors.name}</p>}
                  </div>

                  <div>
                    <label htmlFor="email" className="block text-sm font-medium text-slate-700 mb-1.5">
                      Email
                    </label>
                    <input
                      type="email"
                      id="email"
                      name="email"
                      value={formData.email}
                      onChange={handleChange}
                      required
                      className="w-full px-3.5 py-2.5 rounded-md border border-slate-300 bg-white text-sm text-slate-900 placeholder-slate-400 focus:border-slate-900 focus:ring-1 focus:ring-slate-900"
                      placeholder="you@institution.edu"
                    />
                    {errors.email && <p className="text-red-600 text-xs mt-1">{errors.email}</p>}
                  </div>
                </div>

                <div>
                  <label htmlFor="inquiryType" className="block text-sm font-medium text-slate-700 mb-1.5">
                    Inquiry Type
                  </label>
                  <select
                    id="inquiryType"
                    name="inquiryType"
                    value={formData.inquiryType}
                    onChange={handleChange}
                    required
                    className="w-full px-3.5 py-2.5 rounded-md border border-slate-300 bg-white text-sm text-slate-900 focus:border-slate-900 focus:ring-1 focus:ring-slate-900"
                  >
                    {INQUIRY_TYPES.map((type) => (
                      <option key={type.value} value={type.value} disabled={type.value === ''}>
                        {type.label}
                      </option>
                    ))}
                  </select>
                  {errors.inquiryType && (
                    <p className="text-red-600 text-xs mt-1">{errors.inquiryType}</p>
                  )}
                </div>

                <div>
                  <label htmlFor="message" className="block text-sm font-medium text-slate-700 mb-1.5">
                    Message
                  </label>
                  <textarea
                    id="message"
                    name="message"
                    value={formData.message}
                    onChange={handleChange}
                    required
                    rows={5}
                    className="w-full px-3.5 py-2.5 rounded-md border border-slate-300 bg-white text-sm text-slate-900 placeholder-slate-400 focus:border-slate-900 focus:ring-1 focus:ring-slate-900 resize-none"
                    placeholder="Describe your question or issue..."
                  />
                  {errors.message && <p className="text-red-600 text-xs mt-1">{errors.message}</p>}
                </div>

                {errors.general && (
                  <div role="alert" className="text-sm text-red-600">
                    {errors.general}
                  </div>
                )}

                <button
                  type="submit"
                  disabled={isLoading}
                  className="inline-flex items-center justify-center w-full sm:w-auto px-6 py-2.5 rounded-md bg-slate-900 text-white text-sm font-medium hover:bg-slate-800 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                >
                  <Send className="mr-2 h-4 w-4" aria-hidden="true" />
                  {isLoading ? 'Sending...' : 'Submit Ticket'}
                </button>
              </form>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
};

export default Contact;
