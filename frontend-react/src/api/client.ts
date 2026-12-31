export interface AuthResponse {
  token: string;
  email: string;
  role: string;
}

export interface ScoreResponse {
  requestId: string;
  auditId: string;
  txnId: string;
  jobStatus: string;
  scoringMode: string;
  rulesVersion: string;
  modelVersion: string | null;
  ruleScore: number;
  mlProbability: number | null;
  finalRiskScore: number;
  decision: string;
  severity: string;
  evidence: string[];
  confidence: number;
  policy: string;
  requiresHumanReview: boolean;
  latencyMs: number;
}

export interface HealthResponse {
  status: string;
  api: string;
  postgres: string;
  redis: string;
  mlService: string;
}

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? "";

async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    ...(options.headers as Record<string, string> | undefined),
  };
  if (token) {
    headers["Authorization"] = `Bearer ${token}`;
  }

  const resp = await fetch(`${API_BASE}${path}`, { ...options, headers });
  const data = await resp.json().catch(() => ({}));
  if (!resp.ok) {
    const msg = (data as { message?: string }).message ?? `Request failed (${resp.status})`;
    throw new Error(msg);
  }
  return data as T;
}

export const api = {
  health: () => request<HealthResponse>("/health"),
  login: (email: string, password: string) =>
    request<AuthResponse>("/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    }),
  register: (email: string, password: string) =>
    request<{ userId: number; email: string; role: string }>("/v1/auth/register", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    }),
  ingestEvent: (payload: Record<string, unknown>, token: string) =>
    request<{ eventId: number; txnId: string; status: string; auditId: string }>("/v1/events", {
      method: "POST",
      body: JSON.stringify(payload),
    }, token),
  scoreTransaction: (payload: Record<string, unknown>, token: string) =>
    request<ScoreResponse>("/v1/score", {
      method: "POST",
      body: JSON.stringify(payload),
    }, token),
  getAlerts: (token: string, page = 0, size = 20) =>
    request<{ content: Array<Record<string, unknown>> }>(`/v1/alerts?page=${page}&size=${size}`, {}, token),
  submitFeedback: (predictionId: number, overrideAction: string, notes: string, token: string) =>
    request<{ feedbackId: number; auditId: string }>("/v1/feedback", {
      method: "POST",
      body: JSON.stringify({ predictionId, overrideAction, notes }),
    }, token),
  getTransactions: (token: string, page = 0, size = 20) =>
    request<{ content: Array<Record<string, unknown>> }>(`/v1/transactions?page=${page}&size=${size}`, {}, token),
  getMetricsSummary: (token: string) =>
    request<Record<string, unknown>>("/v1/metrics/summary", {}, token),
  getAdminConfig: (token: string) =>
    request<Array<Record<string, unknown>>>("/v1/admin/config", {}, token),
  updateAdminConfig: (key: string, value: Record<string, unknown>, token: string) =>
    request<Record<string, unknown>>(`/v1/admin/config/${encodeURIComponent(key)}`, {
      method: "PUT",
      body: JSON.stringify(value),
    }, token),
  getAuditEvents: (token: string, page = 0, size = 20) =>
    request<{ content: Array<Record<string, unknown>> }>(`/v1/admin/audit-events?page=${page}&size=${size}`, {}, token),
};
