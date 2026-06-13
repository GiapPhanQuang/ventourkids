/**
 * KTBMS IAM API Tester — app.js
 * Implements all UC-AUTH-01..07 workflow calls per IMP-001.
 */

// ── State ──────────────────────────────────────────────────────────────────

const state = {
  accessToken:  null,
  refreshToken: null,
  userId:       null,
  sessionId:    null,
  roles:        [],
};

const history = [];

// ── Panel navigation ────────────────────────────────────────────────────────

const PANEL_META = {
  register:            { label: 'Register Account · UC-AUTH-01',        wf: 'register' },
  login:               { label: 'Login · UC-AUTH-02',                   wf: 'login' },
  refresh:             { label: 'Refresh Token · UC-AUTH-02',           wf: 'login' },
  logout:              { label: 'Logout · UC-AUTH-02',                  wf: 'login' },
  viewProfile:         { label: 'View Profile · UC-AUTH-05',            wf: 'profile' },
  updateProfile:       { label: 'Update Profile · UC-AUTH-06',          wf: 'profile' },
  lockAccount:         { label: 'Lock Account · UC-AUTH-03',            wf: 'admin' },
  unlockAccount:       { label: 'Unlock Account · UC-AUTH-04',          wf: 'admin' },
  requestAnonymization:{ label: 'Request Anonymization · UC-AUTH-07',   wf: 'privacy' },
  approveAnonymization:{ label: 'Approve Request · UC-AUTH-07',         wf: 'privacy' },
  processAnonymization:{ label: 'Execute Anonymization · UC-AUTH-07',   wf: 'privacy' },
};

const WF_ORDER = ['register', 'login', 'profile', 'admin', 'privacy'];

document.querySelectorAll('.nav-item').forEach(btn => {
  btn.addEventListener('click', () => switchPanel(btn.dataset.panel));
});

function switchPanel(id) {
  document.querySelectorAll('.nav-item').forEach(b =>
    b.classList.toggle('active', b.dataset.panel === id));
  document.querySelectorAll('.panel').forEach(p =>
    p.classList.toggle('active', p.id === `panel-${id}`));
  const meta = PANEL_META[id] || {};
  document.getElementById('breadcrumb').textContent = meta.label || id;
  updateWorkflowBanner(meta.wf);
  clearResponse();
}

function updateWorkflowBanner(activeWf) {
  const idx = WF_ORDER.indexOf(activeWf);
  WF_ORDER.forEach((wf, i) => {
    const el = document.getElementById(`wf-${wf}`);
    if (!el) return;
    el.classList.remove('active', 'done');
    if (i < idx)      el.classList.add('done');
    else if (i === idx) el.classList.add('active');
  });
}

// ── Session helpers ─────────────────────────────────────────────────────────

function setSession(data) {
  state.accessToken  = data.accessToken  || state.accessToken;
  state.refreshToken = data.refreshToken || state.refreshToken;
  state.userId       = data.userId?.toString() || state.userId;
  state.sessionId    = data.sessionId?.toString() || state.sessionId;
  state.roles        = data.roles || state.roles;
  renderSession();
}

function clearSession() {
  Object.assign(state, { accessToken: null, refreshToken: null, userId: null, sessionId: null, roles: [] });
  renderSession();
}

function renderSession() {
  setText('s-userId', state.userId || '—');
  setText('s-roles',  state.roles.length ? state.roles.join(', ') : '—');
  setText('s-jwt',    state.accessToken ? state.accessToken.substring(0, 40) + '…' : '—');
}

function setText(id, val) {
  const el = document.getElementById(id);
  if (el) el.textContent = val;
}

// ── Request executor ────────────────────────────────────────────────────────

function baseUrl() {
  return (document.getElementById('baseUrl').value || 'http://localhost:8080').replace(/\/$/, '');
}

async function apiCall(method, path, body, opts = {}) {
  const url = baseUrl() + path;
  const headers = { 'Content-Type': 'application/json' };

  if (opts.auth && state.accessToken) {
    headers['Authorization'] = `Bearer ${state.accessToken}`;
  }

  showLoading(method, url);
  const t0 = Date.now();
  let res, data, rawText;

  try {
    res = await fetch(url, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
    });
    rawText = await res.text();
    try { data = JSON.parse(rawText); } catch { data = rawText; }
  } catch (e) {
    showNetworkError(method, url, e.message);
    addHistory(method, path, null, Date.now() - t0);
    return null;
  }

  const elapsed = Date.now() - t0;
  renderResponse(res, data, method, url, elapsed);
  addHistory(method, path, res.status, elapsed);
  return { status: res.status, data };
}

// ── Health check ────────────────────────────────────────────────────────────

async function pingHealth() {
  const el = document.getElementById('healthStatus');
  el.textContent = 'Checking…';
  el.className = 'health-status';
  try {
    const r = await fetch(baseUrl() + '/actuator/health');
    if (r.ok) {
      el.textContent = '✓ Server online';
      el.className = 'health-status health-ok';
    } else {
      el.textContent = `✗ ${r.status}`;
      el.className = 'health-status health-err';
    }
  } catch (e) {
    el.textContent = '✗ Cannot connect';
    el.className = 'health-status health-err';
  }
}

// ── UC-AUTH-01: Register ─────────────────────────────────────────────────────

async function doRegister() {
  const body = {
    email:          v('reg-email') || undefined,
    phone:          v('reg-phone') || undefined,
    password:       v('reg-password'),
    displayName:    v('reg-displayName'),
    requestedRole:  v('reg-role'),
    invitationToken:v('reg-invitation') || undefined,
  };
  const r = await apiCall('POST', '/api/v1/auth/register', body);
  if (r?.status === 201 && r.data) {
    setSession(r.data);
    // Auto-fill login form
    setVal('login-identifier', v('reg-email'));
    setVal('login-password',   v('reg-password'));
  }
}

// ── UC-AUTH-02: Login ───────────────────────────────────────────────────────

async function doLogin() {
  const body = {
    emailOrPhone: v('login-identifier'),
    password:     v('login-password'),
    deviceInfo:   v('login-device') || 'KTBMS IAM Tester',
  };
  const r = await apiCall('POST', '/api/v1/auth/login', body);
  if (r?.status === 200 && r.data) {
    setSession(r.data);
    // Auto-fill dependent forms
    if (r.data.refreshToken) setVal('refresh-token', r.data.refreshToken);
    if (r.data.userId) {
      setVal('lock-userId',   r.data.userId.toString());
      setVal('unlock-userId', r.data.userId.toString());
      setVal('anon-userId',   r.data.userId.toString());
    }
  }
}

// ── UC-AUTH-02: Refresh ─────────────────────────────────────────────────────

async function doRefresh() {
  const body = {
    refreshToken: v('refresh-token') || state.refreshToken,
    deviceInfo:   v('refresh-device') || 'KTBMS IAM Tester',
  };
  const r = await apiCall('POST', '/api/v1/auth/refresh', body);
  if (r?.status === 200 && r.data) {
    setSession(r.data);
    if (r.data.refreshToken) setVal('refresh-token', r.data.refreshToken);
  }
}

// ── UC-AUTH-02: Logout ──────────────────────────────────────────────────────

async function doLogout() {
  const sessionId = v('logout-sessionId') || state.sessionId;
  if (!sessionId) {
    alert('Nhập Session ID để logout. Session ID có trong response sau khi login (trường sessionId).');
    return;
  }
  await apiCall('POST', `/api/v1/auth/logout/${sessionId}`, {}, { auth: true });
}

// ── UC-AUTH-05: View Profile ────────────────────────────────────────────────

async function doViewProfile() {
  await apiCall('GET', '/api/v1/me/profile', null, { auth: true });
}

// ── UC-AUTH-06: Update Profile ──────────────────────────────────────────────

async function doUpdateProfile() {
  const body = {};
  if (v('upd-displayName')) body.displayName = v('upd-displayName');
  if (v('upd-email'))       body.email       = v('upd-email');
  if (v('upd-phone'))       body.phone       = v('upd-phone');

  if (!Object.keys(body).length) {
    alert('Nhập ít nhất 1 trường cần cập nhật.');
    return;
  }
  await apiCall('PATCH', '/api/v1/me/profile', body, { auth: true });
}

// ── UC-AUTH-03: Lock Account ────────────────────────────────────────────────

async function doLockAccount() {
  const targetUserId = v('lock-userId');
  if (!targetUserId) { alert('Nhập Target User ID.'); return; }
  const body = {
    targetUserId:  targetUserId,
    reason:        v('lock-reason') || 'Administrative action',
    correlationId: v('lock-correlation') || genCorId(),
  };
  await apiCall('POST', `/api/v1/admin/accounts/${targetUserId}/lock`, body, { auth: true });
}

// ── UC-AUTH-04: Unlock Account ──────────────────────────────────────────────

async function doUnlockAccount() {
  const targetUserId = v('unlock-userId');
  if (!targetUserId) { alert('Nhập Target User ID.'); return; }
  const body = {
    targetUserId:  targetUserId,
    reason:        v('unlock-reason') || 'Administrative action',
    correlationId: v('unlock-correlation') || genCorId(),
  };
  await apiCall('POST', `/api/v1/admin/accounts/${targetUserId}/unlock`, body, { auth: true });
}

// ── UC-AUTH-07: Request Anonymization ──────────────────────────────────────

async function doRequestAnonymization() {
  const targetUserId = v('anon-userId') || state.userId;
  if (!targetUserId) { alert('Nhập Target User ID.'); return; }
  const body = {
    targetUserId:  targetUserId,
    scope:         v('anon-scope'),
    reason:        v('anon-reason') || 'GDPR erasure request',
    correlationId: v('anon-correlation') || genCorId(),
  };
  const r = await apiCall('POST', '/api/v1/privacy/anonymization-requests', body, { auth: true });
  if (r?.data?.requestId) {
    setVal('approve-requestId', r.data.requestId.toString());
    setVal('process-requestId', r.data.requestId.toString());
  }
}

// ── UC-AUTH-07: Approve ─────────────────────────────────────────────────────

async function doApproveAnonymization() {
  const reqId = v('approve-requestId');
  if (!reqId) { alert('Nhập Request ID.'); return; }
  const corId = v('approve-correlation') || genCorId();
  await apiCall('POST', `/api/v1/privacy/anonymization-requests/${reqId}/approve?correlationId=${corId}`, {}, { auth: true });
}

// ── UC-AUTH-07: Process ─────────────────────────────────────────────────────

async function doProcessAnonymization() {
  const reqId = v('process-requestId');
  if (!reqId) { alert('Nhập Request ID.'); return; }
  const confirmed = confirm(
    '⚠️ CẢNH BÁO: Thao tác này sẽ XOÁ VĨNH VIỄN tất cả PII của user và KHÔNG THỂ HOÀN TÁC.\nBạn có chắc muốn tiếp tục?'
  );
  if (!confirmed) return;
  const corId = v('process-correlation') || genCorId();
  await apiCall('POST', `/api/v1/privacy/anonymization-requests/${reqId}/process?correlationId=${corId}`, {}, { auth: true });
}

// ── Response rendering ──────────────────────────────────────────────────────

function showLoading(method, url) {
  const meta = document.getElementById('responseMeta');
  meta.innerHTML = `<span class="spinner"></span><span class="method-label">${method}</span><span class="url-label">${url}</span>`;
  document.getElementById('responseBody').textContent = 'Sending request…';
  document.getElementById('responseBody').className = 'response-body';
}

function renderResponse(res, data, method, url, ms) {
  const meta = document.getElementById('responseMeta');
  const statusClass = res.status < 300 ? 'status-ok' : 'status-err';
  const pillClass   = res.status < 300 ? 'pill-2xx' : (res.status < 500 ? 'pill-4xx' : 'pill-5xx');
  meta.innerHTML = `
    <span class="pill ${pillClass}">${res.status} ${res.statusText}</span>
    <span class="timing">${ms}ms</span>
    <span class="method-label" style="margin-left:10px">${method}</span>
    <span class="url-label">${url}</span>`;

  const bodyEl = document.getElementById('responseBody');
  bodyEl.className = 'response-body';
  bodyEl.innerHTML = typeof data === 'object'
    ? syntaxHighlight(JSON.stringify(data, null, 2))
    : escHtml(String(data));
}

function showNetworkError(method, url, msg) {
  const meta = document.getElementById('responseMeta');
  meta.innerHTML = `<span class="pill pill-4xx">Network Error</span> <span class="method-label">${method}</span><span class="url-label">${url}</span>`;
  document.getElementById('responseBody').textContent = `❌ ${msg}\n\nDảm bảo Spring Boot đang chạy tại: ${baseUrl()}`;
}

function clearResponse() {
  document.getElementById('responseMeta').innerHTML = '';
  document.getElementById('responseBody').textContent = '← Gửi request để xem response ở đây...';
}

function syntaxHighlight(json) {
  return json
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/("(\\u[a-zA-Z0-9]{4}|\\[^u]|[^\\"])*"(\s*:)?|\b(true|false|null)\b|-?\d+(?:\.\d*)?(?:[eE][+\-]?\d+)?)/g,
    (match) => {
      let cls = 'json-num';
      if (/^"/.test(match)) {
        cls = /:$/.test(match) ? 'json-key' : 'json-string';
      } else if (/true|false/.test(match)) {
        cls = 'json-bool';
      } else if (/null/.test(match)) {
        cls = 'json-null';
      }
      return `<span class="${cls}">${match}</span>`;
    });
}

function escHtml(s) {
  return s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
}

// ── History ─────────────────────────────────────────────────────────────────

function addHistory(method, path, status, ms) {
  history.unshift({ method, path, status, ms, ts: new Date() });
  if (history.length > 50) history.pop();
  renderHistory();
}

function renderHistory() {
  const list = document.getElementById('historyList');
  if (!list) return;
  list.innerHTML = history.map((h, i) => {
    const pillC = !h.status ? 'pill-4xx' : h.status < 300 ? 'pill-2xx' : h.status < 500 ? 'pill-4xx' : 'pill-5xx';
    const methodC = { GET: '#3fb950', POST: '#58a6ff', PATCH: '#d29922', DELETE: '#f85149' }[h.method] || '#8b949e';
    return `<div class="history-item" onclick="restoreHistory(${i})">
      <div class="hi-top">
        <span class="hi-method" style="color:${methodC}">${h.method}</span>
        <span class="hi-path">${h.path}</span>
        <span class="hi-status">
          ${h.status ? `<span class="pill ${pillC}">${h.status}</span>` : '<span style="color:#8b949e;font-size:10px">ERR</span>'}
        </span>
      </div>
      <div class="hi-time">${h.ts.toLocaleTimeString('vi-VN')} · ${h.ms}ms</div>
    </div>`;
  }).join('');
}

function restoreHistory(i) {
  // Just show history without re-sending
  const h = history[i];
  const meta = document.getElementById('responseMeta');
  const pillC = !h.status ? 'pill-4xx' : h.status < 300 ? 'pill-2xx' : h.status < 500 ? 'pill-4xx' : 'pill-5xx';
  meta.innerHTML = h.status
    ? `<span class="pill ${pillC}">${h.status}</span> <span style="color:#8b949e;font-size:11px">${h.method} ${h.path} (from history)</span>`
    : `<span style="color:#f85149">Error</span>`;
}

function toggleHistory() {
  document.getElementById('historyDrawer').classList.toggle('open');
}

function clearHistory() {
  history.length = 0;
  renderHistory();
}

// ── Copy response ───────────────────────────────────────────────────────────

function copyResponse() {
  const text = document.getElementById('responseBody').textContent;
  navigator.clipboard.writeText(text).then(() => {
    const btn = document.querySelector('.copy-btn');
    const orig = btn.textContent;
    btn.textContent = '✓ Copied!';
    setTimeout(() => btn.textContent = orig, 1500);
  });
}

// ── Helpers ─────────────────────────────────────────────────────────────────

function v(id) {
  const el = document.getElementById(id);
  return el ? el.value.trim() : '';
}

function setVal(id, val) {
  const el = document.getElementById(id);
  if (el) el.value = val || '';
}

function genCorId() {
  return 'COR-' + Date.now().toString(36).toUpperCase();
}

// ── Init ────────────────────────────────────────────────────────────────────

(function init() {
  updateWorkflowBanner('register');
  // Auto-ping on load
  setTimeout(pingHealth, 500);
})();
