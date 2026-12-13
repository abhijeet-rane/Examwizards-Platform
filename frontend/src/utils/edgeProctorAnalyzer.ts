/**
 * Client-side edge computer vision & VAD analyzer using pre-trained MediaPipe WASM models.
 * Enforces 3-of-5 temporal smoothing and fails gracefully so exam delivery is never blocked.
 */

export interface EdgeProctorEvent {
  module: 'computer_vision' | 'audio';
  eventType: 'face_not_visible' | 'multiple_persons' | 'looking_away' | 'prohibited_object_candidate';
  confidence: number;
  severity: 'low' | 'medium' | 'high';
  details?: Record<string, unknown>;
}

const DEFAULT_WASM_PATH = 'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision@0.10.21/wasm';
const FACE_LANDMARKER_MODEL =
  'https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task';
const OBJECT_DETECTOR_MODEL =
  'https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/float16/1/efficientdet_lite0.task';

const PROHIBITED_CATEGORIES = new Set(['cell phone', 'book', 'laptop', 'tv']);

export function captureVideoSnapshotDataUrl(
  videoEl: HTMLVideoElement | null,
  maxWidth = 640,
  quality = 0.82
): string | null {
  if (!videoEl || videoEl.readyState < 2 || !videoEl.videoWidth || !videoEl.videoHeight) {
    return null;
  }
  const scale = Math.min(1, maxWidth / videoEl.videoWidth);
  const w = Math.max(160, Math.round(videoEl.videoWidth * scale));
  const h = Math.max(120, Math.round(videoEl.videoHeight * scale));
  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;
  ctx.drawImage(videoEl, 0, 0, w, h);
  return canvas.toDataURL('image/jpeg', quality);
}

export class EdgeProctorAnalyzer {
  private faceLandmarker: {
    detectForVideo: (video: HTMLVideoElement, timestampMs: number) => {
      faceLandmarks?: Array<Array<{ x: number; y: number; z: number }>>;
      facialTransformationMatrixes?: Array<{ data: number[] }>;
    };
    close?: () => void;
  } | null = null;

  private objectDetector: {
    detectForVideo: (video: HTMLVideoElement, timestampMs: number) => {
      detections?: Array<{
        categories?: Array<{ categoryName?: string; score?: number }>;
      }>;
    };
    close?: () => void;
  } | null = null;

  private missingWindow: boolean[] = [];
  private multiFaceWindow: boolean[] = [];
  private lookAwayWindow: boolean[] = [];
  private objectWindow: boolean[] = [];

  private readonly lastEmittedAt = new Map<string, number>();
  private tickCount = 0;
  private initialized = false;
  private unavailableReason: string | null = null;

  async init(): Promise<{ ready: boolean; reason?: string }> {
    if (this.initialized) {
      return { ready: Boolean(this.faceLandmarker), reason: this.unavailableReason || undefined };
    }
    this.initialized = true;
    try {
      const visionPkg = await import('@mediapipe/tasks-vision');
      const vision = await visionPkg.FilesetResolver.forVisionTasks(DEFAULT_WASM_PATH);

      this.faceLandmarker = await visionPkg.FaceLandmarker.createFromOptions(vision, {
        baseOptions: {
          modelAssetPath: FACE_LANDMARKER_MODEL,
          delegate: 'GPU',
        },
        runningMode: 'VIDEO',
        numFaces: 3,
        outputFacialTransformationMatrixes: true,
      });

      this.objectDetector = await visionPkg.ObjectDetector.createFromOptions(vision, {
        baseOptions: {
          modelAssetPath: OBJECT_DETECTOR_MODEL,
          delegate: 'GPU',
        },
        runningMode: 'VIDEO',
        scoreThreshold: 0.55,
        maxResults: 5,
      });

      return { ready: true };
    } catch (err) {
      this.unavailableReason =
        err instanceof Error ? err.message : 'Browser AI WASM unavailable (fallback active)';
      console.warn('EdgeProctorAnalyzer fallback mode:', this.unavailableReason);
      return { ready: false, reason: this.unavailableReason };
    }
  }

  analyzeFrame(videoEl: HTMLVideoElement): EdgeProctorEvent[] {
    return this.analyzeFrameWithMeta(videoEl).events;
  }

  analyzeFrameWithMeta(videoEl: HTMLVideoElement): {
    events: EdgeProctorEvent[];
    faceCount: number;
    ready: boolean;
  } {
    if (!this.faceLandmarker || videoEl.readyState < 2 || videoEl.videoWidth === 0) {
      return { events: [], faceCount: 0, ready: false };
    }

    const nowMs = performance.now();
    const emitted: EdgeProctorEvent[] = [];
    let faceCount = 0;
    let ready = false;
    this.tickCount += 1;

    try {
      const faceResult = this.faceLandmarker.detectForVideo(videoEl, nowMs);
      faceCount = faceResult.faceLandmarks?.length || 0;
      ready = true;

      const isMissing = faceCount === 0;
      const isMulti = faceCount > 1;
      const isLookingAway = faceCount === 1 && this.isGazeOrHeadTurnedAway(faceResult, 0);

      if (this.pushAndCheck3of5(this.missingWindow, isMissing) && this.canEmit('face_not_visible', 15_000)) {
        emitted.push({
          module: 'computer_vision',
          eventType: 'face_not_visible',
          confidence: 0.9,
          severity: 'medium',
          details: { source: 'mediapipe_edge', faceCount: 0 },
        });
      }

      if (this.pushAndCheck3of5(this.multiFaceWindow, isMulti) && this.canEmit('multiple_persons', 15_000)) {
        emitted.push({
          module: 'computer_vision',
          eventType: 'multiple_persons',
          confidence: 0.92,
          severity: 'high',
          details: { source: 'mediapipe_edge', faceCount },
        });
      }

      if (this.pushAndCheck3of5(this.lookAwayWindow, isLookingAway) && this.canEmit('looking_away', 12_000)) {
        emitted.push({
          module: 'computer_vision',
          eventType: 'looking_away',
          confidence: 0.85,
          severity: 'low',
          details: { source: 'mediapipe_edge' },
        });
      }

      // Run ObjectDetector every 3rd tick (~2.4s) to keep client CPU light
      if (this.objectDetector && this.tickCount % 3 === 0) {
        const objRes = this.objectDetector.detectForVideo(videoEl, nowMs);
        let topMatch: { label: string; score: number } | null = null;
        for (const det of objRes.detections || []) {
          const cat = det.categories?.[0];
          const label = cat?.categoryName?.toLowerCase() || '';
          const score = cat?.score || 0;
          if (PROHIBITED_CATEGORIES.has(label) && score >= 0.58) {
            if (!topMatch || score > topMatch.score) {
              topMatch = { label, score };
            }
          }
        }
        if (
          this.pushAndCheck3of5(this.objectWindow, Boolean(topMatch), 2, 3) &&
          topMatch &&
          this.canEmit('prohibited_object_candidate', 20_000)
        ) {
          emitted.push({
            module: 'computer_vision',
            eventType: 'prohibited_object_candidate',
            confidence: Number(topMatch.score.toFixed(2)),
            severity: 'high',
            details: { source: 'mediapipe_edge', detectedClass: topMatch.label },
          });
        }
      }
    } catch {
      // Drop single frame errors silently
    }

    return { events: emitted, faceCount, ready };
  }

  private isGazeOrHeadTurnedAway(
    result: {
      faceLandmarks?: Array<Array<{ x: number; y: number; z: number }>>;
      facialTransformationMatrixes?: Array<{ data: number[] }>;
    },
    faceIndex: number
  ): boolean {
    const matrix = result.facialTransformationMatrixes?.[faceIndex]?.data;
    if (matrix && matrix.length >= 11) {
      // Rotation matrix entries: check approximate yaw (matrix[8]) and pitch (matrix[9])
      const yawApprox = Math.abs(Math.asin(Math.max(-1, Math.min(1, matrix[8]))));
      const pitchApprox = Math.abs(Math.asin(Math.max(-1, Math.min(1, matrix[9]))));
      // ~26 degrees yaw or ~22 degrees pitch threshold
      if (yawApprox > 0.45 || pitchApprox > 0.38) {
        return true;
      }
    }

    const lm = result.faceLandmarks?.[faceIndex];
    if (lm && lm.length > 473) {
      // Compare nose tip (1) horizontal position against eye outer corners (33 left, 263 right)
      const leftEyeX = lm[33].x;
      const rightEyeX = lm[263].x;
      const noseX = lm[1].x;
      const eyeSpan = Math.abs(rightEyeX - leftEyeX);
      if (eyeSpan > 0.01) {
        const noseRatio = (noseX - Math.min(leftEyeX, rightEyeX)) / eyeSpan;
        if (noseRatio < 0.25 || noseRatio > 0.75) {
          return true;
        }
      }
    }
    return false;
  }

  private pushAndCheck3of5(window: boolean[], flag: boolean, requiredHits = 3, maxLen = 5): boolean {
    window.push(flag);
    if (window.length > maxLen) {
      window.shift();
    }
    if (!flag) return false;
    const hits = window.filter(Boolean).length;
    return hits >= requiredHits;
  }

  private canEmit(key: string, cooldownMs: number): boolean {
    const now = Date.now();
    const prev = this.lastEmittedAt.get(key) || 0;
    if (now - prev < cooldownMs) {
      return false;
    }
    this.lastEmittedAt.set(key, now);
    return true;
  }

  dispose() {
    try {
      this.faceLandmarker?.close?.();
      this.objectDetector?.close?.();
    } catch {
      // Ignore cleanup errors
    }
    this.faceLandmarker = null;
    this.objectDetector = null;
  }
}
