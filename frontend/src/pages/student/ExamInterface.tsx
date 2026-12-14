import React, { useState, useEffect, useRef } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { Clock, AlertTriangle, CheckCircle, ArrowLeft, ArrowRight, Flag, Maximize, X, ShieldCheck, Camera, Mic, Monitor } from 'lucide-react';
import { apiService } from '../../services/apiService';
import { useAuth } from '../../contexts/AuthContext';
import toast from 'react-hot-toast';
import StudentProctoringPanel, { ActiveProctoringSessionInfo, TelemetryEventInput } from '../../components/proctoring/StudentProctoringPanel';

interface FullscreenDocument extends Document {
  webkitFullscreenElement?: Element | null;
  mozFullScreenElement?: Element | null;
  msFullscreenElement?: Element | null;
  webkitExitFullscreen?: () => Promise<void> | void;
  mozCancelFullScreen?: () => Promise<void> | void;
  msExitFullscreen?: () => Promise<void> | void;
}

interface FullscreenElement extends HTMLElement {
  webkitRequestFullscreen?: () => Promise<void> | void;
  mozRequestFullScreen?: () => Promise<void> | void;
  msRequestFullscreen?: () => Promise<void> | void;
}

const isDocumentInFullscreen = (): boolean => {
  const fsDoc = document as FullscreenDocument;
  return !!(
    fsDoc.fullscreenElement ||
    fsDoc.webkitFullscreenElement ||
    fsDoc.mozFullScreenElement ||
    fsDoc.msFullscreenElement
  );
};

interface ExamOption {
  option_id: number;
  option_number: number;
  availableOption: string;
}

interface Question {
  que_id: number;
  question: string;
  type: 'mcq' | 'multiple' | 'short' | 'paragraph';
  options?: ExamOption[];
  marks: number;
  correct_options?: number[];
}

interface ExamData {
  exam_id: number;
  title: string;
  description: string;
  duration: number;
  totalMarks: number;
  questions: Question[];
  instructions: string;
  startDate?: string;
  endDate?: string;
  startTime?: string;
  endTime?: string;
  isactive: boolean;

  // Enhanced fields from backend
  questionCount?: number;
  studentCount?: number;
  durationDisplay?: string;
  status?: string;
  proctoringConfig?: {
    proctoringEnabled: boolean;
    proctoringStatus?: string;
    allowReadingAloud?: boolean;
    requireFaceVerification?: boolean;
    snapshotIntervalSec?: number;
  };
}

const ExamInterface = () => {
  const { examId } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [examData, setExamData] = useState<ExamData | null>(null);
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [currentQuestion, setCurrentQuestion] = useState(0);
  const [timeLeft, setTimeLeft] = useState(0);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string>('');
  const [submitting, setSubmitting] = useState(false);
  const [flaggedQuestions, setFlaggedQuestions] = useState<Set<string>>(new Set());

  const draftKey = examId ? `exam_draft_${user?.username || 'anon'}_${examId}` : null;

  // Fullscreen related state
  const [isFullscreen, setIsFullscreen] = useState(false);
  const [showFullscreenWarning, setShowFullscreenWarning] = useState(false);
  const [examBlocked, setExamBlocked] = useState(false);
  const [showStartConfirmation, setShowStartConfirmation] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  // AI Proctoring session & intervention states
  const [proctorConsentAccepted, setProctorConsentAccepted] = useState(false);
  const [proctorStarting, setProctorStarting] = useState(false);
  const [proctorSessionInfo, setProctorSessionInfo] = useState<ActiveProctoringSessionInfo | null>(null);
  const [proctorPaused, setProctorPaused] = useState(false);
  const [proctorTerminated, setProctorTerminated] = useState(false);
  const [mediaCheckStatus, setMediaCheckStatus] = useState<'idle' | 'checking' | 'ready' | 'error'>('idle');
  const [mediaCheckError, setMediaCheckError] = useState('');
  const [screenSharePausedExam, setScreenSharePausedExam] = useState(false);
  const [navigationWarningMsg, setNavigationWarningMsg] = useState('');
  const [faceEnrolled, setFaceEnrolled] = useState<boolean | null>(null);
  const [proctorScreenStream, setProctorScreenStream] = useState<MediaStream | null>(null);
  const proctorScreenStreamRef = useRef<MediaStream | null>(null);
  const proctorSessionStartedRef = useRef(false);
  const telemetryQueueRef = useRef<TelemetryEventInput[]>([]);
  const lastBlurEventAtRef = useRef<number>(0);
  const submittingRef = useRef(false);
  const examSubmittedRef = useRef(false);

  const refreshFaceEnrollment = async (): Promise<boolean | null> => {
    try {
      const res = await apiService.getFaceEnrollmentStatus();
      const enrolled = !!res?.enrolled;
      setFaceEnrolled(enrolled);
      return enrolled;
    } catch {
      setFaceEnrolled(null);
      return null;
    }
  };

  useEffect(() => {
    if (examData?.proctoringConfig?.proctoringEnabled && examData?.proctoringConfig?.requireFaceVerification) {
      void refreshFaceEnrollment();
    }
  }, [examData?.proctoringConfig?.proctoringEnabled, examData?.proctoringConfig?.requireFaceVerification]);

  useEffect(() => {
    if (examId && draftKey) {
      const savedDraft = localStorage.getItem(draftKey);
      if (savedDraft) {
        try {
          setAnswers(JSON.parse(savedDraft));
        } catch {
          localStorage.removeItem(draftKey);
        }
      }
      fetchExamData();
    }
  }, [examId, draftKey]);

  useEffect(() => {
    proctorScreenStreamRef.current = proctorScreenStream;
  }, [proctorScreenStream]);

  useEffect(() => {
    return () => {
      if (!examSubmittedRef.current) {
        proctorScreenStreamRef.current?.getTracks().forEach((t) => t.stop());
      }
    };
  }, []);

  useEffect(() => {
    if (draftKey && Object.keys(answers).length > 0) {
      localStorage.setItem(draftKey, JSON.stringify(answers));
    }
  }, [draftKey, answers]);

  // Fullscreen effect
  useEffect(() => {
    const handleFullscreenChange = () => {
      const isCurrentlyFullscreen = isDocumentInFullscreen();

      setIsFullscreen(isCurrentlyFullscreen);

      if (!isCurrentlyFullscreen && examData && !submitting && !showStartConfirmation) {
        // User exited fullscreen
        setShowFullscreenWarning(true);
        setExamBlocked(true);
        toast.error('Please return to fullscreen mode to continue the exam');
        if (examData.proctoringConfig?.proctoringEnabled) {
          telemetryQueueRef.current.push({
            module: 'browser',
            eventType: 'fullscreen_exit',
            confidence: 1.0,
            severity: 'medium',
          });
        }
      }
    };

    // Add fullscreen change listeners
    document.addEventListener('fullscreenchange', handleFullscreenChange);
    document.addEventListener('webkitfullscreenchange', handleFullscreenChange);
    document.addEventListener('mozfullscreenchange', handleFullscreenChange);
    document.addEventListener('MSFullscreenChange', handleFullscreenChange);

    // Prevent common exit methods
    const handleKeyDown = (e: KeyboardEvent) => {
      // Prevent F11, Escape, Alt+Tab, Ctrl+Shift+I, F12, etc.
      if (
        e.key === 'F11' ||
        e.key === 'Escape' ||
        (e.altKey && e.key === 'Tab') ||
        (e.ctrlKey && e.shiftKey && e.key === 'I') ||
        e.key === 'F12' ||
        (e.ctrlKey && e.shiftKey && e.key === 'C')
      ) {
        e.preventDefault();
        toast.error('This action is not allowed during the exam');
        return false;
      }
    };

    // Prevent right-click context menu
    const handleContextMenu = (e: MouseEvent) => {
      e.preventDefault();
      toast.error('Right-click is disabled during the exam');
      return false;
    };

    // Prevent tab switching and window focus loss
    const handleVisibilityChange = () => {
      if (document.hidden && examData && !submitting && !showStartConfirmation) {
        toast.error('Tab switching is not allowed during the exam');
        if (examData.proctoringConfig?.proctoringEnabled) {
          telemetryQueueRef.current.push({
            module: 'browser',
            eventType: 'tab_switch',
            confidence: 1.0,
            severity: 'medium',
          });
        }
      }
    };

    const handleWindowBlur = () => {
      if (examData && !submitting && !showStartConfirmation) {
        toast.error('Please keep the exam window focused');
        const now = Date.now();
        if (examData.proctoringConfig?.proctoringEnabled && now - lastBlurEventAtRef.current > 10_000) {
          lastBlurEventAtRef.current = now;
          telemetryQueueRef.current.push({
            module: 'browser',
            eventType: 'window_blur',
            confidence: 0.9,
            severity: 'low',
          });
        }
      }
    };

    const handleClipboardBlock = (e: ClipboardEvent) => {
      if (examData?.proctoringConfig?.proctoringEnabled && !submitting && !showStartConfirmation) {
        e.preventDefault();
        toast.error('Copy/paste is disabled during proctored exams');
        telemetryQueueRef.current.push({
          module: 'browser',
          eventType: 'copy_paste_attempt',
          confidence: 1.0,
          severity: 'medium',
          details: { action: e.type },
        });
      }
    };

    // Add event listeners
    document.addEventListener('keydown', handleKeyDown);
    document.addEventListener('contextmenu', handleContextMenu);
    document.addEventListener('visibilitychange', handleVisibilityChange);
    document.addEventListener('copy', handleClipboardBlock);
    document.addEventListener('paste', handleClipboardBlock);
    document.addEventListener('cut', handleClipboardBlock);
    window.addEventListener('blur', handleWindowBlur);

    // Cleanup
    return () => {
      document.removeEventListener('fullscreenchange', handleFullscreenChange);
      document.removeEventListener('webkitfullscreenchange', handleFullscreenChange);
      document.removeEventListener('mozfullscreenchange', handleFullscreenChange);
      document.removeEventListener('MSFullscreenChange', handleFullscreenChange);
      document.removeEventListener('keydown', handleKeyDown);
      document.removeEventListener('contextmenu', handleContextMenu);
      document.removeEventListener('visibilitychange', handleVisibilityChange);
      document.removeEventListener('copy', handleClipboardBlock);
      document.removeEventListener('paste', handleClipboardBlock);
      document.removeEventListener('cut', handleClipboardBlock);
      window.removeEventListener('blur', handleWindowBlur);
    };
  }, [examData, submitting, showStartConfirmation]);

  // Prevent browser back navigation or leaving exam before submitting
  useEffect(() => {
    if (!examData || showStartConfirmation || submitting || proctorTerminated || examSubmittedRef.current) {
      return;
    }

    const lockMessage = 'First submit the test before going back or leaving this exam page.';
    window.history.pushState({ examLock: true }, '', window.location.href);

    const reportNavAttempt = (trigger: string) => {
      telemetryQueueRef.current.push({
        module: 'browser',
        eventType: 'navigation_attempt',
        confidence: 1.0,
        severity: 'medium',
        details: { trigger },
      });
    };

    const handlePopState = () => {
      if (examSubmittedRef.current || submittingRef.current || submitting) {
        return;
      }
      window.history.pushState({ examLock: true }, '', window.location.href);
      setNavigationWarningMsg(lockMessage);
      toast.error(lockMessage);
      reportNavAttempt('browser_back');
    };

    const handleBeforeUnload = (e: BeforeUnloadEvent) => {
      if (examSubmittedRef.current || submittingRef.current || submitting) {
        return;
      }
      e.preventDefault();
      e.returnValue = lockMessage;
    };

    const handleBackShortcut = (e: KeyboardEvent) => {
      if (examSubmittedRef.current || submittingRef.current || submitting) {
        return;
      }
      if ((e.altKey && (e.key === 'ArrowLeft' || e.key === 'ArrowRight')) || e.key === 'BrowserBack') {
        e.preventDefault();
        setNavigationWarningMsg(lockMessage);
        toast.error(lockMessage);
        reportNavAttempt('keyboard_nav');
      }
    };

    window.addEventListener('popstate', handlePopState);
    window.addEventListener('beforeunload', handleBeforeUnload);
    window.addEventListener('keydown', handleBackShortcut, true);

    return () => {
      window.removeEventListener('popstate', handlePopState);
      window.removeEventListener('beforeunload', handleBeforeUnload);
      window.removeEventListener('keydown', handleBackShortcut, true);
    };
  }, [examData, showStartConfirmation, submitting, proctorTerminated]);

  useEffect(() => {
    // Only tick timer when exam started and not paused by proctor
    if (timeLeft > 0 && !showStartConfirmation && !proctorPaused && !proctorTerminated) {
      const timer = setTimeout(() => setTimeLeft(timeLeft - 1), 1000);
      return () => clearTimeout(timer);
    } else if (timeLeft === 0 && examData && !showStartConfirmation && !proctorTerminated) {
      void handleSubmitExam(true);
    }
  }, [timeLeft, examData, showStartConfirmation, proctorPaused, proctorTerminated]);

  // Fullscreen functions
  const enterFullscreen = async (blockOnFail = true): Promise<boolean> => {
    try {
      const element = (document.documentElement || containerRef.current) as FullscreenElement;

      if (element.requestFullscreen) {
        await element.requestFullscreen();
      } else if (element.webkitRequestFullscreen) {
        await element.webkitRequestFullscreen();
      } else if (element.mozRequestFullScreen) {
        await element.mozRequestFullScreen();
      } else if (element.msRequestFullscreen) {
        await element.msRequestFullscreen();
      }

      const entered = isDocumentInFullscreen();
      setIsFullscreen(entered);
      if (entered) {
        setShowFullscreenWarning(false);
        setExamBlocked(false);
        toast.success('Fullscreen mode activated');
        return true;
      }

      if (blockOnFail) {
        setShowFullscreenWarning(true);
        setExamBlocked(true);
      }
      toast.error('Please allow fullscreen mode to take the exam.');
      return false;
    } catch (error) {
      console.error('Failed to enter fullscreen:', error);
      setIsFullscreen(false);
      if (blockOnFail) {
        setShowFullscreenWarning(true);
        setExamBlocked(true);
      }
      toast.error('Failed to enter fullscreen mode. Click Enter Fullscreen to continue.');
      return false;
    }
  };

  const exitFullscreen = async () => {
    try {
      const fsDoc = document as FullscreenDocument;
      if (fsDoc.exitFullscreen) {
        await fsDoc.exitFullscreen();
      } else if (fsDoc.webkitExitFullscreen) {
        await fsDoc.webkitExitFullscreen();
      } else if (fsDoc.mozCancelFullScreen) {
        await fsDoc.mozCancelFullScreen();
      } else if (fsDoc.msExitFullscreen) {
        await fsDoc.msExitFullscreen();
      }
    } catch (error) {
      console.error('Failed to exit fullscreen:', error);
    }
  };

  const fetchExamData = async () => {
    try {
      console.log('Fetching exam data for ID:', examId);
      const data = await apiService.getExamById(examId!);
      console.log('Raw exam data received:', data);
      console.log('Questions in data:', data.questions);
      console.log('Data keys:', Object.keys(data));
      console.log('Instructor info:', data.instructor, data.instructorName);
      console.log('Course info:', data.course);

      // Check if we have an error response
      if (data.error) {
        console.error('API returned error:', data.error);
        throw new Error(data.error);
      }

      // Check if exam is already submitted
      if (data.hasSubmitted || data.isSubmitted) {
        toast.error('You have already submitted this exam!');
        navigate('/student/exams');
        return;
      }

      // Map the backend response to our interface
      const exam: ExamData = {
        exam_id: data.exam_id ?? data.Exam_id ?? data.id,
        title: data.title || 'Untitled Exam',
        description: data.description || 'No description available',
        duration: data.duration || 60,
        totalMarks: data.totalMarks || 0,
        instructions: data.instructions || 'Read all questions carefully and answer to the best of your ability.',
        isactive: data.isactive ?? true,
        startDate: data.startDate,
        endDate: data.endDate,
        startTime: data.startTime,
        endTime: data.endTime,
        questionCount: data.questionCount,
        studentCount: data.studentCount,
        durationDisplay: data.durationDisplay,
        status: data.status,
        proctoringConfig: data.proctoringConfig,
        questions: (data.questions || []).map((q: any) => {
          console.log('Processing question:', q.que_id, 'Type:', q.type, 'Raw question:', q);
          return {
            que_id: q.que_id || q.id || q.question_id,
            question: q.question || 'Question text not available',
            type: q.type || 'mcq',
            marks: q.marks || 1,
            options: (q.options || []).map((opt: any) => ({
              option_id: opt.option_id || opt.id,
              option_number: opt.option_number || 0,
              availableOption: opt.availableOption || opt.option || opt.text || ''
            })),
            correct_options: q.correct_options || []
          };
        })
      };

      console.log('Mapped exam data:', exam);
      console.log('Final questions array:', exam.questions);
      console.log('Questions count:', exam.questions.length);

      if (exam.questions.length === 0) {
        console.warn('No questions found in exam data!');
        toast.error('This exam has no questions. Please contact your instructor.');
      }

      setLoadError('');
      setExamData(exam);
      setTimeLeft(exam.duration * 60); // Convert minutes to seconds

      // Show start confirmation instead of auto-entering fullscreen
      setShowStartConfirmation(true);
    } catch (error: any) {
      console.error('Failed to fetch exam data:', error);

      if (error.response?.status === 401) {
        toast.error('Authentication required. Please log in again.');
        navigate('/login');
        return;
      }

      if (error.response?.status === 403) {
        toast.error('Access denied. You may not have permission to take this exam.');
        navigate('/student/exams');
        return;
      }

      const msg = error?.message || 'Unable to load this exam right now. Please try again.';
      setLoadError(msg);
      setExamData(null);
      toast.error(msg);
    } finally {
      setLoading(false);
    }
  };

  const handleAnswerChange = (questionId: string | number, answer: string) => {
    setAnswers(prev => ({
      ...prev,
      [questionId.toString()]: answer
    }));
  };

  const handleMultipleAnswerChange = (questionId: string | number, optionValue: string, isChecked: boolean) => {
    const questionIdStr = questionId.toString();
    setAnswers(prev => {
      const currentAnswers = prev[questionIdStr] ? prev[questionIdStr].split(',').filter(a => a.trim()) : [];

      if (isChecked) {
        // Add the option if not already present
        if (!currentAnswers.includes(optionValue)) {
          currentAnswers.push(optionValue);
        }
      } else {
        // Remove the option
        const index = currentAnswers.indexOf(optionValue);
        if (index > -1) {
          currentAnswers.splice(index, 1);
        }
      }

      return {
        ...prev,
        [questionIdStr]: currentAnswers.join(',')
      };
    });
  };

  const handleSubmitExam = async (forceSubmit = false) => {
    if (submitting || submittingRef.current || examSubmittedRef.current) return;
    if (!forceSubmit && (examBlocked || screenSharePausedExam)) {
      toast.error('Please restore fullscreen and Entire Screen sharing before submitting manually.');
      return;
    }

    submittingRef.current = true;
    setSubmitting(true);
    setNavigationWarningMsg('');
    setScreenSharePausedExam(false);
    proctorScreenStream?.getTracks().forEach((t) => t.stop());

    // Exit fullscreen before submitting
    await exitFullscreen();

    try {
      // Calculate time taken (exam duration - time left)
      const timeTaken = examData ? (examData.duration * 60) - timeLeft : 0;

      console.log('=== SUBMITTING EXAM ===');
      console.log('Exam ID:', examId);
      console.log('Answers being submitted:', answers);
      console.log('Time taken:', timeTaken);
      console.log('Answer keys:', Object.keys(answers));
      console.log('Answer values:', Object.values(answers));

      const result = await apiService.submitExam(examId!, answers, timeTaken);

      console.log('=== SUBMISSION RESULT ===');
      console.log('Result:', result);

      if (result.success) {
        examSubmittedRef.current = true;
        if (draftKey) {
          localStorage.removeItem(draftKey);
        }
        toast.success(`Exam submitted successfully! Score: ${result.score}/${result.total_marks} (${result.percentage}%)`);

        // Navigate to submission success page with countdown
        navigate('/student/exam-submission-success', {
          state: {
            submittedResult: result,
            fromExam: true
          }
        });
      } else {
        toast.error(result.message || 'Failed to submit exam');
      }
    } catch (error: any) {
      toast.error(error.message || 'Failed to submit exam');
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };

  const toggleFlag = (questionId: string | number) => {
    const id = questionId.toString();
    setFlaggedQuestions(prev => {
      const newSet = new Set(prev);
      if (newSet.has(id)) {
        newSet.delete(id);
      } else {
        newSet.add(id);
      }
      return newSet;
    });
  };

  const formatTime = (seconds: number) => {
    const hours = Math.floor(seconds / 3600);
    const minutes = Math.floor((seconds % 3600) / 60);
    const secs = seconds % 60;
    return `${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  };

  const getAnsweredCount = () => {
    return Object.keys(answers).filter(key => answers[key]?.trim()).length;
  };

  const isQuestionAnswered = (questionId: string | number) => {
    const answer = answers[questionId.toString()];
    return answer && answer.trim().length > 0;
  };

  if (loading) {
    return (
      <div className="min-h-screen bg-gray-50 flex items-center justify-center">
        <div className="text-center">
          <div className="animate-spin rounded-full h-32 w-32 border-b-2 border-purple-600 mx-auto mb-4"></div>
          <h2 className="text-xl font-semibold text-gray-900 mb-2">Loading Exam...</h2>
          <p className="text-gray-600">Please wait while we prepare your exam</p>
          <div className="mt-4 text-sm text-gray-500">
            Exam ID: {examId}
          </div>
        </div>
      </div>
    );
  }

  if (!examData) {
    return (
      <div className="min-h-screen bg-gray-50 flex items-center justify-center p-4" role="alert">
        <div className="text-center max-w-md bg-white rounded-2xl p-8 shadow-lg border border-gray-100">
          <AlertTriangle className="h-12 w-12 text-red-500 mx-auto mb-4" aria-hidden="true" />
          <h2 className="text-2xl font-bold text-gray-900 mb-2">Unable to Load Exam</h2>
          <p className="text-sm text-gray-600 mb-6">
            {loadError || 'This exam could not be retrieved from the server.'}
          </p>
          <div className="flex justify-center gap-4">
            <button
              type="button"
              onClick={() => navigate('/student/exams')}
              className="bg-purple-600 text-white px-6 py-3 rounded-xl font-medium hover:bg-purple-700"
            >
              Back to Exams
            </button>
            <button
              type="button"
              onClick={() => {
                setLoading(true);
                fetchExamData();
              }}
              className="bg-gray-600 text-white px-6 py-3 rounded-xl font-medium hover:bg-gray-700"
            >
              Retry Loading
            </button>
          </div>
        </div>
      </div>
    );
  }

  // Check if exam has no questions
  if (examData.questions.length === 0) {
    return (
      <div className="min-h-screen bg-gray-50 flex items-center justify-center">
        <div className="text-center">
          <h2 className="text-2xl font-bold text-gray-900 mb-4">No Questions Available</h2>
          <p className="text-gray-600 mb-6">This exam doesn't have any questions yet.</p>
          <div className="space-y-4">
            <button
              onClick={() => navigate(-1)} // Go back to previous page
              className="bg-purple-600 text-white px-6 py-3 rounded-xl mr-4"
            >
              Go Back
            </button>
            <button
              onClick={() => {
                console.log('Retrying exam fetch...');
                setLoading(true);
                fetchExamData();
              }}
              className="bg-gray-600 text-white px-6 py-3 rounded-xl"
            >
              Retry Loading
            </button>
          </div>
        </div>
      </div>
    );
  }

  const currentQ = examData.questions[currentQuestion];

  const testCameraAndMic = async () => {
    setMediaCheckStatus('checking');
    setMediaCheckError('');
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: true });
      stream.getTracks().forEach((t) => t.stop());
      setMediaCheckStatus('ready');
      toast.success('Camera and microphone verified');
    } catch (err: any) {
      setMediaCheckStatus('error');
      setMediaCheckError(err?.message || 'Unable to access camera/microphone. Check browser permissions.');
    }
  };

  const requestStrictEntireScreenShare = async (): Promise<MediaStream | null> => {
    if (!navigator.mediaDevices?.getDisplayMedia) {
      const msg = 'Your browser does not support Entire Screen sharing required for this exam.';
      setMediaCheckError(msg);
      toast.error(msg);
      return null;
    }

    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: {
          displaySurface: 'monitor',
          frameRate: { ideal: 8, max: 12 },
        } as MediaTrackConstraints & { displaySurface?: string },
        audio: false,
      });
      const track = stream.getVideoTracks()[0];
      const surface = track?.getSettings?.().displaySurface;
      if (surface !== 'monitor') {
        stream.getTracks().forEach((t) => t.stop());
        telemetryQueueRef.current.push({
          module: 'browser',
          eventType: 'partial_screen_denied',
          confidence: 1.0,
          severity: 'medium',
          details: { surface: surface || 'unknown' },
        });
        const msg = "Only 'Entire Screen' sharing is allowed. Please try again and select 'Entire Screen' (not a tab or single window).";
        setMediaCheckError(msg);
        toast.error(msg);
        return null;
      }
      setMediaCheckError('');
      return stream;
    } catch {
      telemetryQueueRef.current.push({
        module: 'browser',
        eventType: 'screen_share_denied',
        confidence: 1.0,
        severity: 'medium',
        details: { reason: 'denied_at_prompt' },
      });
      const msg = "Entire Screen sharing is mandatory to take this exam. Please select 'Entire Screen'.";
      setMediaCheckError(msg);
      toast.error(msg);
      return null;
    }
  };

  const hasLiveScreenShare = !!(
    proctorScreenStream &&
    proctorScreenStream.getVideoTracks().some((track) => track.readyState === 'live')
  );

  const handlePreStartScreenShare = async () => {
    const stream = await requestStrictEntireScreenShare();
    if (!stream) {
      return;
    }
    if (proctorScreenStream && proctorScreenStream !== stream) {
      proctorScreenStream.getTracks().forEach((t) => t.stop());
    }
    const videoTrack = stream.getVideoTracks()[0];
    if (videoTrack) {
      videoTrack.onended = () => {
        if (!proctorSessionStartedRef.current) {
          setProctorScreenStream(null);
          toast.error('Entire Screen sharing stopped. Please share again before starting the exam.');
        }
      };
    }
    setProctorScreenStream(stream);
    setScreenSharePausedExam(false);
    toast.success('Entire Screen sharing active');
  };

  const handleResumeEntireScreenShare = async () => {
    const stream = await requestStrictEntireScreenShare();
    if (!stream) {
      return;
    }
    setProctorScreenStream(stream);
    setScreenSharePausedExam(false);
    toast.success('Entire Screen sharing resumed.');
  };

  const handleStartExam = async () => {
    const isProctored = !!examData?.proctoringConfig?.proctoringEnabled;
    if (isProctored) {
      if (!proctorConsentAccepted) {
        toast.error('Please accept the proctoring monitoring consent to begin.');
        return;
      }

      if (examData?.proctoringConfig?.requireFaceVerification && faceEnrolled !== true) {
        const enrolled = faceEnrolled === false ? false : await refreshFaceEnrollment();
        if (!enrolled) {
          const msg = 'Face ID enrollment is required before starting this exam. Enroll your face in Profile first, then click Refresh.';
          setMediaCheckError(msg);
          toast.error(msg);
          return;
        }
      }

      if (!hasLiveScreenShare) {
        toast.error('Share your Entire Screen first, then click Start Exam to launch in fullscreen.');
        return;
      }
    }

    // Request fullscreen synchronously while the click user gesture is active
    // (before any async API calls or overlays unmount).
    const enteredFs = await enterFullscreen(false);

    if (isProctored) {
      setProctorStarting(true);

      // Multi-monitor detection hint (rule-based telemetry)
      const screenInfo = window.screen as unknown as { isExtended?: boolean };
      if (screenInfo?.isExtended) {
        telemetryQueueRef.current.push({
          module: 'browser',
          eventType: 'multi_monitor_hint',
          confidence: 0.9,
          severity: 'medium',
          details: { width: window.screen.width, height: window.screen.height, isExtended: true },
        });
      }

      try {
        const res = await apiService.startStudentProctoringSession(examId!, true);
        proctorSessionStartedRef.current = true;
        setScreenSharePausedExam(false);
        setProctorSessionInfo({
          sessionUid: res.sessionUid,
          proctorJwt: res.proctorJwt,
          aiWsUrl: res.aiWsUrl,
          liveKitUrl: res.liveKitUrl,
          liveKitToken: res.liveKitToken,
          roomName: res.roomName,
          allowReadingAloud: !!res.config?.allowReadingAloud,
          snapshotIntervalSec: res.config?.snapshotIntervalSec || 120,
        });
      } catch (err: any) {
        setProctorStarting(false);
        if (isDocumentInFullscreen()) {
          await exitFullscreen();
        }
        toast.error(err?.response?.data?.error || 'Could not initialize proctoring session.');
        return;
      }
      setProctorStarting(false);
    }

    const fsActive = enteredFs && isDocumentInFullscreen();
    setIsFullscreen(fsActive);
    setShowStartConfirmation(false);
    if (!fsActive) {
      setShowFullscreenWarning(true);
      setExamBlocked(true);
    }
  };

  return (
    <div ref={containerRef} className="min-h-screen bg-gray-50">
      {/* Start Confirmation Modal */}
      {showStartConfirmation && (
        <div
          className="fixed inset-0 bg-black bg-opacity-75 flex items-center justify-center z-50"
          role="dialog"
          aria-modal="true"
          aria-labelledby="start-exam-title"
        >
          <div className="bg-white rounded-2xl p-8 max-w-lg mx-4 max-h-[90vh] overflow-y-auto">
            <div className="text-center mb-6">
              <div className="w-16 h-16 bg-purple-100 rounded-full flex items-center justify-center mx-auto mb-4">
                {examData.proctoringConfig?.proctoringEnabled ? (
                  <ShieldCheck className="h-8 w-8 text-indigo-600" aria-hidden="true" />
                ) : (
                  <Maximize className="h-8 w-8 text-purple-600" aria-hidden="true" />
                )}
              </div>
              <h2 id="start-exam-title" className="text-2xl font-bold text-gray-900 mb-4">
                {examData.proctoringConfig?.proctoringEnabled ? 'Proctored Exam Readiness & Consent' : 'Ready to Start Exam?'}
              </h2>
              <div className="text-left space-y-3 text-gray-600 mb-4 text-sm">
                <p className="flex items-start">
                  <span className="text-purple-600 mr-2">•</span>
                  The exam will start in fullscreen mode ({examData?.duration} minutes, {examData?.totalMarks} marks)
                </p>
                <p className="flex items-start">
                  <span className="text-purple-600 mr-2">•</span>
                  Tab switching, fullscreen exit, and right-click are restricted
                </p>
              </div>

              {examData.proctoringConfig?.proctoringEnabled && (
                <div className="text-left bg-indigo-50 border border-indigo-200 rounded-xl p-4 space-y-3 mb-5">
                  <div className="flex items-center justify-between">
                    <span className="text-sm font-bold text-indigo-950">AI &amp; Live Proctoring Active</span>
                    <button
                      type="button"
                      onClick={testCameraAndMic}
                      disabled={mediaCheckStatus === 'checking'}
                      className="text-xs font-semibold px-3 py-1.5 rounded-lg bg-white border border-indigo-200 text-indigo-700 hover:bg-indigo-100 inline-flex items-center gap-1"
                    >
                      <Camera className="h-3.5 w-3.5" />
                      <Mic className="h-3.5 w-3.5" />
                      {mediaCheckStatus === 'ready' ? 'Devices Ready' : mediaCheckStatus === 'checking' ? 'Checking...' : 'Test Camera & Mic'}
                    </button>
                  </div>
                  {mediaCheckError && (
                    <p className="text-xs text-red-700 font-medium">{mediaCheckError}</p>
                  )}
                  {examData.proctoringConfig.requireFaceVerification && (
                    <div className="flex flex-wrap items-center justify-between gap-2 text-xs bg-white/80 border border-indigo-200 rounded-lg px-2.5 py-1.5">
                      <span className={faceEnrolled ? 'text-emerald-700 font-semibold' : 'text-red-700 font-semibold'}>
                        {faceEnrolled
                          ? 'Face ID Reference Enrolled'
                          : faceEnrolled === false
                            ? 'Face ID Enrollment Required Before Starting'
                            : 'Checking Face ID Status...'}
                      </span>
                      <div className="flex items-center gap-2">
                        <button
                          type="button"
                          onClick={() => void refreshFaceEnrollment()}
                          className="text-slate-700 font-semibold hover:underline"
                        >
                          Refresh
                        </button>
                        <Link
                          to="/profile?tab=identity"
                          target="_blank"
                          rel="noreferrer"
                          className="text-indigo-700 font-bold hover:underline"
                        >
                          {faceEnrolled ? 'Update' : 'Enroll Face'}
                        </Link>
                      </div>
                    </div>
                  )}
                  <p className="text-xs text-indigo-900 leading-relaxed">
                    Your webcam video, screen share, audio activity, keystroke cadence, and browser focus events will be monitored in real time. Flags are reviewed by a human proctor (Admin/Instructor) — AI never automatically disqualifies an exam, and you can appeal any decision.
                  </p>
                  <div className="flex flex-wrap items-center justify-between gap-2 text-xs bg-white/90 border border-indigo-200 rounded-lg px-3 py-2">
                    <div className="flex items-center gap-1.5 font-semibold">
                      <Monitor className={`h-3.5 w-3.5 shrink-0 ${hasLiveScreenShare ? 'text-emerald-600' : 'text-indigo-700'}`} />
                      <span className={hasLiveScreenShare ? 'text-emerald-700' : 'text-indigo-950'}>
                        {hasLiveScreenShare ? 'Entire Screen Sharing Active' : 'Entire Screen Share Required'}
                      </span>
                    </div>
                    <button
                      type="button"
                      onClick={() => void handlePreStartScreenShare()}
                      className={`text-xs font-semibold px-3 py-1.5 rounded-lg border transition-colors ${
                        hasLiveScreenShare
                          ? 'bg-emerald-50 border-emerald-200 text-emerald-700 hover:bg-emerald-100'
                          : 'bg-indigo-600 border-indigo-600 text-white hover:bg-indigo-700'
                      }`}
                    >
                      {hasLiveScreenShare ? 'Change Screen' : 'Share Entire Screen'}
                    </button>
                  </div>
                  <p className="text-[11px] text-indigo-800 leading-snug">
                    Select &ldquo;Entire Screen&rdquo; above first, then check consent and click Start Exam to enter fullscreen immediately.
                  </p>
                  <label className="flex items-start space-x-2 text-xs font-semibold text-indigo-950 cursor-pointer pt-1">
                    <input
                      type="checkbox"
                      checked={proctorConsentAccepted}
                      onChange={(e) => setProctorConsentAccepted(e.target.checked)}
                      className="mt-0.5 h-4 w-4 rounded border-indigo-300 text-indigo-600"
                    />
                    <span>I consent to webcam, screen share, microphone, and browser telemetry monitoring for this exam.</span>
                  </label>
                </div>
              )}
            </div>
            <div className="flex space-x-4">
              <button
                onClick={() => navigate(-1)}
                className="flex-1 px-6 py-3 border border-gray-300 text-gray-700 rounded-xl font-semibold hover:bg-gray-50 transition-colors"
              >
                Cancel
              </button>
              <button
                onClick={handleStartExam}
                disabled={
                  proctorStarting ||
                  (!!examData.proctoringConfig?.proctoringEnabled &&
                    (!proctorConsentAccepted || !hasLiveScreenShare))
                }
                className="flex-1 bg-gradient-to-r from-purple-600 to-teal-500 text-white px-6 py-3 rounded-xl font-semibold hover:shadow-lg transition-all duration-200 disabled:opacity-50 disabled:cursor-not-allowed"
              >
                {proctorStarting ? 'Connecting...' : 'Start Exam in Fullscreen'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Fullscreen Warning Modal */}
      {showFullscreenWarning && (
        <div
          className="fixed inset-0 bg-black bg-opacity-75 flex items-center justify-center z-50"
          role="dialog"
          aria-modal="true"
          aria-labelledby="fullscreen-warning-title"
        >
          <div className="bg-white rounded-2xl p-8 max-w-md mx-4 text-center">
            <div className="mb-6">
              <div className="w-16 h-16 bg-red-100 rounded-full flex items-center justify-center mx-auto mb-4">
                <AlertTriangle className="h-8 w-8 text-red-600" aria-hidden="true" />
              </div>
              <h2 id="fullscreen-warning-title" className="text-2xl font-bold text-gray-900 mb-2">Fullscreen Required</h2>
              <p className="text-gray-600">
                Do not try to exit from fullscreen mode. You must return to fullscreen to continue the exam.
              </p>
            </div>
            <button
              onClick={() => void enterFullscreen(true)}
              className="w-full bg-gradient-to-r from-purple-600 to-teal-500 text-white px-6 py-3 rounded-xl font-semibold hover:shadow-lg transition-all duration-200 flex items-center justify-center"
            >
              <Maximize className="h-5 w-5 mr-2" />
              Return to Fullscreen
            </button>
          </div>
        </div>
      )}

      {/* Entire Screen Share Required Overlay */}
      {screenSharePausedExam && !proctorTerminated && !showStartConfirmation && (
        <div className="fixed inset-0 bg-black bg-opacity-75 flex items-center justify-center z-50">
          <div className="bg-white rounded-2xl p-6 max-w-md mx-4 text-center shadow-2xl">
            <Monitor className="h-12 w-12 text-red-600 mx-auto mb-3" />
            <h3 className="text-lg font-bold text-gray-900 mb-2">Entire Screen Sharing Required</h3>
            <p className="text-sm text-gray-600 mb-4">
              Your full-screen share stopped. Share your <strong>Entire Screen</strong> (not a single tab or window) to continue the exam.
            </p>
            <button
              type="button"
              onClick={() => void handleResumeEntireScreenShare()}
              className="w-full bg-indigo-600 hover:bg-indigo-700 text-white px-5 py-2.5 rounded-xl font-semibold text-sm"
            >
              Share Entire Screen
            </button>
          </div>
        </div>
      )}

      {/* Navigation Blocked Overlay */}
      {navigationWarningMsg && (
        <div className="fixed inset-0 bg-black bg-opacity-65 flex items-center justify-center z-50" role="alertdialog" aria-modal="true">
          <div className="bg-white rounded-2xl p-6 max-w-md mx-4 text-center shadow-2xl border border-red-200">
            <AlertTriangle className="h-11 w-11 text-red-600 mx-auto mb-3" />
            <h3 className="text-lg font-bold text-gray-900 mb-2">Submit Test First</h3>
            <p className="text-sm text-gray-700 mb-4">{navigationWarningMsg}</p>
            <button
              type="button"
              onClick={() => setNavigationWarningMsg('')}
              className="w-full bg-red-600 hover:bg-red-700 text-white px-5 py-2.5 rounded-xl font-semibold text-sm"
            >
              Return to Exam
            </button>
          </div>
        </div>
      )}

      {/* Exam Blocked Overlay */}
      {examBlocked && !showFullscreenWarning && (
        <div className="fixed inset-0 bg-black bg-opacity-50 flex items-center justify-center z-40">
          <div className="bg-white rounded-2xl p-6 max-w-sm mx-4 text-center">
            <X className="h-12 w-12 text-red-600 mx-auto mb-4" />
            <h3 className="text-lg font-semibold text-gray-900 mb-2">Exam Access Blocked</h3>
            <p className="text-sm text-gray-600 mb-4">
              Please return to fullscreen mode to continue
            </p>
            <button
              onClick={() => void enterFullscreen(true)}
              className="bg-purple-600 text-white px-4 py-2 rounded-lg text-sm"
            >
              Enter Fullscreen
            </button>
          </div>
        </div>
      )}
      {/* Header */}
      <div className={`bg-white shadow-sm border-b border-gray-200 sticky top-0 z-10 ${(examBlocked || proctorPaused || proctorTerminated) ? 'blur-sm pointer-events-none' : ''}`}>
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="flex items-center justify-between h-16">
            <div>
              <h1 className="text-xl font-bold text-gray-900">{examData.title}</h1>
              <p className="text-sm text-gray-600">
                Question {currentQuestion + 1} of {examData.questions.length}
              </p>
            </div>
            <div className="flex items-center space-x-6">
              <div className="flex items-center space-x-2">
                <Maximize className={`h-5 w-5 ${isFullscreen ? 'text-green-500' : 'text-red-500'}`} />
                <span className={`text-sm font-medium ${isFullscreen ? 'text-green-600' : 'text-red-600'}`}>
                  {isFullscreen ? 'Fullscreen' : 'Not Fullscreen'}
                </span>
              </div>
              <div className="flex items-center space-x-2">
                <Clock className="h-5 w-5 text-gray-400" />
                <span className={`font-mono text-lg font-bold ${timeLeft < 300 ? 'text-red-600' : 'text-gray-900'
                  }`}>
                  {formatTime(timeLeft)}
                </span>
              </div>
              <button
                onClick={handleSubmitExam}
                disabled={submitting || examBlocked}
                className="bg-gradient-to-r from-purple-600 to-teal-500 text-white px-6 py-2 rounded-xl font-semibold hover:shadow-lg transition-all duration-200 disabled:opacity-50"
              >
                {submitting ? 'Submitting...' : 'Submit Exam'}
              </button>
            </div>
          </div>
        </div>
      </div>

      <div className={`max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-6 ${(examBlocked || screenSharePausedExam) ? 'blur-sm pointer-events-none' : ''}`}>
        <div className="grid grid-cols-1 lg:grid-cols-4 gap-6">
          {/* Dedicated Proctoring Camera + Question Navigation Sidebar */}
          <div className="lg:col-span-1">
            <div className="space-y-4 lg:sticky lg:top-24">
              {proctorSessionInfo && examId && (
                <StudentProctoringPanel
                  examId={examId}
                  sessionInfo={proctorSessionInfo}
                  telemetryQueueRef={telemetryQueueRef}
                  initialScreenStream={proctorScreenStream}
                  requireScreenShare={!!examData.proctoringConfig?.proctoringEnabled}
                  isPaused={proctorPaused || screenSharePausedExam}
                  isTerminated={proctorTerminated}
                  onPauseChange={(paused) => setProctorPaused(paused)}
                  onScreenShareStateChange={(active) => setScreenSharePausedExam(!active)}
                  onAutoSubmit={(reason) => {
                    toast.error(reason, { duration: 7000 });
                    setProctorTerminated(true);
                    void handleSubmitExam(true);
                  }}
                  onTerminate={() => {
                    setProctorTerminated(true);
                    void handleSubmitExam(true);
                  }}
                />
              )}
              <div className="bg-white rounded-2xl p-6 shadow-lg border border-gray-100">
                <h3 className="text-lg font-bold text-gray-900 mb-4">Questions</h3>
                <div className="grid grid-cols-5 lg:grid-cols-4 gap-2 mb-6 max-h-60 overflow-y-auto">
                  {examData.questions.map((q, index) => (
                    <button
                      key={q.que_id}
                      onClick={() => setCurrentQuestion(index)}
                      className={`w-10 h-10 rounded-lg text-sm font-medium transition-colors relative ${index === currentQuestion
                        ? 'bg-purple-600 text-white'
                        : isQuestionAnswered(q.que_id)
                          ? 'bg-green-100 text-green-800'
                          : 'bg-gray-100 text-gray-600 hover:bg-gray-200'
                        }`}
                    >
                      {index + 1}
                      {flaggedQuestions.has(q.que_id.toString()) && (
                        <Flag className="h-3 w-3 text-red-500 absolute -top-1 -right-1" />
                      )}
                    </button>
                  ))}
                </div>
                <div className="space-y-2 text-sm">
                  <div className="flex items-center justify-between">
                    <span className="text-gray-600">Answered:</span>
                    <span className="font-medium">{getAnsweredCount()}/{examData.questions.length}</span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-gray-600">Flagged:</span>
                    <span className="font-medium">{flaggedQuestions.size}</span>
                  </div>
                  <div className="flex items-center justify-between">
                    <span className="text-gray-600">Total Marks:</span>
                    <span className="font-medium">{examData.totalMarks}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          {/* Question Content */}
          <div className="lg:col-span-3">
            <div className="bg-white rounded-2xl p-8 shadow-lg border border-gray-100">
              <div className="flex items-start justify-between mb-6">
                <div className="flex-1">
                  <div className="flex items-center space-x-2 mb-4">
                    <span className="text-sm font-medium text-purple-600">
                      Question {currentQuestion + 1}
                    </span>
                    <span className="text-xs bg-gray-100 text-gray-600 px-2 py-1 rounded-full">
                      {currentQ.type === 'multiple' ? 'MULTIPLE CHOICE' :
                        currentQ.type === 'mcq' ? 'SINGLE CHOICE' :
                          currentQ.type.toUpperCase()}
                    </span>
                    <span className="text-xs bg-purple-100 text-purple-600 px-2 py-1 rounded-full">
                      {currentQ.marks} marks
                    </span>
                  </div>
                  <h2 className="text-xl font-semibold text-gray-900 mb-6">
                    {currentQ.question}
                  </h2>
                </div>
                <button
                  type="button"
                  onClick={() => toggleFlag(currentQ.que_id)}
                  aria-label={flaggedQuestions.has(currentQ.que_id.toString()) ? 'Remove question flag' : 'Flag question for review'}
                  aria-pressed={flaggedQuestions.has(currentQ.que_id.toString())}
                  className={`p-2 rounded-lg transition-colors ${flaggedQuestions.has(currentQ.que_id.toString())
                    ? 'bg-red-100 text-red-600'
                    : 'bg-gray-100 text-gray-400 hover:text-red-600'
                    }`}
                >
                  <Flag className="h-5 w-5" />
                </button>
              </div>

              {/* Answer Input */}
              <div className="mb-8">
                {currentQ.type === 'mcq' && currentQ.options && currentQ.options.length > 0 ? (
                  // Single Choice MCQ - Radio buttons
                  <div className="space-y-3">
                    <div className="text-sm text-gray-600 mb-3">Select one option:</div>
                    {currentQ.options.map((option, index) => (
                      <label
                        key={option.option_id}
                        className="flex items-center p-4 border border-gray-200 rounded-xl hover:bg-gray-50 cursor-pointer transition-colors"
                      >
                        <input
                          type="radio"
                          name={`question-${currentQ.que_id}`}
                          value={option.availableOption}
                          checked={answers[currentQ.que_id.toString()] === option.availableOption}
                          onChange={(e) => handleAnswerChange(currentQ.que_id, e.target.value)}
                          className="mr-3 text-purple-600 focus:ring-purple-500"
                        />
                        <span className="text-gray-900">
                          {String.fromCharCode(65 + index)}. {option.availableOption}
                        </span>
                      </label>
                    ))}
                  </div>
                ) : currentQ.type === 'multiple' && currentQ.options && currentQ.options.length > 0 ? (
                  // Multiple Choice MCQ - Checkboxes
                  <div className="space-y-3">
                    <div className="text-sm text-gray-600 mb-3">Select all correct options:</div>
                    {currentQ.options.map((option, index) => {
                      const currentAnswers = answers[currentQ.que_id.toString()] ?
                        answers[currentQ.que_id.toString()].split(',').filter(a => a.trim()) : [];
                      const isChecked = currentAnswers.includes(option.availableOption);

                      return (
                        <label
                          key={option.option_id}
                          className="flex items-center p-4 border border-gray-200 rounded-xl hover:bg-gray-50 cursor-pointer transition-colors"
                        >
                          <input
                            type="checkbox"
                            value={option.availableOption}
                            checked={isChecked}
                            onChange={(e) => handleMultipleAnswerChange(currentQ.que_id, option.availableOption, e.target.checked)}
                            className="mr-3 text-purple-600 focus:ring-purple-500 rounded"
                          />
                          <span className="text-gray-900">
                            {String.fromCharCode(65 + index)}. {option.availableOption}
                          </span>
                        </label>
                      );
                    })}
                  </div>
                ) : currentQ.type === 'short' ? (
                  <input
                    type="text"
                    value={answers[currentQ.que_id.toString()] || ''}
                    onChange={(e) => handleAnswerChange(currentQ.que_id, e.target.value)}
                    className="w-full px-4 py-3 border border-gray-300 rounded-xl focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-colors"
                    placeholder="Enter your answer..."
                  />
                ) : (
                  <textarea
                    value={answers[currentQ.que_id.toString()] || ''}
                    onChange={(e) => handleAnswerChange(currentQ.que_id, e.target.value)}
                    rows={6}
                    className="w-full px-4 py-3 border border-gray-300 rounded-xl focus:ring-2 focus:ring-purple-500 focus:border-transparent transition-colors resize-none"
                    placeholder="Write your detailed answer..."
                  />
                )}
              </div>

              {/* Navigation */}
              <div className="flex items-center justify-between">
                <button
                  onClick={() => setCurrentQuestion(Math.max(0, currentQuestion - 1))}
                  disabled={currentQuestion === 0}
                  className="flex items-center px-6 py-3 text-gray-600 hover:text-gray-900 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
                >
                  <ArrowLeft className="h-5 w-5 mr-2" />
                  Previous
                </button>

                <div className="flex items-center space-x-2">
                  {isQuestionAnswered(currentQ.que_id) ? (
                    <CheckCircle className="h-5 w-5 text-green-500" />
                  ) : (
                    <AlertTriangle className="h-5 w-5 text-yellow-500" />
                  )}
                  <span className="text-sm text-gray-600">
                    {isQuestionAnswered(currentQ.que_id) ? 'Answered' : 'Not answered'}
                  </span>
                  {currentQ.type === 'multiple' && isQuestionAnswered(currentQ.que_id) && (
                    <span className="text-xs text-purple-600">
                      ({answers[currentQ.que_id.toString()].split(',').filter(a => a.trim()).length} selected)
                    </span>
                  )}
                </div>

                <button
                  onClick={() => setCurrentQuestion(Math.min(examData.questions.length - 1, currentQuestion + 1))}
                  disabled={currentQuestion === examData.questions.length - 1}
                  className="flex items-center px-6 py-3 text-gray-600 hover:text-gray-900 disabled:opacity-50 disabled:cursor-not-allowed transition-colors"
                >
                  Next
                  <ArrowRight className="h-5 w-5 ml-2" />
                </button>
              </div>
            </div>
          </div>
        </div>
      </div>

      {/* Warning for low time */}
      {timeLeft < 300 && timeLeft > 0 && (
        <div className="fixed bottom-4 left-4 bg-red-600 text-white px-5 py-2.5 rounded-xl shadow-lg flex items-center space-x-2 z-20">
          <AlertTriangle className="h-5 w-5" />
          <span className="font-medium">Less than 5 minutes remaining!</span>
        </div>
      )}

      {/* Fullscreen info notification */}
      {!isFullscreen && !showFullscreenWarning && showStartConfirmation && examData && (
        <div className="fixed bottom-4 left-4 bg-yellow-600 text-white px-6 py-3 rounded-xl shadow-lg flex items-center space-x-2">
          <Maximize className="h-5 w-5" />
          <span className="font-medium">Exam will start in fullscreen mode</span>
        </div>
      )}

    </div>
  );
};

export default ExamInterface;