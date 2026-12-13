import React, { useEffect, useState, useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  ShieldCheck,
  Radio,
  Users,
  AlertTriangle,
  Play,
  Square,
  RefreshCw,
  Search,
  Pause,
  CheckCircle,
  XCircle,
  Ban,
  MessageSquareWarning,
  Eye,
  Clock,
  FileWarning
} from 'lucide-react';
import toast from 'react-hot-toast';
import DashboardLayout from '../../components/layout/DashboardLayout';
import { apiService } from '../../services/apiService';
import { useAuth } from '../../contexts/AuthContext';
import LiveWebRtcGrid from '../../components/proctoring/LiveWebRtcGrid';
import { connectProctoringStomp, ProctorExamRoomMessage } from '../../utils/proctoringSocket';

interface ProctoredExamItem {
  examId: number;
  title: string;
  duration: number;
  startDate?: string;
  startTime?: string;
  endDate?: string;
  endTime?: string;
  courseName?: string;
  instructorName?: string;
  proctoringStatus: 'NOT_STARTED' | 'LIVE' | 'ENDED';
  allowReadingAloud: boolean;
  requireFaceVerification: boolean;
  totalSessions: number;
  activeSessions: number;
  highRiskCount: number;
}

interface ProctoringSessionItem {
  id: number;
  sessionUid: string;
  examId: number;
  studentId: number;
  studentUsername?: string;
  studentName?: string;
  studentEmail?: string;
  status: 'ACTIVE' | 'PAUSED' | 'TERMINATED' | 'COMPLETED';
  riskScore: number;
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
  tabSwitchCount: number;
  activeAlertCount: number;
  lastThumbnailUrl?: string;
  lastHeartbeatAt?: string;
  startedAt: string;
}

interface ProctoringEventItem {
  id: number;
  eventUid: string;
  module: string;
  eventType: string;
  confidence: number;
  severity: string;
  weightApplied: number;
  evidenceUrl?: string;
  detailsJson?: string;
  reviewStatus: 'ACTIVE' | 'DISMISSED' | 'CONFIRMED';
  occurredAt: string;
}

interface ProctorActionItem {
  id: number;
  actionType: string;
  actedByRole: string;
  reason?: string;
  createdAt: string;
}

interface ProctorAppealItem {
  id: number;
  appealText: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  reviewComment?: string;
}

const ProctorMonitorHub: React.FC = () => {
  const { user } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const isAdmin = user?.role?.replace('ROLE_', '').toLowerCase() === 'admin';

  const [exams, setExams] = useState<ProctoredExamItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'LIVE' | 'NOT_STARTED' | 'ENDED'>('ALL');

  const [selectedExamId, setSelectedExamId] = useState<number | null>(() => {
    const param = searchParams.get('examId');
    return param ? Number(param) : null;
  });
  const [sessionsData, setSessionsData] = useState<{
    examId: number;
    examTitle: string;
    proctoringStatus: string;
    sessions: ProctoringSessionItem[];
  } | null>(null);
  const [loadingSessions, setLoadingSessions] = useState(false);

  const [selectedSession, setSelectedSession] = useState<ProctoringSessionItem | null>(null);
  const [sessionTimeline, setSessionTimeline] = useState<{
    events: ProctoringEventItem[];
    actions: ProctorActionItem[];
    appeal?: ProctorAppealItem | null;
  } | null>(null);
  const [loadingTimeline, setLoadingTimeline] = useState(false);
  const [actionBusy, setActionBusy] = useState(false);
  const [actionReason, setActionReason] = useState('');
  const [stompLiveConnected, setStompLiveConnected] = useState(false);
  const [liveAlerts, setLiveAlerts] = useState<Array<{
    uid: string;
    studentName: string;
    eventType: string;
    riskLevel: string;
    riskScore: number;
    timestamp: string;
  }>>([]);

  const getErrorMessage = (error: unknown, fallback: string): string => {
    const err = error as { response?: { data?: { error?: string } } };
    return err?.response?.data?.error || fallback;
  };

  const loadProctoredExams = useCallback(async () => {
    try {
      setLoading(true);
      const data = await apiService.getProctoredExams();
      setExams(Array.isArray(data) ? data : []);
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, 'Failed to load proctored exams'));
    } finally {
      setLoading(false);
    }
  }, []);

  const loadExamSessions = useCallback(async (examId: number) => {
    try {
      setLoadingSessions(true);
      const data = await apiService.getProctoredExamSessions(examId);
      setSessionsData(data);
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, 'Could not load sessions for this exam'));
      setSessionsData(null);
    } finally {
      setLoadingSessions(false);
    }
  }, []);

  const loadSessionDetail = useCallback(async (session: ProctoringSessionItem) => {
    setSelectedSession(session);
    try {
      setLoadingTimeline(true);
      const report = await apiService.getProctorSessionReport(session.sessionUid);
      setSessionTimeline({
        events: report?.timeline || [],
        actions: report?.actions || [],
        appeal: report?.appeal || null
      });
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, 'Failed to load session report'));
    } finally {
      setLoadingTimeline(false);
    }
  }, []);

  useEffect(() => {
    loadProctoredExams();
  }, [loadProctoredExams]);

  useEffect(() => {
    if (selectedExamId) {
      setLiveAlerts([]);
      loadExamSessions(selectedExamId);
    }
  }, [selectedExamId, loadExamSessions]);

  useEffect(() => {
    if (!selectedExamId || sessionsData?.proctoringStatus !== 'LIVE') {
      setStompLiveConnected(false);
      return;
    }

    const cleanup = connectProctoringStomp({
      destination: `/topic/proctor/exam/${selectedExamId}`,
      onConnect: () => setStompLiveConnected(true),
      onDisconnect: () => setStompLiveConnected(false),
      onMessage: (raw) => {
        const msg = raw as ProctorExamRoomMessage;
        if (!msg) return;

        if (msg.type === 'EXAM_STATUS_CHANGED' && msg.proctoringStatus) {
          setSessionsData((prev) =>
            prev ? { ...prev, proctoringStatus: msg.proctoringStatus as string } : prev
          );
          void loadProctoredExams();
          return;
        }

        const updated = msg.session as unknown as ProctoringSessionItem | undefined;
        if (updated?.sessionUid) {
          setSessionsData((prev) => {
            if (!prev) return prev;
            const filtered = prev.sessions.filter((s) => s.sessionUid !== updated.sessionUid);
            const nextList = [updated, ...filtered].sort((a, b) => b.riskScore - a.riskScore);
            return { ...prev, sessions: nextList };
          });

          setSelectedSession((cur) =>
            cur && cur.sessionUid === updated.sessionUid ? updated : cur
          );
        }

        if (msg.type === 'ALERT_RECORDED' && Array.isArray(msg.events) && msg.events.length > 0 && updated) {
          const incoming = msg.events.map((ev, idx) => ({
            uid: `${String(ev.eventUid || idx)}-${msg.timestamp}`,
            studentName: updated.studentName || updated.studentUsername || 'Student',
            eventType: String(ev.eventType || 'anomaly'),
            riskLevel: updated.riskLevel,
            riskScore: updated.riskScore,
            timestamp: msg.timestamp,
          }));
          setLiveAlerts((prev) => [...incoming, ...prev].slice(0, 15));

          const studentLabel = updated.studentName || updated.studentUsername || 'Student';
          const urgentTypes = incoming.map((i) => i.eventType);
          if (urgentTypes.includes('face_mismatch')) {
            toast.error(`FACE MISMATCH: ${studentLabel} does not match their enrolled profile photo!`, { duration: 7000 });
          } else if (urgentTypes.includes('face_missing_auto_submit')) {
            toast.error(`AUTO-SUBMIT: ${studentLabel}'s face was missing for 15+ seconds.`, { duration: 7000 });
          } else if (urgentTypes.includes('keyword_match')) {
            toast.error(`SPOKEN KEYWORD ALERT: ${studentLabel} spoke restricted exam terms!`, { duration: 6000 });
          } else if (urgentTypes.includes('prohibited_object') || urgentTypes.includes('multiple_persons') || urgentTypes.includes('face_spoof_detected')) {
            toast.error(`PROCTORING ALERT (${urgentTypes[0]}): ${studentLabel}`, { duration: 6000 });
          } else if (urgentTypes.includes('navigation_attempt')) {
            toast(`Navigation attempt blocked for ${studentLabel}`, { icon: '⚠️', duration: 5000 });
          } else if (updated.riskLevel === 'HIGH') {
            toast.error(`High risk (${updated.riskScore}): ${studentLabel}`);
          }
        }
      },
    });

    return cleanup;
  }, [selectedExamId, sessionsData?.proctoringStatus, loadProctoredExams]);

  const handleSelectExam = (examId: number) => {
    setSelectedExamId(examId);
    setSelectedSession(null);
    setSessionTimeline(null);
    setSearchParams({ examId: String(examId) });
  };

  const handleStartProctoring = async (examId: number) => {
    try {
      setActionBusy(true);
      await apiService.startExamProctoring(examId);
      toast.success('Proctoring room is now LIVE');
      await loadProctoredExams();
      if (selectedExamId === examId) {
        await loadExamSessions(examId);
      }
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, 'Could not start proctoring'));
    } finally {
      setActionBusy(false);
    }
  };

  const handleStopProctoring = async (examId: number) => {
    try {
      setActionBusy(true);
      await apiService.stopExamProctoring(examId);
      toast.success('Proctoring ended for this exam');
      await loadProctoredExams();
      if (selectedExamId === examId) {
        await loadExamSessions(examId);
      }
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, 'Could not stop proctoring'));
    } finally {
      setActionBusy(false);
    }
  };

  const handleAction = async (
    actionType: 'DISMISS_FLAG' | 'CONFIRM_FLAG' | 'WARN' | 'PAUSE' | 'RESUME' | 'TERMINATE',
    eventId?: number
  ) => {
    if (!selectedSession) return;
    try {
      setActionBusy(true);
      const res = await apiService.applyProctorAction(selectedSession.sessionUid, {
        actionType,
        eventId,
        reason: actionReason.trim() || undefined
      });
      toast.success(`Action ${actionType} recorded`);
      setActionReason('');
      if (res?.session) {
        setSelectedSession(res.session);
        await loadSessionDetail(res.session);
      }
      if (selectedExamId) {
        await loadExamSessions(selectedExamId);
        await loadProctoredExams();
      }
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, `Failed to execute ${actionType}`));
    } finally {
      setActionBusy(false);
    }
  };

  const handleReviewAppeal = async (appealId: number, status: 'APPROVED' | 'REJECTED') => {
    if (!selectedSession) return;
    try {
      setActionBusy(true);
      await apiService.reviewProctorAppeal(appealId, status, actionReason.trim() || undefined);
      toast.success(`Appeal ${status.toLowerCase()}`);
      setActionReason('');
      await loadSessionDetail(selectedSession);
    } catch (error: unknown) {
      toast.error(getErrorMessage(error, 'Failed to review appeal'));
    } finally {
      setActionBusy(false);
    }
  };

  const filteredExams = exams.filter((exam) => {
    const matchesSearch =
      exam.title.toLowerCase().includes(searchTerm.toLowerCase()) ||
      (exam.courseName || '').toLowerCase().includes(searchTerm.toLowerCase()) ||
      (exam.instructorName || '').toLowerCase().includes(searchTerm.toLowerCase());
    const matchesStatus = statusFilter === 'ALL' || exam.proctoringStatus === statusFilter;
    return matchesSearch && matchesStatus;
  });

  const liveCount = exams.filter((e) => e.proctoringStatus === 'LIVE').length;
  const totalActiveStudents = exams.reduce((sum, e) => sum + (e.activeSessions || 0), 0);
  const totalHighRisk = exams.reduce((sum, e) => sum + (e.highRiskCount || 0), 0);

  const riskBadgeStyle = (level: string) => {
    if (level === 'HIGH') return 'bg-red-100 text-red-800 border-red-200';
    if (level === 'MEDIUM') return 'bg-amber-100 text-amber-800 border-amber-200';
    return 'bg-emerald-100 text-emerald-800 border-emerald-200';
  };

  const statusBadgeStyle = (status: string) => {
    if (status === 'LIVE') return 'bg-emerald-100 text-emerald-800 border-emerald-200';
    if (status === 'ENDED') return 'bg-slate-100 text-slate-700 border-slate-200';
    return 'bg-amber-100 text-amber-800 border-amber-200';
  };

  return (
    <DashboardLayout>
      <div className="space-y-6">
        {/* Header */}
        <div className="bg-white rounded-2xl p-6 shadow-sm border border-gray-200 flex flex-col md:flex-row md:items-center md:justify-between gap-4">
          <div className="flex items-center space-x-3">
            <div className="p-3 bg-indigo-600 rounded-xl text-white">
              <ShieldCheck className="h-6 w-6" />
            </div>
            <div>
              <h1 className="text-2xl font-bold text-gray-900">
                {isAdmin ? 'Platform Proctoring Monitor' : 'Instructor Live Proctoring Console'}
              </h1>
              <p className="text-sm text-gray-600">
                {isAdmin
                  ? 'Monitor all active AI-proctored exams, live student risk scores, and escalations platform-wide.'
                  : 'Monitor live AI proctoring sessions, risk flags, and appeals for exams in your courses.'}
              </p>
            </div>
          </div>
          <button
            onClick={() => {
              loadProctoredExams();
              if (selectedExamId) loadExamSessions(selectedExamId);
            }}
            className="inline-flex items-center px-4 py-2 bg-gray-100 hover:bg-gray-200 text-gray-800 rounded-xl text-sm font-semibold transition-colors"
          >
            <RefreshCw className="h-4 w-4 mr-2" />
            Refresh
          </button>
        </div>

        {/* Summary KPIs */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <div className="bg-white rounded-2xl p-5 shadow-sm border border-gray-200">
            <div className="flex items-center justify-between text-gray-500 text-sm font-medium mb-1">
              <span>Proctored Exams</span>
              <ShieldCheck className="h-5 w-5 text-indigo-600" />
            </div>
            <p className="text-2xl font-bold text-gray-900">{exams.length}</p>
          </div>
          <div className="bg-white rounded-2xl p-5 shadow-sm border border-gray-200">
            <div className="flex items-center justify-between text-gray-500 text-sm font-medium mb-1">
              <span>Currently Live Rooms</span>
              <Radio className="h-5 w-5 text-emerald-600" />
            </div>
            <p className="text-2xl font-bold text-emerald-700">{liveCount}</p>
          </div>
          <div className="bg-white rounded-2xl p-5 shadow-sm border border-gray-200">
            <div className="flex items-center justify-between text-gray-500 text-sm font-medium mb-1">
              <span>Active Students</span>
              <Users className="h-5 w-5 text-blue-600" />
            </div>
            <p className="text-2xl font-bold text-gray-900">{totalActiveStudents}</p>
          </div>
          <div className="bg-white rounded-2xl p-5 shadow-sm border border-gray-200">
            <div className="flex items-center justify-between text-gray-500 text-sm font-medium mb-1">
              <span>High-Risk Queue</span>
              <AlertTriangle className="h-5 w-5 text-red-600" />
            </div>
            <p className="text-2xl font-bold text-red-600">{totalHighRisk}</p>
          </div>
        </div>

        {/* Filters + Exam List */}
        <div className="bg-white rounded-2xl p-6 shadow-sm border border-gray-200 space-y-4">
          <div className="flex flex-col md:flex-row gap-3 md:items-center justify-between">
            <div className="relative flex-1 max-w-md">
              <Search className="h-4 w-4 text-gray-400 absolute left-3 top-3" />
              <input
                type="text"
                value={searchTerm}
                onChange={(e) => setSearchTerm(e.target.value)}
                placeholder="Search by exam, course, or instructor..."
                className="w-full pl-9 pr-4 py-2 border border-gray-300 rounded-xl text-sm focus:ring-2 focus:ring-indigo-500 focus:border-transparent"
              />
            </div>
            <div className="flex items-center space-x-2">
              {(['ALL', 'LIVE', 'NOT_STARTED', 'ENDED'] as const).map((status) => (
                <button
                  key={status}
                  onClick={() => setStatusFilter(status)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold border transition-colors ${
                    statusFilter === status
                      ? 'bg-indigo-600 text-white border-indigo-600'
                      : 'bg-white text-gray-700 border-gray-200 hover:bg-gray-50'
                  }`}
                >
                  {status === 'NOT_STARTED' ? 'Not Started' : status}
                </button>
              ))}
            </div>
          </div>

          {loading ? (
            <div className="py-10 text-center text-sm text-gray-500">Loading proctored exams...</div>
          ) : filteredExams.length === 0 ? (
            <div className="py-10 text-center text-sm text-gray-500">
              No AI-proctored exams found. Enable AI Proctoring when creating or editing an exam.
            </div>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
              {filteredExams.map((exam) => (
                <div
                  key={exam.examId}
                  className={`p-5 rounded-xl border transition-all ${
                    selectedExamId === exam.examId
                      ? 'border-indigo-500 ring-2 ring-indigo-100 bg-indigo-50/30'
                      : 'border-gray-200 bg-white hover:border-gray-300'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2 mb-2">
                    <div>
                      <h3 className="font-bold text-gray-900 line-clamp-1">{exam.title}</h3>
                      <p className="text-xs text-gray-500">
                        {exam.courseName || 'No Course'}
                        {isAdmin && exam.instructorName ? ` • ${exam.instructorName}` : ''}
                      </p>
                    </div>
                    <span className={`px-2.5 py-0.5 rounded-full text-xs font-bold border ${statusBadgeStyle(exam.proctoringStatus)}`}>
                      {exam.proctoringStatus}
                    </span>
                  </div>

                  <div className="grid grid-cols-3 gap-2 my-3 text-center bg-gray-50 rounded-lg p-2">
                    <div>
                      <p className="text-[11px] text-gray-500">Sessions</p>
                      <p className="text-sm font-bold text-gray-900">{exam.totalSessions}</p>
                    </div>
                    <div>
                      <p className="text-[11px] text-gray-500">Active</p>
                      <p className="text-sm font-bold text-blue-700">{exam.activeSessions}</p>
                    </div>
                    <div>
                      <p className="text-[11px] text-gray-500">High Risk</p>
                      <p className="text-sm font-bold text-red-600">{exam.highRiskCount}</p>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-2 pt-2">
                    <button
                      onClick={() => handleSelectExam(exam.examId)}
                      className="flex-1 inline-flex items-center justify-center px-3 py-2 bg-indigo-600 hover:bg-indigo-700 text-white rounded-lg text-xs font-semibold transition-colors"
                    >
                      <Eye className="h-3.5 w-3.5 mr-1.5" />
                      {exam.proctoringStatus === 'LIVE' ? 'Inspect Live Sessions' : 'View Sessions'}
                    </button>
                    {exam.proctoringStatus === 'NOT_STARTED' && (
                      <button
                        disabled={actionBusy}
                        onClick={() => handleStartProctoring(exam.examId)}
                        className="inline-flex items-center px-3 py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-lg text-xs font-semibold"
                      >
                        <Play className="h-3.5 w-3.5 mr-1" />
                        Start Room
                      </button>
                    )}
                    {exam.proctoringStatus === 'LIVE' && (
                      <button
                        disabled={actionBusy}
                        onClick={() => handleStopProctoring(exam.examId)}
                        className="inline-flex items-center px-3 py-2 bg-gray-700 hover:bg-gray-800 text-white rounded-lg text-xs font-semibold"
                      >
                        <Square className="h-3.5 w-3.5 mr-1" />
                        End
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Selected Exam Sessions Table */}
        {selectedExamId && sessionsData && (
          <div className="bg-white rounded-2xl p-6 shadow-sm border border-gray-200 space-y-6">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
              <div>
                <h2 className="text-lg font-bold text-gray-900 flex items-center gap-2">
                  <span>Sessions: {sessionsData.examTitle}</span>
                  {stompLiveConnected && (
                    <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-bold bg-emerald-100 text-emerald-700">
                      <Radio className="h-3 w-3 mr-1 animate-pulse" />
                      STOMP Live
                    </span>
                  )}
                </h2>
                <p className="text-xs text-gray-500">
                  Status: <span className="font-semibold">{sessionsData.proctoringStatus}</span> • Ordered by highest risk score
                </p>
              </div>
              {sessionsData.proctoringStatus === 'NOT_STARTED' && (
                <button
                  disabled={actionBusy}
                  onClick={() => handleStartProctoring(sessionsData.examId)}
                  className="inline-flex items-center px-4 py-2 bg-emerald-600 hover:bg-emerald-700 text-white rounded-xl text-xs font-bold"
                >
                  <Play className="h-3.5 w-3.5 mr-1.5" />
                  Start Proctoring Room Now
                </button>
              )}
            </div>

            {sessionsData.proctoringStatus === 'LIVE' && (
              <LiveWebRtcGrid
                examId={sessionsData.examId}
                proctoringStatus={sessionsData.proctoringStatus}
                sessions={sessionsData.sessions}
                onInspectSession={(s) => {
                  const full = sessionsData.sessions.find((item) => item.sessionUid === s.sessionUid);
                  if (full) void loadSessionDetail(full);
                }}
              />
            )}

            {liveAlerts.length > 0 && (
              <div className="p-4 rounded-xl border border-amber-200 bg-amber-50/50 space-y-2">
                <h3 className="text-xs font-bold text-amber-900 uppercase tracking-wider">
                  Real-Time Alert Feed
                </h3>
                <div className="space-y-1.5 max-h-40 overflow-y-auto">
                  {liveAlerts.map((al) => {
                    const isCritical = al.eventType === 'face_mismatch'
                      || al.eventType === 'face_missing_auto_submit'
                      || al.eventType === 'prohibited_object'
                      || al.eventType === 'multiple_persons'
                      || al.eventType === 'face_spoof_detected';
                    return (
                      <div
                        key={al.uid}
                        className={`text-xs flex items-center justify-between px-3 py-1.5 rounded-lg border ${
                          isCritical ? 'bg-red-50 border-red-300' : 'bg-white border-amber-100'
                        }`}
                      >
                        <span>
                          <strong className="text-gray-900">{al.studentName}</strong> flagged for{' '}
                          <span className={`font-semibold ${isCritical ? 'text-red-700' : 'text-indigo-700'}`}>
                            {al.eventType.replace(/_/g, ' ')}
                          </span>
                        </span>
                        <span className={`px-2 py-0.5 rounded text-[11px] font-bold border ${riskBadgeStyle(al.riskLevel)}`}>
                          {al.riskLevel} ({al.riskScore})
                        </span>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {loadingSessions ? (
              <div className="py-8 text-center text-sm text-gray-500">Loading sessions...</div>
            ) : sessionsData.sessions.length === 0 ? (
              <div className="py-8 text-center text-sm text-gray-500">
                No student proctoring sessions recorded yet for this exam.
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-gray-200 text-sm">
                  <thead className="bg-gray-50">
                    <tr>
                      <th className="px-4 py-3 text-left font-semibold text-gray-700">Student</th>
                      <th className="px-4 py-3 text-left font-semibold text-gray-700">Status</th>
                      <th className="px-4 py-3 text-left font-semibold text-gray-700">Risk Score</th>
                      <th className="px-4 py-3 text-left font-semibold text-gray-700">Alerts</th>
                      <th className="px-4 py-3 text-left font-semibold text-gray-700">Tab Switches</th>
                      <th className="px-4 py-3 text-right font-semibold text-gray-700">Inspect</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-gray-100">
                    {sessionsData.sessions.map((s) => (
                      <tr key={s.sessionUid} className="hover:bg-gray-50">
                        <td className="px-4 py-3">
                          <div className="font-semibold text-gray-900">{s.studentName || s.studentUsername}</div>
                          <div className="text-xs text-gray-500">{s.studentEmail}</div>
                        </td>
                        <td className="px-4 py-3 font-medium text-gray-700">{s.status}</td>
                        <td className="px-4 py-3">
                          <span className={`px-2.5 py-1 rounded-full text-xs font-bold border ${riskBadgeStyle(s.riskLevel)}`}>
                            {s.riskLevel} ({s.riskScore}/100)
                          </span>
                        </td>
                        <td className="px-4 py-3 text-gray-700">{s.activeAlertCount}</td>
                        <td className="px-4 py-3 text-gray-700">{s.tabSwitchCount}</td>
                        <td className="px-4 py-3 text-right">
                          <button
                            onClick={() => loadSessionDetail(s)}
                            className="px-3 py-1.5 bg-indigo-50 hover:bg-indigo-100 text-indigo-700 rounded-lg text-xs font-semibold"
                          >
                            Review Timeline & Actions
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}

        {/* Session Detail, Intervention & Appeal Panel */}
        {selectedSession && (
          <div className="bg-white rounded-2xl p-6 shadow-sm border border-gray-200 space-y-5">
            <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 border-b border-gray-100 pb-4">
              <div>
                <h3 className="text-lg font-bold text-gray-900">
                  Student Session: {selectedSession.studentName || selectedSession.studentUsername}
                </h3>
                <p className="text-xs text-gray-500">
                  Session ID: {selectedSession.sessionUid} • State: {selectedSession.status} • Risk: {selectedSession.riskLevel} ({selectedSession.riskScore}/100)
                </p>
              </div>
              {sessionsData?.proctoringStatus === 'LIVE' && selectedSession.status !== 'TERMINATED' && (
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    disabled={actionBusy}
                    onClick={() => handleAction('WARN')}
                    className="inline-flex items-center px-3 py-1.5 bg-amber-100 hover:bg-amber-200 text-amber-800 rounded-lg text-xs font-semibold"
                  >
                    <MessageSquareWarning className="h-3.5 w-3.5 mr-1" />
                    Warn
                  </button>
                  {selectedSession.status === 'PAUSED' ? (
                    <button
                      disabled={actionBusy}
                      onClick={() => handleAction('RESUME')}
                      className="inline-flex items-center px-3 py-1.5 bg-emerald-100 hover:bg-emerald-200 text-emerald-800 rounded-lg text-xs font-semibold"
                    >
                      <Play className="h-3.5 w-3.5 mr-1" />
                      Resume
                    </button>
                  ) : (
                    <button
                      disabled={actionBusy}
                      onClick={() => handleAction('PAUSE')}
                      className="inline-flex items-center px-3 py-1.5 bg-blue-100 hover:bg-blue-200 text-blue-800 rounded-lg text-xs font-semibold"
                    >
                      <Pause className="h-3.5 w-3.5 mr-1" />
                      Pause
                    </button>
                  )}
                  <button
                    disabled={actionBusy}
                    onClick={() => handleAction('TERMINATE')}
                    className="inline-flex items-center px-3 py-1.5 bg-red-600 hover:bg-red-700 text-white rounded-lg text-xs font-semibold"
                  >
                    <Ban className="h-3.5 w-3.5 mr-1" />
                    Terminate
                  </button>
                </div>
              )}
            </div>

            <div>
              <label className="block text-xs font-semibold text-gray-600 mb-1">
                Optional Proctor Audit Note / Reason (logged on next action)
              </label>
              <input
                type="text"
                value={actionReason}
                onChange={(e) => setActionReason(e.target.value)}
                placeholder="e.g., Confirmed phone visible / Dismissed brief lighting reflection"
                className="w-full max-w-xl px-3 py-2 border border-gray-300 rounded-lg text-sm"
              />
            </div>

            {loadingTimeline ? (
              <div className="py-6 text-sm text-gray-500">Loading events and audit trail...</div>
            ) : (
              <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
                <div className="space-y-3">
                  <h4 className="font-bold text-gray-800 text-sm flex items-center">
                    <FileWarning className="h-4 w-4 mr-2 text-amber-600" />
                    Suspicion Timeline ({sessionTimeline?.events?.length || 0})
                  </h4>
                  {!sessionTimeline?.events?.length ? (
                    <p className="text-xs text-gray-500">No proctoring flags recorded for this session.</p>
                  ) : (
                    <div className="space-y-2 max-h-96 overflow-y-auto pr-1">
                      {sessionTimeline.events.map((ev) => (
                        <div key={ev.id} className="p-3 rounded-xl border border-gray-200 bg-gray-50 flex items-start justify-between gap-3">
                          <div className="space-y-1">
                            <div className="flex items-center gap-2 flex-wrap">
                              <span className="font-semibold text-xs text-gray-900">{ev.eventType}</span>
                              <span className="text-[11px] px-2 py-0.5 rounded bg-white border text-gray-600">
                                {ev.module} • conf {Math.round(ev.confidence * 100)}%
                              </span>
                              <span className={`text-[11px] px-2 py-0.5 rounded font-semibold ${
                                ev.reviewStatus === 'DISMISSED'
                                  ? 'bg-gray-200 text-gray-600 line-through'
                                  : ev.reviewStatus === 'CONFIRMED'
                                    ? 'bg-red-100 text-red-700'
                                    : 'bg-amber-100 text-amber-800'
                              }`}>
                                {ev.reviewStatus}
                              </span>
                            </div>
                            <div className="text-[11px] text-gray-500 flex items-center">
                              <Clock className="h-3 w-3 mr-1" />
                              {new Date(ev.occurredAt).toLocaleString()} • Weight {ev.weightApplied}
                            </div>
                            {ev.evidenceUrl && (
                              <a
                                href={ev.evidenceUrl}
                                target="_blank"
                                rel="noreferrer"
                                className="inline-block text-xs text-indigo-600 hover:underline font-medium"
                              >
                                View Evidence Snapshot
                              </a>
                            )}
                          </div>
                          {ev.reviewStatus !== 'DISMISSED' && (
                            <div className="flex flex-col gap-1">
                              <button
                                disabled={actionBusy}
                                onClick={() => handleAction('DISMISS_FLAG', ev.id)}
                                className="inline-flex items-center px-2 py-1 bg-white border border-gray-300 hover:bg-gray-100 rounded text-[11px] font-semibold text-gray-700"
                              >
                                <XCircle className="h-3 w-3 mr-1" />
                                Dismiss
                              </button>
                              {ev.reviewStatus !== 'CONFIRMED' && (
                                <button
                                  disabled={actionBusy}
                                  onClick={() => handleAction('CONFIRM_FLAG', ev.id)}
                                  className="inline-flex items-center px-2 py-1 bg-red-50 border border-red-200 hover:bg-red-100 rounded text-[11px] font-semibold text-red-700"
                                >
                                  <CheckCircle className="h-3 w-3 mr-1" />
                                  Confirm
                                </button>
                              )}
                            </div>
                          )}
                        </div>
                      ))}
                    </div>
                  )}
                </div>

                <div className="space-y-4">
                  <div className="space-y-2">
                    <h4 className="font-bold text-gray-800 text-sm">Proctor Action Audit Log</h4>
                    {!sessionTimeline?.actions?.length ? (
                      <p className="text-xs text-gray-500">No human proctor interventions logged yet.</p>
                    ) : (
                      <div className="space-y-2 max-h-56 overflow-y-auto">
                        {sessionTimeline.actions.map((act: ProctorActionItem) => (
                          <div key={act.id} className="p-2.5 rounded-lg border border-gray-200 text-xs">
                            <span className="font-bold text-gray-900">{act.actionType}</span> by{' '}
                            <span className="font-semibold text-indigo-700">{act.actedByRole}</span>
                            {act.reason ? ` — "${act.reason}"` : ''}
                            <div className="text-[11px] text-gray-500 mt-0.5">
                              {new Date(act.createdAt).toLocaleString()}
                            </div>
                          </div>
                        ))}
                      </div>
                    )}
                  </div>

                  {sessionTimeline?.appeal && (
                    <div className="p-4 rounded-xl border border-indigo-200 bg-indigo-50/50 space-y-2">
                      <div className="flex items-center justify-between">
                        <h4 className="font-bold text-indigo-900 text-sm">Student Appeal</h4>
                        <span className="text-xs font-bold px-2 py-0.5 rounded bg-white border">
                          {sessionTimeline.appeal.status}
                        </span>
                      </div>
                      <p className="text-xs text-gray-800">{sessionTimeline.appeal.appealText}</p>
                      {sessionTimeline.appeal.status === 'PENDING' && (
                        <div className="flex gap-2 pt-1">
                          <button
                            disabled={actionBusy}
                            onClick={() => handleReviewAppeal(sessionTimeline.appeal.id, 'APPROVED')}
                            className="px-3 py-1 bg-emerald-600 hover:bg-emerald-700 text-white rounded text-xs font-semibold"
                          >
                            Approve Appeal
                          </button>
                          <button
                            disabled={actionBusy}
                            onClick={() => handleReviewAppeal(sessionTimeline.appeal.id, 'REJECTED')}
                            className="px-3 py-1 bg-red-600 hover:bg-red-700 text-white rounded text-xs font-semibold"
                          >
                            Reject Appeal
                          </button>
                        </div>
                      )}
                    </div>
                  )}
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </DashboardLayout>
  );
};

export default ProctorMonitorHub;
