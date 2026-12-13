import React, { useEffect, useRef, useState } from 'react';
import { Camera, Mic, Monitor, ShieldCheck, AlertTriangle, Radio, PauseCircle, Ban, WifiOff } from 'lucide-react';
import { createLocalTracks, LocalTrack, Room, Track, VideoPresets } from 'livekit-client';
import toast from 'react-hot-toast';
import { apiService } from '../../services/apiService';
import { connectProctoringStomp, StudentProctorCommand } from '../../utils/proctoringSocket';
import { KeystrokeMonitor } from '../../utils/keystrokeMonitor';
import { captureVideoSnapshotDataUrl, EdgeProctorAnalyzer, EdgeProctorEvent } from '../../utils/edgeProctorAnalyzer';

export interface ActiveProctoringSessionInfo {
  sessionUid: string;
  proctorJwt: string;
  aiWsUrl: string;
  liveKitUrl: string;
  liveKitToken: string;
  roomName: string;
  allowReadingAloud: boolean;
  snapshotIntervalSec: number;
}

export interface TelemetryEventInput {
  module: string;
  eventType: string;
  confidence?: number;
  severity?: string;
  evidenceUrl?: string;
  details?: Record<string, unknown>;
}

interface StudentProctoringPanelProps {
  examId: string | number;
  sessionInfo: ActiveProctoringSessionInfo;
  telemetryQueueRef: React.MutableRefObject<TelemetryEventInput[]>;
  initialScreenStream?: MediaStream | null;
  isPaused: boolean;
  isTerminated: boolean;
  onPauseChange: (paused: boolean, reason?: string) => void;
  onTerminate: (reason?: string) => void;
}

const StudentProctoringPanel: React.FC<StudentProctoringPanelProps> = ({
  sessionInfo,
  telemetryQueueRef,
  initialScreenStream,
  isPaused,
  isTerminated,
  onPauseChange,
  onTerminate,
}) => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const analyzerRef = useRef<EdgeProctorAnalyzer | null>(null);
  const liveKitRoomRef = useRef<Room | null>(null);
  const aiWsRef = useRef<WebSocket | null>(null);
  const screenStreamRef = useRef<MediaStream | null>(initialScreenStream ?? null);
  const unmountingRef = useRef(false);

  const [cameraActive, setCameraActive] = useState(false);
  const [micActive, setMicActive] = useState(false);
  const [screenActive, setScreenActive] = useState(Boolean(initialScreenStream?.getVideoTracks().some((t) => t.readyState === 'live')));
  const [liveKitConnected, setLiveKitConnected] = useState(false);
  const [edgeAiReady, setEdgeAiReady] = useState<boolean | null>(null);
  const [warningBanner, setWarningBanner] = useState<string | null>(null);
  const [pauseReason, setPauseReason] = useState<string | null>(null);
  const [terminateReason, setTerminateReason] = useState<string | null>(null);
  const [fallbackNotice, setFallbackNotice] = useState<string | null>(null);

  const enqueueTelemetry = (event: TelemetryEventInput) => {
    telemetryQueueRef.current.push(event);
  };

  const attachScreenStream = async (stream: MediaStream, roomOverride?: Room | null) => {
    const screenTrack = stream.getVideoTracks()[0];
    if (!screenTrack) return;

    // Stop prior track cleanly if replacing
    if (screenStreamRef.current && screenStreamRef.current !== stream) {
      screenStreamRef.current.getTracks().forEach((t) => t.stop());
    }
    screenStreamRef.current = stream;
    setScreenActive(screenTrack.readyState === 'live');

    screenTrack.onended = () => {
      if (unmountingRef.current) return;
      setScreenActive(false);
      const activeRoom = liveKitRoomRef.current;
      if (activeRoom) {
        void activeRoom.localParticipant.unpublishTrack(screenTrack, false).catch(() => undefined);
      }
      enqueueTelemetry({
        module: 'browser',
        eventType: 'screen_share_stopped',
        confidence: 1.0,
        severity: 'medium',
        details: { reason: 'user_stopped_screen_share' },
      });
      toast.error('Screen sharing stopped — please click "Share Screen" in the proctor card.');
      setWarningBanner('Screen sharing stopped. Please resume sharing your entire screen.');
    };

    const targetRoom = roomOverride ?? liveKitRoomRef.current;
    if (targetRoom) {
      try {
        await targetRoom.localParticipant.publishTrack(screenTrack, {
          source: Track.Source.ScreenShare,
          name: 'screen-share',
        });
      } catch {
        // Non-blocking if LiveKit room not yet connected
      }
    }
  };

  const handleManualScreenShare = async () => {
    if (!navigator.mediaDevices?.getDisplayMedia) {
      toast.error('Screen sharing is not supported in this browser.');
      return;
    }
    try {
      const stream = await navigator.mediaDevices.getDisplayMedia({
        video: { frameRate: { ideal: 8, max: 12 } },
        audio: false,
      });
      await attachScreenStream(stream);
      toast.success('Screen sharing connected to live proctor');
    } catch {
      enqueueTelemetry({
        module: 'browser',
        eventType: 'screen_share_denied',
        confidence: 1.0,
        severity: 'medium',
        details: { reason: 'manual_share_declined' },
      });
      toast.error('Screen share request was cancelled.');
    }
  };

  // 1. Setup Webcam + Edge MediaPipe Vision + Client Audio Energy + LiveKit Publisher
  useEffect(() => {
    let cancelled = false;
    let mediaStream: MediaStream | null = null;
    let localTracks: LocalTrack[] = [];
    let frameTimer: number | null = null;
    let keyframeTimer: number | null = null;
    let audioCtx: AudioContext | null = null;
    let audioTimer: number | null = null;
    let mediaRecorder: MediaRecorder | null = null;

    const setupMediaAndPipeline = async () => {
      try {
        mediaStream = await navigator.mediaDevices.getUserMedia({
          video: { width: { ideal: 640 }, height: { ideal: 480 }, facingMode: 'user' },
          audio: true,
        });
        if (cancelled) {
          mediaStream.getTracks().forEach((t) => t.stop());
          return;
        }
        setCameraActive(mediaStream.getVideoTracks().length > 0);
        setMicActive(mediaStream.getAudioTracks().length > 0);

        if (videoRef.current) {
          videoRef.current.srcObject = mediaStream;
          await videoRef.current.play().catch(() => undefined);
        }

        // Initialize MediaPipe WASM edge analyzer (non-blocking if offline)
        const analyzer = new EdgeProctorAnalyzer();
        analyzerRef.current = analyzer;
        const initRes = await analyzer.init();
        if (!cancelled) {
          setEdgeAiReady(initRes.ready);
        }

        // Connect optional direct AI WebSocket if configured & reachable
        if (sessionInfo.aiWsUrl && /^wss?:\/\//i.test(sessionInfo.aiWsUrl)) {
          try {
            const wsUrl = `${sessionInfo.aiWsUrl.replace(/\/$/, '')}/${encodeURIComponent(sessionInfo.sessionUid)}?token=${encodeURIComponent(sessionInfo.proctorJwt)}`;
            const ws = new WebSocket(wsUrl);
            ws.onerror = () => {
              // Fallback safely without disturbing exam
            };
            aiWsRef.current = ws;
          } catch {
            // Ignore AI WS errors; exam continues smoothly
          }
        }

        // Send initial identity keyframe if AI WS opens
        const pushSnapshotToAi = (triggerType: string) => {
          const ws = aiWsRef.current;
          if (!ws || ws.readyState !== WebSocket.OPEN || !videoRef.current) return;
          const dataUrl = captureVideoSnapshotDataUrl(videoRef.current, 640, 0.84);
          if (dataUrl) {
            ws.send(JSON.stringify({ type: 'frame', trigger: triggerType, image: dataUrl }));
          }
        };

        // Run MediaPipe frame check every ~800ms
        frameTimer = window.setInterval(() => {
          if (!videoRef.current || !analyzerRef.current) return;
          const edgeEvents: EdgeProctorEvent[] = analyzerRef.current.analyzeFrame(videoRef.current);
          if (edgeEvents.length > 0) {
            edgeEvents.forEach((ev) => enqueueTelemetry(ev));
            if (edgeEvents.some((ev) => ev.severity === 'high')) {
              pushSnapshotToAi(edgeEvents[0].eventType);
            }
          }
        }, 800);

        // Periodic verification keyframe to AI server
        const intervalMs = Math.max(30_000, (sessionInfo.snapshotIntervalSec || 120) * 1000);
        keyframeTimer = window.setInterval(() => {
          pushSnapshotToAi('periodic_keyframe');
        }, intervalMs);
        window.setTimeout(() => pushSnapshotToAi('initial_check'), 2500);

        // Client audio RMS speech energy gate
        if (mediaStream.getAudioTracks().length > 0) {
          try {
            const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
            audioCtx = new AudioCtx();
            const source = audioCtx.createMediaStreamSource(mediaStream);
            const analyser = audioCtx.createAnalyser();
            analyser.fftSize = 512;
            source.connect(analyser);
            const samples = new Uint8Array(analyser.frequencyBinCount);
            let speechStreak = 0;
            let lastSpeechEmit = 0;

            audioTimer = window.setInterval(() => {
              analyser.getByteTimeDomainData(samples);
              let sumSq = 0;
              for (let i = 0; i < samples.length; i += 1) {
                const norm = (samples[i] - 128) / 128;
                sumSq += norm * norm;
              }
              const rms = Math.sqrt(sumSq / samples.length);
              if (rms > 0.045) {
                speechStreak += 1;
                if (speechStreak >= 3 && Date.now() - lastSpeechEmit > 25_000) {
                  lastSpeechEmit = Date.now();
                  speechStreak = 0;
                  if (!sessionInfo.allowReadingAloud) {
                    enqueueTelemetry({
                      module: 'audio',
                      eventType: 'speech_detected',
                      confidence: 0.78,
                      severity: 'low',
                      details: { source: 'client_vad_gate', rms: Number(rms.toFixed(3)) },
                    });
                  }
                }
              } else {
                speechStreak = Math.max(0, speechStreak - 1);
              }
            }, 500);

            // Capture 2s speech chunk for Phase 3 AI server when socket is open
            if (typeof MediaRecorder !== 'undefined') {
              const audioOnly = new MediaStream(mediaStream.getAudioTracks());
              mediaRecorder = new MediaRecorder(audioOnly);
              mediaRecorder.ondataavailable = (ev) => {
                const ws = aiWsRef.current;
                if (ev.data && ev.data.size > 0 && ws && ws.readyState === WebSocket.OPEN) {
                  const reader = new FileReader();
                  reader.onloadend = () => {
                    if (typeof reader.result === 'string' && ws.readyState === WebSocket.OPEN) {
                      ws.send(JSON.stringify({ type: 'audio_chunk', dataUrl: reader.result }));
                    }
                  };
                  reader.readAsDataURL(ev.data);
                }
              };
              mediaRecorder.start(2500);
            }
          } catch {
            // Audio analyser optional; never block exam
          }
        }

        // Wire screen share track ended handler immediately even if LiveKit SFU is offline
        const initScrTrack = screenStreamRef.current?.getVideoTracks()?.[0];
        if (initScrTrack && initScrTrack.readyState === 'live') {
          void attachScreenStream(screenStreamRef.current!, null);
        }

        // Connect LiveKit SFU room and publish webcam + mic + screen tracks
        if (sessionInfo.liveKitUrl && sessionInfo.liveKitToken) {
          try {
            const room = new Room({ adaptiveStream: true, dynacast: true });
            liveKitRoomRef.current = room;
            await room.connect(sessionInfo.liveKitUrl, sessionInfo.liveKitToken);
            localTracks = await createLocalTracks({
              audio: true,
              video: { resolution: VideoPresets.h360.resolution, facingMode: 'user' },
            });
            for (const track of localTracks) {
              await room.localParticipant.publishTrack(track);
            }
            if (screenStreamRef.current && screenStreamRef.current.getVideoTracks()[0]?.readyState === 'live') {
              await attachScreenStream(screenStreamRef.current, room);
            }
            if (!cancelled) {
              setLiveKitConnected(true);
            }
          } catch {
            if (!cancelled) {
              setFallbackNotice('Live video SFU unavailable; local AI telemetry remains active');
            }
          }
        }
      } catch {
        if (!cancelled) {
          setFallbackNotice('Camera/Mic stream unavailable; behavioral telemetry active');
          enqueueTelemetry({
            module: 'computer_vision',
            eventType: 'face_not_visible',
            confidence: 0.9,
            severity: 'medium',
            details: { source: 'media_permission_denied' },
          });
        }
      }
    };

    void setupMediaAndPipeline();

    return () => {
      cancelled = true;
      unmountingRef.current = true;
      if (frameTimer !== null) window.clearInterval(frameTimer);
      if (keyframeTimer !== null) window.clearInterval(keyframeTimer);
      if (audioTimer !== null) window.clearInterval(audioTimer);
      try {
        if (mediaRecorder && mediaRecorder.state !== 'inactive') {
          mediaRecorder.stop();
        }
      } catch {
        // Ignore
      }
      try {
        void audioCtx?.close();
      } catch {
        // Ignore
      }
      analyzerRef.current?.dispose();
      localTracks.forEach((t) => {
        try {
          t.stop();
        } catch {
          // Ignore
        }
      });
      try {
        void liveKitRoomRef.current?.disconnect();
      } catch {
        // Ignore
      }
      try {
        aiWsRef.current?.close();
      } catch {
        // Ignore
      }
      mediaStream?.getTracks().forEach((t) => t.stop());
      screenStreamRef.current?.getTracks().forEach((t) => t.stop());
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sessionInfo.sessionUid]);

  // 2. Keystroke Z-Score Monitor
  useEffect(() => {
    const monitor = new KeystrokeMonitor((anomaly) => {
      enqueueTelemetry({
        module: 'behavioral',
        eventType: 'typing_anomaly',
        confidence: 0.85,
        severity: 'low',
        details: { ...anomaly },
      });
    });

    window.addEventListener('keydown', monitor.handleKeyDown);
    window.addEventListener('keyup', monitor.handleKeyUp);
    return () => {
      window.removeEventListener('keydown', monitor.handleKeyDown);
      window.removeEventListener('keyup', monitor.handleKeyUp);
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [sessionInfo.sessionUid]);

  // 3. Batch Telemetry Flusher (every 4s when queue non-empty) + 25s Heartbeat
  useEffect(() => {
    const flushTimer = window.setInterval(() => {
      if (telemetryQueueRef.current.length === 0) return;
      const batch = telemetryQueueRef.current.splice(0, 20);
      void apiService.sendProctoringTelemetry(sessionInfo.sessionUid, batch, false).catch(() => {
        // Never disrupt exam if telemetry request transiently fails
      });
    }, 4000);

    const heartbeatTimer = window.setInterval(() => {
      void apiService.sendProctoringTelemetry(sessionInfo.sessionUid, [], true).catch(() => undefined);
    }, 25000);

    return () => {
      window.clearInterval(flushTimer);
      window.clearInterval(heartbeatTimer);
    };
  }, [sessionInfo.sessionUid, telemetryQueueRef]);

  // 4. STOMP User Command Channel (/user/queue/proctor-commands)
  useEffect(() => {
    const cleanup = connectProctoringStomp({
      destination: '/user/queue/proctor-commands',
      onMessage: (raw) => {
        const msg = raw as StudentProctorCommand;
        if (!msg?.command) return;
        if (msg.command === 'AUTO_WARNING' || msg.command === 'WARN') {
          const text = msg.reason || 'Proctoring warning: Please keep your focus on the exam.';
          setWarningBanner(text);
          toast.error(text, { duration: 6000 });
        } else if (msg.command === 'PAUSE') {
          setPauseReason(msg.reason || 'Your exam was paused by the proctor for verification.');
          onPauseChange(true, msg.reason);
        } else if (msg.command === 'RESUME') {
          setPauseReason(null);
          onPauseChange(false);
          toast.success('Exam resumed by proctor');
        } else if (msg.command === 'TERMINATE') {
          setTerminateReason(msg.reason || 'Your session was terminated by a proctor.');
          onTerminate(msg.reason);
        }
      },
    });
    return cleanup;
  }, [onPauseChange, onTerminate]);

  return (
    <>
      {/* Live Proctoring Status & Mini Camera PiP */}
      <div className="fixed bottom-4 right-4 z-30 bg-white/95 backdrop-blur border border-indigo-200 rounded-2xl shadow-xl p-2.5 w-48">
        <div className="flex items-center justify-between text-[11px] font-bold text-gray-800 mb-1.5 px-1">
          <span className="inline-flex items-center text-indigo-700">
            <Radio className="h-3 w-3 mr-1 text-red-500 animate-pulse" />
            Proctored
          </span>
          <span className="text-[10px] text-gray-500">
            {liveKitConnected ? 'WebRTC Live' : edgeAiReady ? 'Edge AI' : 'Active'}
          </span>
        </div>
        <div className="relative rounded-xl overflow-hidden bg-slate-900 aspect-video flex items-center justify-center">
          <video ref={videoRef} muted playsInline className="w-full h-full object-cover transform scale-x-[-1]" />
          {!cameraActive && (
            <span className="absolute text-[10px] text-white/80">Camera inactive</span>
          )}
        </div>
        <div className="flex items-center justify-between mt-1.5 px-1 text-[10px] text-gray-600">
          <span className={`inline-flex items-center ${cameraActive ? 'text-emerald-700' : 'text-red-600'}`}>
            <Camera className="h-3 w-3 mr-1" />
            {cameraActive ? 'Cam' : 'No Cam'}
          </span>
          <span className={`inline-flex items-center ${micActive ? 'text-emerald-700' : 'text-red-600'}`}>
            <Mic className="h-3 w-3 mr-1" />
            {micActive ? 'Mic' : 'No Mic'}
          </span>
          <span className={`inline-flex items-center ${screenActive ? 'text-emerald-700' : 'text-amber-700'}`}>
            <Monitor className="h-3 w-3 mr-1" />
            {screenActive ? 'Screen' : 'No Scr'}
          </span>
          <span title="Human-in-the-loop monitored" className="inline-flex items-center text-indigo-700">
            <ShieldCheck className="h-3 w-3" />
          </span>
        </div>
        {!screenActive && (
          <button
            type="button"
            onClick={() => void handleManualScreenShare()}
            className="mt-1.5 w-full py-1 px-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white text-[10px] font-semibold inline-flex items-center justify-center gap-1 transition-colors"
          >
            <Monitor className="h-3 w-3" />
            Share Screen
          </button>
        )}
        {fallbackNotice && (
          <div className="mt-1 px-1 text-[9px] text-amber-700 flex items-center">
            <WifiOff className="h-2.5 w-2.5 mr-1 shrink-0" />
            <span className="truncate" title={fallbackNotice}>{fallbackNotice}</span>
          </div>
        )}
      </div>

      {/* Medium-Risk / Proctor Warning Banner */}
      {warningBanner && !isPaused && !isTerminated && (
        <div className="fixed top-20 left-1/2 -translate-x-1/2 z-40 max-w-xl w-[92%] bg-amber-50 border border-amber-300 text-amber-900 px-4 py-3 rounded-xl shadow-lg flex items-center justify-between gap-3">
          <div className="flex items-center space-x-2 text-sm font-medium">
            <AlertTriangle className="h-5 w-5 text-amber-600 shrink-0" />
            <span>{warningBanner}</span>
          </div>
          <button
            onClick={() => setWarningBanner(null)}
            className="text-xs font-bold text-amber-800 hover:underline shrink-0"
          >
            Dismiss
          </button>
        </div>
      )}

      {/* Proctor Pause Overlay */}
      {isPaused && !isTerminated && (
        <div className="fixed inset-0 bg-slate-900/80 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl p-8 max-w-md w-full text-center shadow-2xl space-y-4">
            <PauseCircle className="h-14 w-14 text-blue-600 mx-auto" />
            <h2 className="text-2xl font-bold text-gray-900">Exam Paused by Proctor</h2>
            <p className="text-sm text-gray-600">
              {pauseReason || 'Your timer is paused while the proctor performs a quick review. Please wait in front of your camera.'}
            </p>
          </div>
        </div>
      )}

      {/* Proctor Terminated Overlay */}
      {isTerminated && (
        <div className="fixed inset-0 bg-slate-900/90 backdrop-blur-sm z-50 flex items-center justify-center p-4">
          <div className="bg-white rounded-2xl p-8 max-w-md w-full text-center shadow-2xl space-y-4">
            <Ban className="h-14 w-14 text-red-600 mx-auto" />
            <h2 className="text-2xl font-bold text-gray-900">Session Terminated</h2>
            <p className="text-sm text-gray-600">
              {terminateReason || 'Your exam was terminated by the proctor and submitted. You may submit an appeal from your results page.'}
            </p>
          </div>
        </div>
      )}
    </>
  );
};

export default StudentProctoringPanel;
