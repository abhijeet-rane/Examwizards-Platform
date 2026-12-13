import React, { useEffect, useRef, useState } from 'react';
import { Room, RoomEvent, RemoteParticipant, RemoteTrack, Track } from 'livekit-client';
import { Video, VideoOff, Volume2, VolumeX, Maximize2, Minimize2, Radio, AlertTriangle, Monitor } from 'lucide-react';
import { apiService } from '../../services/apiService';

export interface GridStudentSession {
  id: number;
  sessionUid: string;
  studentId: number;
  studentName?: string;
  studentUsername?: string;
  status: 'ACTIVE' | 'PAUSED' | 'TERMINATED' | 'COMPLETED';
  riskScore: number;
  riskLevel: 'LOW' | 'MEDIUM' | 'HIGH';
  tabSwitchCount: number;
  activeAlertCount: number;
  lastThumbnailUrl?: string;
}

interface LiveWebRtcGridProps {
  examId: number;
  proctoringStatus: string;
  sessions: GridStudentSession[];
  onInspectSession: (session: GridStudentSession) => void;
}

interface RemoteMediaEntry {
  participantIdentity: string;
  cameraTrack: RemoteTrack | null;
  screenTrack: RemoteTrack | null;
  audioTrack: RemoteTrack | null;
}

const ParticipantVideoTile: React.FC<{
  session: GridStudentSession;
  media?: RemoteMediaEntry;
  expanded: boolean;
  onToggleExpand: () => void;
  onInspect: () => void;
}> = ({ session, media, expanded, onToggleExpand, onInspect }) => {
  const cameraElRef = useRef<HTMLVideoElement | null>(null);
  const screenElRef = useRef<HTMLVideoElement | null>(null);
  const audioElRef = useRef<HTMLAudioElement | null>(null);
  const [audioListening, setAudioListening] = useState(false);
  const [preferScreen, setPreferScreen] = useState(true);

  const showingScreenMain = Boolean(media?.screenTrack) && preferScreen;

  useEffect(() => {
    const track = media?.cameraTrack;
    const el = cameraElRef.current;
    if (!track || !el) return;
    track.attach(el);
    return () => {
      track.detach(el);
    };
  }, [media?.cameraTrack, showingScreenMain]);

  useEffect(() => {
    const track = media?.screenTrack;
    const el = screenElRef.current;
    if (!track || !el) return;
    track.attach(el);
    return () => {
      track.detach(el);
    };
  }, [media?.screenTrack, showingScreenMain]);

  useEffect(() => {
    const track = media?.audioTrack;
    const el = audioElRef.current;
    if (!track || !el) return;
    if (audioListening) {
      track.attach(el);
    } else {
      track.detach(el);
    }
    return () => {
      track.detach(el);
    };
  }, [media?.audioTrack, audioListening]);

  const badgeClass =
    session.riskLevel === 'HIGH'
      ? 'bg-red-600 text-white'
      : session.riskLevel === 'MEDIUM'
        ? 'bg-amber-500 text-white'
        : 'bg-emerald-600 text-white';

  return (
    <div
      className={`rounded-xl overflow-hidden border bg-slate-950 text-white shadow-sm transition-all ${
        expanded ? 'md:col-span-2 lg:col-span-2 ring-2 ring-indigo-500' : 'border-gray-200'
      }`}
    >
      <div className="relative aspect-video bg-slate-900 flex items-center justify-center">
        {showingScreenMain ? (
          <>
            <video ref={screenElRef} autoPlay playsInline muted className="w-full h-full object-contain bg-slate-950" />
            {media?.cameraTrack && (
              <div className="absolute bottom-2 right-2 w-24 aspect-video rounded-lg overflow-hidden border border-white/40 shadow-lg bg-slate-900">
                <video ref={cameraElRef} autoPlay playsInline muted className="w-full h-full object-cover" />
              </div>
            )}
          </>
        ) : media?.cameraTrack ? (
          <video ref={cameraElRef} autoPlay playsInline muted className="w-full h-full object-cover" />
        ) : media?.screenTrack ? (
          <video ref={screenElRef} autoPlay playsInline muted className="w-full h-full object-contain bg-slate-950" />
        ) : session.lastThumbnailUrl ? (
          <img
            src={session.lastThumbnailUrl}
            alt={session.studentName || 'Snapshot'}
            className="w-full h-full object-cover opacity-85"
          />
        ) : (
          <div className="text-center text-xs text-slate-400 px-4">
            <VideoOff className="h-6 w-6 mx-auto mb-1 text-slate-500" />
            Awaiting WebRTC stream
          </div>
        )}
        <audio ref={audioElRef} autoPlay />

        <div className="absolute top-2 left-2 flex items-center gap-1.5">
          <span className={`px-2 py-0.5 rounded-md text-[11px] font-bold shadow ${badgeClass}`}>
            {session.riskLevel} ({session.riskScore})
          </span>
          {(media?.cameraTrack || media?.screenTrack) && (
            <span className="px-1.5 py-0.5 rounded bg-black/60 text-[10px] font-semibold inline-flex items-center text-emerald-300">
              <Radio className="h-2.5 w-2.5 mr-1 animate-pulse" />
              {media?.screenTrack ? 'CAM + SCR' : 'LIVE'}
            </span>
          )}
        </div>

        <div className="absolute top-2 right-2 flex items-center gap-1">
          {media?.screenTrack && media?.cameraTrack && (
            <button
              onClick={() => setPreferScreen((v) => !v)}
              title={preferScreen ? 'Focus camera view' : 'Show screen share view'}
              className="p-1.5 rounded-lg bg-black/60 hover:bg-black/80 text-white"
            >
              {preferScreen ? <Video className="h-3.5 w-3.5 text-sky-300" /> : <Monitor className="h-3.5 w-3.5 text-emerald-300" />}
            </button>
          )}
          {media?.audioTrack && (
            <button
              onClick={() => setAudioListening((v) => !v)}
              title={audioListening ? 'Mute student audio' : 'Listen to student audio'}
              className="p-1.5 rounded-lg bg-black/60 hover:bg-black/80 text-white"
            >
              {audioListening ? <Volume2 className="h-3.5 w-3.5 text-emerald-300" /> : <VolumeX className="h-3.5 w-3.5" />}
            </button>
          )}
          <button
            onClick={onToggleExpand}
            title={expanded ? 'Shrink tile' : 'Focus tile'}
            className="p-1.5 rounded-lg bg-black/60 hover:bg-black/80 text-white"
          >
            {expanded ? <Minimize2 className="h-3.5 w-3.5" /> : <Maximize2 className="h-3.5 w-3.5" />}
          </button>
        </div>
      </div>

      <div className="p-3 bg-white text-gray-900 flex items-center justify-between gap-2 border-t border-gray-100">
        <div className="min-w-0">
          <p className="text-xs font-bold truncate">{session.studentName || session.studentUsername}</p>
          <p className="text-[11px] text-gray-500">
            {session.status} • {session.activeAlertCount} alerts • {session.tabSwitchCount} switches
          </p>
        </div>
        <button
          onClick={onInspect}
          className="px-2.5 py-1 bg-indigo-50 hover:bg-indigo-100 text-indigo-700 rounded-lg text-[11px] font-semibold shrink-0"
        >
          Inspect
        </button>
      </div>
    </div>
  );
};

const LiveWebRtcGrid: React.FC<LiveWebRtcGridProps> = ({
  examId,
  proctoringStatus,
  sessions,
  onInspectSession,
}) => {
  const [connected, setConnected] = useState(false);
  const [sfuError, setSfuError] = useState<string | null>(null);
  const [expandedSessionUid, setExpandedSessionUid] = useState<string | null>(null);
  const [remoteMedia, setRemoteMedia] = useState<Record<string, RemoteMediaEntry>>({});

  useEffect(() => {
    if (proctoringStatus !== 'LIVE') {
      setConnected(false);
      setRemoteMedia({});
      return;
    }

    let cancelled = false;
    let room: Room | null = null;

    const connectViewer = async () => {
      try {
        setSfuError(null);
        const tokenPayload = await apiService.getProctorViewerToken(examId);
        if (cancelled) return;
        const liveKitUrl: string | undefined = tokenPayload?.liveKitUrl;
        const token: string | undefined = tokenPayload?.token;
        if (!liveKitUrl || !token) {
          setSfuError('LiveKit SFU URL not configured on server.');
          return;
        }

        room = new Room({ adaptiveStream: true });
        const syncParticipantTracks = (participant: RemoteParticipant) => {
          let cameraTrack: RemoteTrack | null = null;
          let screenTrack: RemoteTrack | null = null;
          let audioTrack: RemoteTrack | null = null;
          participant.trackPublications.forEach((pub) => {
            if (!pub.track) return;
            if (pub.kind === Track.Kind.Video) {
              if (pub.source === Track.Source.ScreenShare) {
                screenTrack = pub.track as RemoteTrack;
              } else {
                cameraTrack = pub.track as RemoteTrack;
              }
            } else if (pub.kind === Track.Kind.Audio && pub.source !== Track.Source.ScreenShareAudio) {
              audioTrack = pub.track as RemoteTrack;
            }
          });
          setRemoteMedia((prev) => ({
            ...prev,
            [participant.identity]: {
              participantIdentity: participant.identity,
              cameraTrack,
              screenTrack,
              audioTrack,
            },
          }));
        };

        room.on(RoomEvent.TrackSubscribed, (_track, _pub, participant) => {
          syncParticipantTracks(participant);
        });
        room.on(RoomEvent.TrackUnsubscribed, (_track, _pub, participant) => {
          syncParticipantTracks(participant);
        });
        room.on(RoomEvent.ParticipantDisconnected, (participant) => {
          setRemoteMedia((prev) => {
            const next = { ...prev };
            delete next[participant.identity];
            return next;
          });
        });

        await room.connect(liveKitUrl, token);
        if (cancelled) {
          await room.disconnect();
          return;
        }
        room.remoteParticipants.forEach((p) => syncParticipantTracks(p));
        setConnected(true);
      } catch (err: unknown) {
        if (!cancelled) {
          const message =
            err instanceof Error ? err.message : 'Unable to connect to LiveKit WebRTC SFU (ensure LiveKit server is reachable)';
          setSfuError(message);
          setConnected(false);
        }
      }
    };

    void connectViewer();

    return () => {
      cancelled = true;
      try {
        void room?.disconnect();
      } catch {
        // Ignore cleanup errors
      }
    };
  }, [examId, proctoringStatus]);

  if (proctoringStatus !== 'LIVE') {
    return null;
  }

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-bold text-gray-800 flex items-center">
          <Video className="h-4 w-4 mr-2 text-indigo-600" />
          Live Continuous WebRTC Video Grid ({sessions.length} students)
        </h3>
        <span
          className={`text-xs font-semibold px-2.5 py-1 rounded-full border ${
            connected
              ? 'bg-emerald-50 text-emerald-700 border-emerald-200'
              : 'bg-amber-50 text-amber-800 border-amber-200'
          }`}
        >
          {connected ? 'SFU Connected (Live Video Ready)' : 'SFU Standby / Waiting for LiveKit'}
        </span>
      </div>

      {sfuError && (
        <div className="p-3 rounded-xl border border-amber-200 bg-amber-50 text-amber-900 text-xs flex items-center gap-2">
          <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" />
          <span>
            WebRTC SFU stream note: {sfuError}. Real-time STOMP risk scores, alerts, and snapshots remain active below.
          </span>
        </div>
      )}

      {sessions.length === 0 ? (
        <div className="p-6 rounded-xl border border-dashed border-gray-300 text-center text-xs text-gray-500">
          Waiting for students to check in to this live proctored exam.
        </div>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          {sessions.map((s) => {
            const identityKey = `student-${s.studentId}`;
            return (
              <ParticipantVideoTile
                key={s.sessionUid}
                session={s}
                media={remoteMedia[identityKey]}
                expanded={expandedSessionUid === s.sessionUid}
                onToggleExpand={() =>
                  setExpandedSessionUid((cur) => (cur === s.sessionUid ? null : s.sessionUid))
                }
                onInspect={() => onInspectSession(s)}
              />
            );
          })}
        </div>
      )}
    </div>
  );
};

export default LiveWebRtcGrid;
