import { FormEvent, useEffect, useState } from "react";
import { api, AuthResponse, HealthResponse, ScoreResponse } from "./api/client";

export function App() {
  const [auth, setAuth] = useState<AuthResponse | null>(null);
  const [isRegister, setIsRegister] = useState(false);
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [authError, setAuthError] = useState<string | null>(null);
  const [health, setHealth] = useState<HealthResponse | null>(null);

  const [tab, setTab] = useState<"score" | "alerts" | "history" | "metrics" | "admin">("score");
  const [txnId, setTxnId] = useState(() => `TXN-${Date.now()}`);
  const [channel, setChannel] = useState<"CARD" | "UPI">("UPI");
  const [amount, setAmount] = useState("16381.80");
  const [merchantCategory, setMerchantCategory] = useState("P2P_TRANSFER");
  const [hourOfDay, setHourOfDay] = useState("13");
  const [scoring, setScoring] = useState(false);
  const [scoreResult, setScoreResult] = useState<ScoreResponse | null>(null);
  const [scoreError, setScoreError] = useState<string | null>(null);

  const [alerts, setAlerts] = useState<Array<Record<string, unknown>>>([]);
  const [transactions, setTransactions] = useState<Array<Record<string, unknown>>>([]);
  const [metrics, setMetrics] = useState<Record<string, unknown> | null>(null);
  const [configs, setConfigs] = useState<Array<Record<string, unknown>>>([]);
  const [auditEvents, setAuditEvents] = useState<Array<Record<string, unknown>>>([]);
  const [configKey, setConfigKey] = useState("decision_thresholds");
  const [configJson, setConfigJson] = useState('{"flagMin": 35, "holdMin": 75}');
  const [adminMsg, setAdminMsg] = useState<string | null>(null);

  useEffect(() => {
    api.health().then(setHealth).catch(() => setHealth(null));
  }, []);

  async function handleAuth(e: FormEvent) {
    e.preventDefault();
    setAuthError(null);
    try {
      if (isRegister) {
        await api.register(email, password);
      }
      const res = await api.login(email, password);
      setAuth(res);
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : "Authentication failed");
    }
  }

  async function handleScore(e: FormEvent) {
    e.preventDefault();
    if (!auth) return;
    setScoring(true);
    setScoreError(null);
    setScoreResult(null);
    try {
      const res = await api.scoreTransaction(
        {
          txnId,
          channel,
          senderId: "USR0042",
          receiverId: channel === "UPI" ? "new_payee@upi" : "mrc_travel_01",
          amount: Number(amount),
          merchantCategory,
          hourOfDay: Number(hourOfDay),
          isNight: Number(hourOfDay) <= 5 ? 1 : 0,
          txnVelocity1h: 3,
          smallTxnCount10m: 0,
          avgAmount30d: 775.95,
          isNewPayee: 1,
          isNewDevice: 0,
          isRemoteApp: 0,
          isPrepaidCard: 0,
          locationMismatch: 0,
          sharedIpFlag: 0,
          oldBalance: channel === "UPI" ? 85456.61 : null,
          newBalance: channel === "UPI" ? 69074.81 : null,
          recentInboundCredit: 1,
        },
        auth.token
      );
      setScoreResult(res);
      setTxnId(`TXN-${Date.now()}`);
    } catch (err) {
      setScoreError(err instanceof Error ? err.message : "Scoring failed");
    } finally {
      setScoring(false);
    }
  }

  async function loadTabData(nextTab: "score" | "alerts" | "history" | "metrics" | "admin") {
    setTab(nextTab);
    if (!auth) return;
    if (nextTab === "alerts" && (auth.role === "REVIEWER" || auth.role === "ADMIN")) {
      const res = await api.getAlerts(auth.token);
      setAlerts(res.content ?? []);
    } else if (nextTab === "history") {
      const res = await api.getTransactions(auth.token);
      setTransactions(res.content ?? []);
    } else if (nextTab === "metrics" && (auth.role === "REVIEWER" || auth.role === "ADMIN")) {
      const res = await api.getMetricsSummary(auth.token);
      setMetrics(res);
    } else if (nextTab === "admin" && auth.role === "ADMIN") {
      const [cfgRes, audRes] = await Promise.all([
        api.getAdminConfig(auth.token),
        api.getAuditEvents(auth.token),
      ]);
      setConfigs(cfgRes);
      setAuditEvents(audRes.content ?? []);
    }
  }

  async function handleSaveConfig(e: FormEvent) {
    e.preventDefault();
    if (!auth) return;
    setAdminMsg(null);
    try {
      const parsed = JSON.parse(configJson) as Record<string, unknown>;
      await api.updateAdminConfig(configKey, parsed, auth.token);
      setConfigs(await api.getAdminConfig(auth.token));
      setAuditEvents((await api.getAuditEvents(auth.token)).content ?? []);
      setAdminMsg(`Updated ${configKey}`);
    } catch (err) {
      setAdminMsg(err instanceof Error ? err.message : "Failed to update config");
    }
  }

  return (
    <div className="container">
      <header className="header">
        <div>
          <h1>PROJECT 087 — Fraud Detection Engine</h1>
          <p className="subtitle">Real-Time Credit Card &amp; UPI Hybrid Risk Scoring</p>
        </div>
        <div className="health-pill">
          API: {health?.api ?? "—"} | PG: {health?.postgres ?? "—"} | Redis: {health?.redis ?? "—"} | ML: {health?.mlService ?? "—"}
        </div>
      </header>

      {!auth ? (
        <section className="card">
          <h2>{isRegister ? "Register (USER)" : "Sign In"}</h2>
          <form onSubmit={handleAuth} className="form">
            <label>
              Email
              <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </label>
            <label>
              Password
              <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required minLength={6} />
            </label>
            {authError && <div className="error">{authError}</div>}
            <button type="submit">{isRegister ? "Register & Sign In" : "Sign In"}</button>
          </form>
          <button className="link-btn" onClick={() => setIsRegister(!isRegister)}>
            {isRegister ? "Already have an account? Sign in" : "Need an account? Register"}
          </button>
        </section>
      ) : (
        <>
          <nav className="nav">
            <button onClick={() => loadTabData("score")} className={tab === "score" ? "active" : ""}>Score Payment</button>
            <button onClick={() => loadTabData("history")} className={tab === "history" ? "active" : ""}>History</button>
            {(auth.role === "REVIEWER" || auth.role === "ADMIN") && (
              <>
                <button onClick={() => loadTabData("alerts")} className={tab === "alerts" ? "active" : ""}>Alerts Queue</button>
                <button onClick={() => loadTabData("metrics")} className={tab === "metrics" ? "active" : ""}>Metrics</button>
              </>
            )}
            {auth.role === "ADMIN" && (
              <button onClick={() => loadTabData("admin")} className={tab === "admin" ? "active" : ""}>Admin Config &amp; Audit</button>
            )}
            <span className="user-badge">{auth.email} ({auth.role})</span>
            <button onClick={() => setAuth(null)}>Sign Out</button>
          </nav>

          {tab === "score" && (
            <section className="card">
              <h2>Submit &amp; Score Transaction (<code>POST /v1/score</code>)</h2>
              <form onSubmit={handleScore} className="form grid">
                <label>Transaction ID<input value={txnId} onChange={(e) => setTxnId(e.target.value)} required /></label>
                <label>
                  Channel
                  <select value={channel} onChange={(e) => setChannel(e.target.value as "CARD" | "UPI")}>
                    <option value="UPI">UPI</option>
                    <option value="CARD">CARD</option>
                  </select>
                </label>
                <label>Amount (INR)<input type="number" step="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} required /></label>
                <label>Category<input value={merchantCategory} onChange={(e) => setMerchantCategory(e.target.value)} required /></label>
                <label>Hour (0–23)<input type="number" min={0} max={23} value={hourOfDay} onChange={(e) => setHourOfDay(e.target.value)} required /></label>
                <button type="submit" disabled={scoring}>{scoring ? "Scoring..." : "Score Payment"}</button>
              </form>
              {scoreError && <div className="error">{scoreError}</div>}
              {scoreResult && (
                <div className="result">
                  {scoreResult.scoringMode === "RULES_ONLY_FALLBACK" && (
                    <div className="warning">ML service unavailable — scored in RULES_ONLY_FALLBACK mode.</div>
                  )}
                  <p><strong>Decision:</strong> {scoreResult.decision} | <strong>Severity:</strong> {scoreResult.severity} | <strong>Policy:</strong> {scoreResult.policy}</p>
                  <p><strong>Risk Score:</strong> {scoreResult.finalRiskScore} (Rules: {scoreResult.ruleScore}, ML Prob: {scoreResult.mlProbability ?? "N/A"}, Confidence: {scoreResult.confidence})</p>
                  <p><strong>Audit ID:</strong> {scoreResult.auditId} | <strong>Latency:</strong> {scoreResult.latencyMs} ms</p>
                  <ul>{scoreResult.evidence.map((ev, i) => <li key={i}>{ev}</li>)}</ul>
                </div>
              )}
            </section>
          )}

          {tab === "alerts" && (
            <section className="card">
              <h2>Alerts Queue (<code>GET /v1/alerts</code>)</h2>
              {alerts.length === 0 ? <p>No flagged or held alerts.</p> : (
                <pre>{JSON.stringify(alerts, null, 2)}</pre>
              )}
            </section>
          )}

          {tab === "history" && (
            <section className="card">
              <h2>Transaction History (<code>GET /v1/transactions</code>)</h2>
              {transactions.length === 0 ? <p>No transactions found.</p> : (
                <pre>{JSON.stringify(transactions, null, 2)}</pre>
              )}
            </section>
          )}

          {tab === "metrics" && (
            <section className="card">
              <h2>Metrics Summary (<code>GET /v1/metrics/summary</code>)</h2>
              <pre>{JSON.stringify(metrics, null, 2)}</pre>
            </section>
          )}

          {tab === "admin" && auth.role === "ADMIN" && (
            <section className="card">
              <h2>Admin Config &amp; Audit Log</h2>
              <form onSubmit={handleSaveConfig} className="form">
                <label>
                  Config Key
                  <select value={configKey} onChange={(e) => setConfigKey(e.target.value)}>
                    <option value="decision_thresholds">decision_thresholds</option>
                    <option value="rule_limits">rule_limits</option>
                    <option value="scoring_weights">scoring_weights</option>
                  </select>
                </label>
                <label>
                  Config JSON (<code>PUT /v1/admin/config/&#123;key&#125;</code>)
                  <input value={configJson} onChange={(e) => setConfigJson(e.target.value)} required />
                </label>
                <button type="submit">Save Config</button>
                {adminMsg && <p>{adminMsg}</p>}
              </form>
              <h3>Current System Config</h3>
              <pre>{JSON.stringify(configs, null, 2)}</pre>
              <h3>Audit Events (<code>GET /v1/admin/audit-events</code>)</h3>
              <pre>{JSON.stringify(auditEvents, null, 2)}</pre>
            </section>
          )}
        </>
      )}
    </div>
  );
}

export default App;
