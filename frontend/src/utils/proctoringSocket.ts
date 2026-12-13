import { Client, IMessage, StompSubscription } from '@stomp/stompjs';

export interface ProctorExamRoomMessage {
  type: 'EXAM_STATUS_CHANGED' | 'SESSION_UPDATED' | 'ALERT_RECORDED' | 'PROCTOR_ACTION';
  examId: number;
  timestamp: string;
  proctoringStatus?: string;
  session?: Record<string, unknown>;
  events?: Array<Record<string, unknown>>;
  action?: Record<string, unknown>;
}

export interface StudentProctorCommand {
  command: 'AUTO_WARNING' | 'WARN' | 'PAUSE' | 'RESUME' | 'TERMINATE' | string;
  reason?: string;
  timestamp?: string;
  riskScore?: number;
  riskLevel?: string;
  sessionStatus?: string;
}

export function resolveProctoringWsUrl(): string {
  const explicit = import.meta.env.VITE_WS_PROCTORING_URL as string | undefined;
  if (explicit && explicit.trim()) {
    return explicit.trim();
  }

  const apiBase = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.trim();
  if (apiBase && /^https?:\/\//i.test(apiBase)) {
    const origin = apiBase.replace(/\/api\/?$/i, '');
    const wsOrigin = origin.replace(/^https:/i, 'wss:').replace(/^http:/i, 'ws:');
    return `${wsOrigin}/ws/proctoring`;
  }

  const wsProto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  return `${wsProto}//${window.location.host}/ws/proctoring`;
}

export function connectProctoringStomp(options: {
  destination: string;
  onMessage: (payload: unknown) => void;
  onConnect?: () => void;
  onDisconnect?: () => void;
  onError?: (err: string) => void;
}): () => void {
  const token = localStorage.getItem('token');
  if (!token) {
    options.onError?.('Missing authentication token');
    return () => undefined;
  }

  let subscription: StompSubscription | null = null;
  const client = new Client({
    brokerURL: resolveProctoringWsUrl(),
    connectHeaders: {
      Authorization: `Bearer ${token}`,
    },
    reconnectDelay: 5000,
    heartbeatIncoming: 15000,
    heartbeatOutgoing: 15000,
    onConnect: () => {
      subscription = client.subscribe(options.destination, (frame: IMessage) => {
        try {
          const parsed = JSON.parse(frame.body);
          options.onMessage(parsed);
        } catch {
          // Ignore malformed payloads
        }
      });
      options.onConnect?.();
    },
    onWebSocketClose: () => {
      options.onDisconnect?.();
    },
    onStompError: (frame) => {
      options.onError?.(frame.headers?.message || 'STOMP authorization error');
    },
  });

  try {
    client.activate();
  } catch (err) {
    options.onError?.(err instanceof Error ? err.message : 'Could not open WebSocket');
  }

  return () => {
    try {
      subscription?.unsubscribe();
      void client.deactivate();
    } catch {
      // Ignore cleanup errors
    }
  };
}
