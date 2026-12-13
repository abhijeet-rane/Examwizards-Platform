import React, { useEffect, useRef, useState } from 'react';
import { Camera, CheckCircle2, RefreshCw, ShieldCheck, AlertTriangle, VideoOff } from 'lucide-react';
import toast from 'react-hot-toast';
import { apiService } from '../../services/apiService';

interface FaceStatus {
  enrolled: boolean;
  modelName?: string;
  updatedAt?: string;
  vectorLength?: number;
}

const FaceEnrollmentCard: React.FC = () => {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const streamRef = useRef<MediaStream | null>(null);

  const [status, setStatus] = useState<FaceStatus | null>(null);
  const [loadingStatus, setLoadingStatus] = useState(true);
  const [cameraOpen, setCameraOpen] = useState(false);
  const [capturing, setCapturing] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const stopCamera = () => {
    if (streamRef.current) {
      streamRef.current.getTracks().forEach((t) => t.stop());
      streamRef.current = null;
    }
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    setCameraOpen(false);
  };

  const fetchStatus = async () => {
    try {
      setLoadingStatus(true);
      const data = await apiService.getFaceEnrollmentStatus();
      setStatus({
        enrolled: !!data?.enrolled,
        modelName: data?.modelName,
        updatedAt: data?.updatedAt,
        vectorLength: data?.vectorLength,
      });
    } catch {
      setStatus({ enrolled: false });
    } finally {
      setLoadingStatus(false);
    }
  };

  useEffect(() => {
    void fetchStatus();
    return () => {
      if (streamRef.current) {
        streamRef.current.getTracks().forEach((t) => t.stop());
        streamRef.current = null;
      }
    };
  }, []);

  const handleOpenCamera = async () => {
    setErrorMessage(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        video: { width: { ideal: 640 }, height: { ideal: 480 }, facingMode: 'user' },
        audio: false,
      });
      streamRef.current = stream;
      setCameraOpen(true);
      window.setTimeout(() => {
        if (videoRef.current) {
          videoRef.current.srcObject = stream;
          void videoRef.current.play().catch(() => undefined);
        }
      }, 60);
    } catch {
      setErrorMessage('Camera permission denied or webcam unavailable. Allow camera access and try again.');
    }
  };

  const handleCaptureAndEnroll = async () => {
    if (!videoRef.current) return;
    const video = videoRef.current;
    const vw = video.videoWidth || 640;
    const vh = video.videoHeight || 480;
    if (vw === 0 || vh === 0) {
      toast.error('Camera feed is still initializing');
      return;
    }

    const canvas = document.createElement('canvas');
    canvas.width = 640;
    canvas.height = Math.round((vh / vw) * 640) || 480;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(video, 0, 0, canvas.width, canvas.height);
    const dataUrl = canvas.toDataURL('image/jpeg', 0.88);

    setCapturing(true);
    setErrorMessage(null);
    try {
      const res = await apiService.captureFaceEnrollment(dataUrl);
      setStatus({
        enrolled: !!res?.enrolled,
        modelName: res?.modelName || 'buffalo_s',
        updatedAt: res?.updatedAt,
        vectorLength: res?.vectorLength || 512,
      });
      toast.success('Identity face reference enrolled securely!');
      stopCamera();
    } catch (err: unknown) {
      const apiErr = err as { response?: { data?: { error?: string } }; message?: string };
      const serverMsg = apiErr?.response?.data?.error || apiErr?.message || 'Could not extract face embedding';
      setErrorMessage(serverMsg);
      toast.error(serverMsg);
    } finally {
      setCapturing(false);
    }
  };

  return (
    <div className="bg-gradient-to-br from-white to-slate-50 rounded-lg p-5 shadow-lg border border-slate-200 space-y-4">
      <div className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 pb-4">
        <div>
          <h3 className="text-base font-bold text-slate-900 flex items-center gap-2">
            <ShieldCheck className="h-5 w-5 text-indigo-600" />
            Biometric Identity Verification (Pre-Trained ArcFace Reference)
          </h3>
          <p className="text-xs text-slate-600 mt-1">
            Only a numeric 512-dimension mathematical face embedding is stored for identity comparison during proctored exams; raw reference photos are not saved on disk.
          </p>
        </div>

        {loadingStatus ? (
          <span className="px-3 py-1 rounded-full text-xs font-semibold bg-slate-100 text-slate-600">
            Checking status...
          </span>
        ) : status?.enrolled ? (
          <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 text-emerald-800 border border-emerald-200">
            <CheckCircle2 className="h-3.5 w-3.5" />
            Enrolled ({status.modelName || 'buffalo_s'})
          </span>
        ) : (
          <span className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold bg-amber-100 text-amber-800 border border-amber-200">
            <AlertTriangle className="h-3.5 w-3.5" />
            Not Enrolled Yet
          </span>
        )}
      </div>

      {status?.enrolled && status.updatedAt && (
        <div className="text-xs text-slate-600 bg-emerald-50/60 border border-emerald-200 rounded-lg px-3 py-2">
          Last verified embedding update: <span className="font-semibold">{new Date(status.updatedAt).toLocaleString()}</span>
          {status.vectorLength ? ` (${status.vectorLength}-d normalized vector)` : ''}
        </div>
      )}

      {errorMessage && (
        <div className="text-xs text-amber-900 bg-amber-50 border border-amber-300 rounded-lg px-3 py-2.5 flex items-start gap-2">
          <AlertTriangle className="h-4 w-4 text-amber-600 shrink-0 mt-0.5" />
          <span>{errorMessage}</span>
        </div>
      )}

      <div className="grid grid-cols-1 md:grid-cols-2 gap-4 items-center">
        <div className="relative aspect-video rounded-xl overflow-hidden bg-slate-900 border border-slate-300 flex items-center justify-center">
          <video
            ref={videoRef}
            muted
            playsInline
            className={`w-full h-full object-cover transform scale-x-[-1] ${cameraOpen ? 'block' : 'hidden'}`}
          />
          {cameraOpen && (
            <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
              <div className="w-32 h-40 rounded-full border-2 border-dashed border-emerald-400/80 shadow-inner" />
            </div>
          )}
          {!cameraOpen && (
            <div className="text-center px-4 py-6 text-slate-400">
              <VideoOff className="h-8 w-8 mx-auto mb-2 opacity-75" />
              <p className="text-xs font-medium">Webcam preview is off until you open camera</p>
            </div>
          )}
        </div>

        <div className="space-y-3 text-xs text-slate-700">
          <ul className="space-y-1.5 list-disc pl-4 text-slate-600">
            <li>Sit in front of a evenly lit background with your full face centered.</li>
            <li>Remove sunglasses or anything obstructing your eyes and forehead.</li>
            <li>You can update your enrolled reference at any time before an exam.</li>
          </ul>

          <div className="flex flex-wrap gap-2 pt-2">
            {!cameraOpen ? (
              <button
                type="button"
                onClick={handleOpenCamera}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-indigo-600 text-white font-semibold hover:bg-indigo-700 transition-colors shadow-sm"
              >
                <Camera className="h-4 w-4" />
                {status?.enrolled ? 'Re-Enroll Reference Face' : 'Open Camera to Enroll'}
              </button>
            ) : (
              <>
                <button
                  type="button"
                  disabled={capturing}
                  onClick={handleCaptureAndEnroll}
                  className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-emerald-600 text-white font-semibold hover:bg-emerald-700 disabled:opacity-50 transition-colors shadow-sm"
                >
                  <RefreshCw className={`h-4 w-4 ${capturing ? 'animate-spin' : ''}`} />
                  {capturing ? 'Extracting Embedding...' : 'Capture & Verify Identity'}
                </button>
                <button
                  type="button"
                  disabled={capturing}
                  onClick={stopCamera}
                  className="px-4 py-2.5 rounded-lg border border-slate-300 text-slate-700 font-semibold hover:bg-slate-100 transition-colors"
                >
                  Close Camera
                </button>
              </>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default FaceEnrollmentCard;
