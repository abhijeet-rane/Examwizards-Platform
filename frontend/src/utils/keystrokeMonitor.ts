/**
 * Rule-based statistical keystroke dynamics analyzer (zero ML training).
 * Builds a student-specific hold duration and flight time baseline from initial keystrokes,
 * then checks rolling windows for sudden z-score deviations.
 */
export interface KeystrokeAnomalyPayload {
  zScoreHold: number;
  zScoreFlight: number;
  sampleCount: number;
}

const MODIFIER_KEYS = new Set([
  'Shift', 'Control', 'Alt', 'Meta', 'CapsLock', 'Tab', 'Escape', 'ArrowUp', 'ArrowDown', 'ArrowLeft', 'ArrowRight'
]);

export class KeystrokeMonitor {
  private readonly keyDownTimestamps = new Map<string, number>();
  private lastKeyDownTime: number | null = null;

  private readonly baselineHolds: number[] = [];
  private readonly baselineFlights: number[] = [];
  private baselineLocked = false;
  private meanHold = 0;
  private stdHold = 25;
  private meanFlight = 0;
  private stdFlight = 50;

  private readonly windowHolds: number[] = [];
  private readonly windowFlights: number[] = [];
  private consecutiveAnomalyWindows = 0;
  private lastAnomalyAt = 0;

  private readonly baselineSize: number;
  private readonly windowSize: number;
  private readonly onAnomaly: (payload: KeystrokeAnomalyPayload) => void;

  constructor(
    onAnomaly: (payload: KeystrokeAnomalyPayload) => void,
    baselineSize = 25,
    windowSize = 12
  ) {
    this.onAnomaly = onAnomaly;
    this.baselineSize = baselineSize;
    this.windowSize = windowSize;
  }

  handleKeyDown = (e: KeyboardEvent) => {
    if (e.repeat || MODIFIER_KEYS.has(e.key)) return;
    const now = performance.now();
    this.keyDownTimestamps.set(e.code || e.key, now);

    if (this.lastKeyDownTime !== null) {
      const flight = now - this.lastKeyDownTime;
      // Ignore long reading/thinking gaps > 2s so pauses do not skew baseline
      if (flight >= 10 && flight <= 2000) {
        this.recordFlight(flight);
      }
    }
    this.lastKeyDownTime = now;
  };

  handleKeyUp = (e: KeyboardEvent) => {
    if (MODIFIER_KEYS.has(e.key)) return;
    const key = e.code || e.key;
    const downTime = this.keyDownTimestamps.get(key);
    if (downTime === undefined) return;
    this.keyDownTimestamps.delete(key);

    const hold = performance.now() - downTime;
    if (hold >= 5 && hold <= 1000) {
      this.recordHold(hold);
    }
  };

  private recordHold(hold: number) {
    if (!this.baselineLocked) {
      this.baselineHolds.push(hold);
      this.tryLockBaseline();
      return;
    }
    this.windowHolds.push(hold);
    if (this.windowHolds.length > this.windowSize) {
      this.windowHolds.shift();
      this.evaluateWindow();
    }
  }

  private recordFlight(flight: number) {
    if (!this.baselineLocked) {
      this.baselineFlights.push(flight);
      this.tryLockBaseline();
      return;
    }
    this.windowFlights.push(flight);
    if (this.windowFlights.length > this.windowSize) {
      this.windowFlights.shift();
    }
  }

  private tryLockBaseline() {
    if (this.baselineHolds.length >= this.baselineSize && this.baselineFlights.length >= this.baselineSize - 5) {
      this.meanHold = mean(this.baselineHolds);
      this.stdHold = Math.max(25, stdDev(this.baselineHolds, this.meanHold));
      this.meanFlight = mean(this.baselineFlights);
      this.stdFlight = Math.max(50, stdDev(this.baselineFlights, this.meanFlight));
      this.baselineLocked = true;
    }
  }

  private evaluateWindow() {
    if (!this.baselineLocked || this.windowHolds.length < this.windowSize) return;
    const wHold = mean(this.windowHolds);
    const zHold = Math.abs((wHold - this.meanHold) / this.stdHold);

    const wFlight = this.windowFlights.length >= 6 ? mean(this.windowFlights) : this.meanFlight;
    const zFlight = Math.abs((wFlight - this.meanFlight) / this.stdFlight);

    if (zHold >= 3.2 || zFlight >= 3.2) {
      this.consecutiveAnomalyWindows += 1;
      const now = Date.now();
      if (this.consecutiveAnomalyWindows >= 2 && now - this.lastAnomalyAt > 45_000) {
        this.lastAnomalyAt = now;
        this.consecutiveAnomalyWindows = 0;
        this.onAnomaly({
          zScoreHold: Number(zHold.toFixed(2)),
          zScoreFlight: Number(zFlight.toFixed(2)),
          sampleCount: this.windowHolds.length,
        });
      }
    } else {
      this.consecutiveAnomalyWindows = Math.max(0, this.consecutiveAnomalyWindows - 1);
    }
  }
}

function mean(arr: number[]): number {
  if (!arr.length) return 0;
  return arr.reduce((a, b) => a + b, 0) / arr.length;
}

function stdDev(arr: number[], avg: number): number {
  if (arr.length < 2) return 0;
  const variance = arr.reduce((acc, val) => acc + (val - avg) ** 2, 0) / (arr.length - 1);
  return Math.sqrt(variance);
}
