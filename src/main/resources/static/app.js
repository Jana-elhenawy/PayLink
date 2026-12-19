/* PayLink App JS */
(() => {
  'use strict';

  // -------------------- Utilities --------------------
  const $ = (id) => document.getElementById(id);
  const $$ = (sel, root=document) => Array.from(root.querySelectorAll(sel));
  const fmtEGP = (n) => {
    if (n === null || n === undefined || n === '') return 'ÃƒÂ¢Ã¢â€šÂ¬”';
    const num = typeof n === 'number' ? n : Number(String(n).replace(/,/g,''));
    if (!Number.isFinite(num)) return String(n);
    return 'EGP ' + num.toLocaleString('en-EG', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
  };
  const fmtDate = (iso) => {
    if (!iso) return 'ÃƒÂ¢Ã¢â€šÂ¬”';
    const d = new Date(iso);
    if (isNaN(d.getTime())) return String(iso);
    return d.toLocaleString('en-GB', { year:'numeric', month:'short', day:'2-digit', hour:'2-digit', minute:'2-digit' });
  };
  const fmtDateShort = (iso) => {
    if (!iso) return 'ÃƒÂ¢Ã¢â€šÂ¬”';
    const d = new Date(iso);
    if (isNaN(d.getTime())) return String(iso);
    return d.toLocaleDateString('en-GB', { year:'numeric', month:'short', day:'2-digit' });
  };
  const escapeHtml = (s) => String(s ?? '').replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;').replace(/'/g,'&#39;');
  const uid = () => 'pl-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2,9);
  const debounce = (fn, ms=300) => { let t; return (...a) => { clearTimeout(t); t=setTimeout(()=>fn(...a), ms); }; };
  const sleep = (ms) => new Promise(r=>setTimeout(r,ms));

  function getApiErrorMessage(err, fallback='Something went wrong. Please try again.') {
    if (!err) return fallback;
    if (typeof err === 'string') return err;
    if (err.message && typeof err.message === 'string') {
      // try to parse JSON string from our fetch wrapper
      try { const p = JSON.parse(err.message); return p.message || p.code || fallback; } catch(e) {}
      return err.message;
    }
    return fallback;
  }

  // -------------------- State --------------------
  const STORAGE_KEY = 'paylink_session_v1';
  const PROFILES_KEY = 'paylink_profiles_v1';
  const RECENT_PAYMENTS_KEY = 'paylink_recent_payments_v1';
  const state = {
    session: null, // { userId, role, walletId, fullName, mobileNumber, verificationLevel }
    route: null,
    currentView: null,
    catalog: null,
    myPaymentsRecent: loadRecentPayments(),
    tx: { page: 0, size: 10, last: null },
    audit: { page: 0, size: 20, last: null, filters: {} },
    sup: { page: 0, size: 10, last: null, filters: {} },
    paymentFlow: resetPaymentFlow(),
  };

  function loadKnownProfiles() { try { return JSON.parse(localStorage.getItem(PROFILES_KEY) || '{}'); } catch(e){ return {}; } }
  function saveKnownProfile(p) {
    if (!p || !p.userId) return;
    const map = loadKnownProfiles();
    map[String(p.userId)] = {
      userId: p.userId,
      walletId: p.walletId ?? map[String(p.userId)]?.walletId ?? null,
      fullName: p.fullName ?? map[String(p.userId)]?.fullName ?? null,
      mobileNumber: p.mobileNumber ?? map[String(p.userId)]?.mobileNumber ?? null,
      verificationLevel: p.verificationLevel ?? map[String(p.userId)]?.verificationLevel ?? null,
    };
    localStorage.setItem(PROFILES_KEY, JSON.stringify(map));
  }
  function getKnownProfile(userId) { return loadKnownProfiles()[String(userId)] || {}; }

  function resetPaymentFlow() {
    return { step: 1, billerCode:'', serviceCode:'', service:null, biller:null, fields:{}, amount:'', inquiry:null, lastPayment:null, submitting:false };
  }
  function loadRecentPayments() { try { return JSON.parse(localStorage.getItem(RECENT_PAYMENTS_KEY) || '[]'); } catch(e){ return []; } }
  function saveRecentPayments() { localStorage.setItem(RECENT_PAYMENTS_KEY, JSON.stringify(state.myPaymentsRecent.slice(0,10))); }
  function addRecentPayment(p) {
    if (!p || !p.reference) return;
    state.myPaymentsRecent = [p, ...state.myPaymentsRecent.filter(x => x.reference !== p.reference)].slice(0,10);
    saveRecentPayments();
  }

  function loadSession() {
    try { const raw = localStorage.getItem(STORAGE_KEY); if (!raw) return null; return JSON.parse(raw); } catch(e) { return null; }
  }
  function saveSession(s) { state.session = s; if (s) localStorage.setItem(STORAGE_KEY, JSON.stringify(s)); else localStorage.removeItem(STORAGE_KEY); }
  function clearSession() { saveSession(null); state.catalog = null; }

  // -------------------- API --------------------
  async function api(path, { method='GET', body, headers={}, idempotencyKey, raw=false, auth=true } = {}) {
    const h = { ...headers };
    if (auth && state.session?.userId) h['X-Caller-Id'] = String(state.session.userId);
    if (body !== undefined) { h['Content-Type'] = 'application/json'; }
    if (idempotencyKey) h['Idempotency-Key'] = idempotencyKey;
    const res = await fetch(path, { method, headers: h, body: body !== undefined ? JSON.stringify(body) : undefined });
    const contentType = res.headers.get('content-type') || '';
    const isJson = contentType.includes('application/json');
    const payload = isJson ? await res.json().catch(()=>null) : await res.text().catch(()=>null);
    if (!res.ok) {
      const err = (payload && typeof payload === 'object') ? payload : { message: String(payload || res.statusText || 'Request failed') };
      err.status = res.status;
      err.statusText = res.statusText;
      throw err;
    }
    if (raw) return res;
    return payload;
  }

  // -------------------- Toasts / modal --------------------
  function showToast(message, type='info', title) {
    const container = $('toast-container');
    const t = document.createElement('div');
    t.className = `toast ${type}`;
    const icons = { success:'ÃƒÂ¢Ã…â€œ“', error:'!', warn:'!', info:'i' };
    t.innerHTML = `<div class="toast-icon">${icons[type] || 'i'}</div><div class="toast-body">${title?`<div class="toast-title">${escapeHtml(title)}</div>`:''}<div class="toast-msg">${escapeHtml(message)}</div></div><button class="toast-close" aria-label="Dismiss">ÃƒÆ’Ã¢â‚¬â€</button>`;
    t.querySelector('.toast-close').onclick = () => t.remove();
    container.appendChild(t);
    setTimeout(()=>{ t.style.opacity='0'; t.style.transition='opacity .2s'; setTimeout(()=>t.remove(),200); }, 4200);
  }

  function openModal({ title, bodyHtml, footerHtml='', onMount }) {
    $('modal-title').textContent = title;
    $('modal-body').innerHTML = bodyHtml;
    $('modal-footer').innerHTML = footerHtml;
    const overlay = $('modal-overlay');
    overlay.classList.add('open');
    overlay.setAttribute('aria-hidden','false');
    if (onMount) onMount();
  }
  function closeModal() {
    const overlay = $('modal-overlay');
    overlay.classList.remove('open');
    overlay.setAttribute('aria-hidden','true');
  }
  function confirmDialog({ title, message, confirmLabel='Confirm', danger=false }) {
    return new Promise((resolve) => {
      openModal({
        title,
        bodyHtml: `<p style="margin:0;color:#4b6178;line-height:1.7">${escapeHtml(message)}</p>`,
        footerHtml: `<button class="btn btn-secondary" id="modal-cancel">Cancel</button><button class="btn ${danger?'btn-danger':'btn-primary'}" id="modal-confirm">${escapeHtml(confirmLabel)}</button>`,
        onMount: () => {
          $('modal-cancel').onclick = () => { closeModal(); resolve(false); };
          $('modal-confirm').onclick = () => { closeModal(); resolve(true); };
        }
      });
    });
  }

  // -------------------- Role / nav --------------------
  const ROLE_LABELS = { CUSTOMER:'Customer', AGENT:'Agent', ADMIN:'Administrator', SUPPORT:'Support', FINANCE:'Finance' };
  function roleLabel(role){ return ROLE_LABELS[role] || role || 'User'; }
  function homeRouteForRole(role) {
    if (!role) return '#/';
    return '#/app/dashboard';
  }

  function navItemsForRole(role) {
    const commonProfile = { id:'profile', label:'Profile', icon:iconUser, view:'view-profile' };
    if (role === 'CUSTOMER') return [
      { id:'dashboard', label:'Dashboard', icon:iconHome, view:'view-customer-dashboard' },
      { id:'wallet', label:'My wallet', icon:iconWallet, view:'view-wallet' },
      { id:'topup', label:'Top up', icon:iconPlus, view:'view-topup' },
      { id:'pay-bill', label:'Pay a bill', icon:iconPay, view:'view-pay-bill' },
      { id:'catalog', label:'Biller catalog', icon:iconCatalog, view:'view-catalog' },
      { id:'payments', label:'My payments', icon:iconReceipt, view:'view-payments' },
      { id:'transactions', label:'Transactions', icon:iconList, view:'view-transactions' },
      commonProfile,
    ];
    if (role === 'AGENT') return [
      { id:'dashboard', label:'Dashboard', icon:iconHome, view:'view-customer-dashboard' },
      { id:'wallet', label:'My wallet', icon:iconWallet, view:'view-wallet' },
      { id:'topup', label:'Top up (card)', icon:iconPlus, view:'view-topup' },
      { id:'agent-cash-topup', label:'Cash top-up', icon:iconSwap, view:'view-agent-cash-topup' },
      { id:'pay-bill', label:'Pay a bill', icon:iconPay, view:'view-pay-bill' },
      { id:'catalog', label:'Biller catalog', icon:iconCatalog, view:'view-catalog' },
      { id:'payments', label:'My payments', icon:iconReceipt, view:'view-payments' },
      { id:'transactions', label:'Transactions', icon:iconList, view:'view-transactions' },
      commonProfile,
    ];
    if (role === 'ADMIN') return [
      { id:'dashboard', label:'Dashboard', icon:iconHome, view:'view-admin-dashboard' },
      { id:'admin-billers', label:'Billers', icon:iconCatalog, view:'view-admin-billers' },
      { id:'admin-audit', label:'Audit logs', icon:iconShield, view:'view-admin-audit' },
      { id:'admin-reconciliation', label:'Reconciliation', icon:iconRecon, view:'view-admin-reconciliation' },
    ];
    if (role === 'SUPPORT') return [
      { id:'dashboard', label:'Dashboard', icon:iconHome, view:'view-support-dashboard' },
      { id:'support-payments', label:'Payment lookup', icon:iconSearch, view:'view-support-payments' },
      { id:'support-accounts', label:'Account controls', icon:iconShield, view:'view-support-accounts' },
    ];
    if (role === 'FINANCE') return [
      { id:'dashboard', label:'Dashboard', icon:iconHome, view:'view-finance-dashboard' },
      { id:'admin-audit', label:'Audit logs', icon:iconShield, view:'view-admin-audit' },
    ];
    return [{ id:'dashboard', label:'Dashboard', icon:iconHome, view:'view-access-denied' }];
  }

  function iconWrap(svg){ return `<span class="nav-icon" aria-hidden="true">${svg}</span>`; }
  function iconHome(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M3 10.5L12 3l9 7.5V21a1 1 0 01-1 1h-5v-6H9v6H4a1 1 0 01-1-1V10.5z" stroke="currentColor" stroke-width="1.7"/></svg>'); }
  function iconWallet(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M3 7.5A2.5 2.5 0 015.5 5h13A2.5 2.5 0 0121 7.5v9a2.5 2.5 0 01-2.5 2.5h-13A2.5 2.5 0 013 16.5v-9z" stroke="currentColor" stroke-width="1.7"/><path d="M3 9h18" stroke="currentColor" stroke-width="1.7"/><circle cx="16.5" cy="14" r="1" fill="currentColor"/></svg>'); }
  function iconPlus(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconPay(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M7 17L17 7M8 7h9v9" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconCatalog(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M4 5h7v7H4V5zm9 0h7v7h-7V5zM4 14h7v5H4v-5zm9 0h7v5h-7v-5z" stroke="currentColor" stroke-width="1.7"/></svg>'); }
  function iconReceipt(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M7 3h10v18l-2-1.2L13 21l-2-1.2L9 21l-2-1.2V3z" stroke="currentColor" stroke-width="1.7"/><path d="M9 8h6M9 12h6" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconList(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M7 7h14M7 12h14M7 17h14M3 7h.01M3 12h.01M3 17h.01" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconUser(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M12 12a4 4 0 100-8 4 4 0 000 8zm-7 9a7 7 0 0114 0" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconShield(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M12 3l7 3v5c0 5-3.5 7.5-7 9-3.5-1.5-7-4-7-9V6l7-3z" stroke="currentColor" stroke-width="1.7"/></svg>'); }
  function iconRecon(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M4 7h11l-2.5-2.5M20 17H9l2.5 2.5M15 4.5L17.5 7 15 9.5M9 14.5L6.5 17 9 19.5" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconSearch(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><circle cx="11" cy="11" r="6.5" stroke="currentColor" stroke-width="1.7"/><path d="M16.5 16.5L21 21" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  function iconSwap(){ return iconWrap('<svg viewBox="0 0 24 24" fill="none"><path d="M7 7h13l-3-3m3 3l-3 3M17 17H4l3-3m-3 3l3 3" stroke="currentColor" stroke-width="1.7" stroke-linecap="round"/></svg>'); }
  // -------------------- Rendering helpers --------------------
  function statusBadge(status) {
    const s = String(status || '').toUpperCase();
    const map = {
      COMPLETED: ['badge-ok', 'Completed'],
      CONFIRMED: ['badge-ok', 'Confirmed'],
      APPROVED: ['badge-ok', 'Approved'],
      SUCCESS: ['badge-ok', 'Success'],
      ACTIVE: ['badge-ok', 'Active'],
      FAILED: ['badge-danger', 'Failed'],
      DECLINED: ['badge-danger', 'Declined'],
      REJECTED: ['badge-danger', 'Rejected'],
      REFUNDED: ['badge-danger', 'Refunded'],
      BLOCKED: ['badge-danger', 'Blocked'],
      DISABLED: ['badge-neutral', 'Disabled'],
      UNKNOWN: ['badge-warn', 'Unknown'],
      PENDING: ['badge-warn', 'Pending'],
      PROCESSING: ['badge-info', 'Processing'],
      ACCEPTED: ['badge-info', 'Accepted'],
      INITIATED: ['badge-info', 'Initiated'],
      SENT: ['badge-info', 'Sent'],
      SENT_TO_BILLER: ['badge-info', 'Sent to biller'],
    };
    const [cls, label] = map[s] || ['badge-neutral', humanize(s || 'ÃƒÂ¢Ã¢â€šÂ¬”')];
    return `<span class="badge ${cls}">${escapeHtml(label)}</span>`;
  }
  function humanize(s) {
    return String(s || '').toLowerCase().replace(/_/g,' ').replace(/\b\w/g, c=>c.toUpperCase());
  }
  function moneyCell(amount) {
    if (amount === null || amount === undefined || amount === '') return '<span class="muted">ÃƒÂ¢Ã¢â€šÂ¬”</span>';
    return `<span class="money">${escapeHtml(fmtEGP(amount))}</span>`;
  }
  function show(el, yes=true){ if(!el) return; el.style.display = yes ? '' : 'none'; }
  function hide(el){ show(el,false); }

  function setText(id, v){ const el=$(id); if(el) el.textContent = v; }
  function setHtml(id, v){ const el=$(id); if(el) el.innerHTML = v; }

  function setFormError(id, msg){ const el=$(id); if(!el) return; el.textContent = msg||''; el.classList.toggle('show', !!msg); }
  function clearFieldErrors(prefix){ $$(`[id^="err-${prefix}"]`).forEach(el=>{ el.textContent=''; el.classList.remove('show'); }); }

  function setLoading(btn, loading, loadingText='Working...') {
    if (!btn) return;
    if (loading) { btn.disabled = true; btn.dataset.original = btn.innerHTML; btn.innerHTML = `<span class="spinner"></span><span>${escapeHtml(loadingText)}</span>`; }
    else { btn.disabled = false; if (btn.dataset.original) btn.innerHTML = btn.dataset.original; }
  }

  function emptyRow(cols, msg) { return `<tr><td colspan="${cols}" class="empty-cell">${escapeHtml(msg)}</td></tr>`; }

  // -------------------- Auth / session --------------------
  async function loginWithUserId(userId) {
    const id = Number(userId);
    if (!Number.isFinite(id) || id <= 0) throw { message: 'Please enter a valid user ID.' };
    // Try to get balances; this validates identity and gives us wallet id + role (role is server-side)
    const res = await fetch('/api/wallets/me', { headers: { 'X-Caller-Id': String(id) } });
    const isJson = (res.headers.get('content-type')||'').includes('application/json');
    const payload = isJson ? await res.json().catch(()=>null) : await res.text().catch(()=>null);
    if (res.ok) {
      const known = getKnownProfile(id);
      const session = {
        userId: id,
        role: null,
        walletId: payload.walletId ?? known.walletId ?? null,
        fullName: known.fullName ?? null,
        mobileNumber: known.mobileNumber ?? null,
        verificationLevel: known.verificationLevel ?? null
      };
      saveSession(session);
      // Since /api/wallets/me succeeded (200), caller is either CUSTOMER or AGENT.
      const ag = await probePost('/api/agent/top-ups/cash', id, {});
      session.role = ag === 400 ? 'AGENT' : 'CUSTOMER';
      saveSession(session);
      return session;
    }
    // Not a wallet user or auth failed; try detect role by probing other endpoints
    if (res.status === 401) {
      const err = (payload && typeof payload === 'object') ? payload : { message: 'Invalid user ID.' };
      throw err;
    }
    if (res.status === 403) {
      // Authenticated but not allowed for wallet/me (e.g., ADMIN/SUPPORT/FINANCE)
      const session = { userId: id, role: null, walletId: null, fullName: null, mobileNumber:null, verificationLevel:null };
      saveSession(session);
      const role = await detectRole(id);
      session.role = role;
      saveSession(session);
      return session;
    }
    // 404 means wallet not found but caller may exist; still detect role
    if (res.status === 404) {
      const session = { userId: id, role: null, walletId: null, fullName: null, mobileNumber:null, verificationLevel:null };
      saveSession(session);
      const role = await detectRole(id);
      if (!role) throw (payload || { message: 'Account was not found for this user ID.' });
      session.role = role;
      saveSession(session);
      return session;
    }
    const err = (payload && typeof payload === 'object') ? payload : { message: 'Unable to sign in.' };
    err.status = res.status;
    throw err;
  }

  async function detectRole(userId) {
    // Safe probes only (no state-changing side effects).
    // SUPPORT: read-only support endpoint
    let r = await probe('/api/support/payments?page=0&size=1', userId);
    if (r === 200) return 'SUPPORT';

    // ADMIN vs FINANCE: both can read audit; only ADMIN can access admin biller catalog (GET we added) / reconciliation.
    const audit = await probe('/api/audit?page=0&size=1', userId);
    if (audit === 200) {
      const adminProbe = await probe('/api/v1/admin/billers', userId);
      if (adminProbe === 200) return 'ADMIN';
      return 'FINANCE';
    }

    // CUSTOMER / AGENT: wallet endpoint
    const w = await probe('/api/wallets/me', userId);
    if (w === 200) {
      // Distinguish AGENT vs CUSTOMER with a non-mutating auth probe:
      // POST with empty body passes role interceptor first; AGENT gets 400 validation, CUSTOMER gets 403.
      const ag = await probePost('/api/agent/top-ups/cash', userId, {});
      if (ag === 400) return 'AGENT';
      return 'CUSTOMER';
    }

    // Fallbacks
    if (audit === 403) {
      // might be a role without wallet/audit/support; try admin probe
      const adminProbe = await probe('/api/v1/admin/billers', userId);
      if (adminProbe === 200) return 'ADMIN';
    }
    return null;
  }
  async function probe(path, userId) {
    try { const res = await fetch(path, { headers: { 'X-Caller-Id': String(userId) } }); return res.status; } catch(e) { return 0; }
  }
  async function probePost(path, userId, body) {
    try { const res = await fetch(path, { method:'POST', headers: { 'X-Caller-Id': String(userId), 'Content-Type':'application/json' }, body: JSON.stringify(body) }); return res.status; } catch(e) { return 0; }
  }

  function logout() {
    clearSession();
    showToast('You have been signed out.', 'info');
    location.hash = '#/login';
    renderRoute();
  }

  function requireAuth() {
    if (!state.session || !state.session.userId || !state.session.role) { location.hash = '#/login'; return false; }
    return true;
  }
  // -------------------- Routing / shell --------------------
  function setShell(mode) { // 'public' | 'app'
    $('public-shell').style.display = mode === 'public' ? '' : 'none';
    $('app-shell').style.display = mode === 'app' ? '' : 'none';
  }

  function renderSidebar() {
    const role = state.session?.role;
    const items = navItemsForRole(role);
    const nav = $('sidebar-nav');
    nav.innerHTML = items.map(it => `
      <a class="nav-item" href="#/app/${escapeHtml(it.id)}" data-nav="${escapeHtml(it.id)}">
        ${it.icon()}
        <span>${escapeHtml(it.label)}</span>
      </a>`).join('');
    nav.querySelectorAll('[data-nav]').forEach(a => a.addEventListener('click', (e) => {
      e.preventDefault();
      const id = a.getAttribute('data-nav');
      const targetHash = `#/app/${id}`;
      if (location.hash === targetHash) navigateApp(id);
      else location.hash = targetHash;
    }));
    $('sidebar-role-label').textContent = roleLabel(role) + ' workspace';
    const name = state.session?.fullName || (role ? roleLabel(role) : 'User');
    $('sidebar-user-name').textContent = name;
    $('sidebar-user-role').textContent = role ? `${roleLabel(role)} Ãƒâ€š· ID ${state.session.userId}` : 'ÃƒÂ¢Ã¢â€šÂ¬”';
    $('sidebar-avatar').textContent = (name || 'U').trim().charAt(0).toUpperCase();
    $('session-pill-text').textContent = role ? `${roleLabel(role)} #${state.session.userId}` : 'Not signed in';
  }

  function setActiveNav(id) {
    $$('#sidebar-nav .nav-item').forEach(el => el.classList.toggle('active', el.getAttribute('data-nav') === id));
  }

  function showView(viewId, title, breadcrumb) {
    $$('.view').forEach(v => v.style.display = 'none');
    const el = $(viewId);
    if (el) el.style.display = '';
    $('topbar-title').textContent = title;
    $('topbar-breadcrumb').textContent = breadcrumb || 'PayLink';
  }


  function navigate(pageId) {
    location.hash = '#/app/' + pageId;
  }
  async function navigateApp(pageId) {
    if (!requireAuth()) return;
    const role = state.session.role;
    const items = navItemsForRole(role);
    let item = items.find(i => i.id === pageId);
    if (!item) {
      // default
      pageId = 'dashboard';
      item = items.find(i => i.id === 'dashboard') || items[0];
      if (location.hash !== '#/app/dashboard') {
        history.replaceState(null, '', '#/app/dashboard');
      }
    }
    setShell('app');
    renderSidebar();
    setActiveNav(item.id);
    showView(item.view, item.label, roleLabel(role));
    state.currentView = item.id;
    // load data
    try {
      await loadView(item.id, role);
    } catch (e) {
      console.error(e);
      const msg = e?.status === 403 ? 'You do not have permission to view this data.' : getApiErrorMessage(e, 'Could not load this page.');
      showToast(msg, 'error');
    }
  }

  async function loadView(id, role) {
    switch (id) {
      case 'dashboard':
        if (role === 'ADMIN') return loadAdminDashboard();
        if (role === 'SUPPORT') return; // static
        if (role === 'FINANCE') return;
        return loadCustomerDashboard();
      case 'wallet': return loadWalletPage();
      case 'topup': return loadTopupPage();
      case 'agent-cash-topup': return;
      case 'pay-bill': return loadPayBillPage();
      case 'catalog': return loadCatalogPage();
      case 'payments': return loadPaymentsPage();
      case 'transactions': return loadTransactionsPage();
      case 'profile': return loadProfilePage();
      case 'admin-billers': return loadAdminBillers();
      case 'admin-audit': return loadAuditPage();
      case 'admin-reconciliation': return;
      case 'support-payments': return;
      case 'support-accounts': return;
      default: return;
    }
  }

  function parseHash() {
    const h = (location.hash || '#/').replace(/^#/, '');
    return h;
  }
  function renderRoute() {
    const path = parseHash();
    const parts = path.split('/').filter(Boolean); // e.g. ['login'] or ['app','wallet']
    // public routes
    if (parts.length === 0 || parts[0] === 'home') {
      if (state.session?.role) { location.hash = '#/app/dashboard'; return; }
      setShell('public'); showPublicPage('home'); return;
    }
    if (parts[0] === 'login') {
      if (state.session?.role) { location.hash = '#/app/dashboard'; return; }
      setShell('public'); showPublicPage('login'); return;
    }
    if (parts[0] === 'register') {
      if (state.session?.role) { location.hash = '#/app/dashboard'; return; }
      setShell('public'); showPublicPage('register'); return;
    }
    if (parts[0] === 'app') {
      const page = parts[1] || 'dashboard';
      navigateApp(page);
      return;
    }
    // fallback
    location.hash = '#/';
  }

  function showPublicPage(name) {
    ['home','login','register'].forEach(p => { const el = $('page-' + p); if (el) el.style.display = (p===name)?'':'none'; });
    $$('.public-nav .nav-link').forEach(a => a.classList.toggle('active', a.getAttribute('data-route') === name));
    const mobile = $('mobile-nav'); if (mobile) mobile.classList.remove('open');
    window.scrollTo({top:0, behavior:'instant'});
  }
  // -------------------- Data loaders --------------------
  async function loadCustomerDashboard() {
    const bal = await api('/api/wallets/me');
    state.session.walletId = bal.walletId;
    saveSession(state.session);
    setText('cust-stat-available', fmtEGP(bal.availableBalance));
    setText('cust-stat-held', fmtEGP(bal.heldBalance));
    // recent transactions
    const tx = await api('/api/wallets/me/transactions?page=0&size=5');
    const items = tx.content || [];
    if (items.length > 0) {
      const last = items[0];
      setText('cust-stat-last', fmtEGP(last.amount));
      setText('cust-stat-last-note', `${humanize(last.entryType)} Ãƒâ€š· ${fmtDateShort(last.createdAt)}`);
    } else {
      setText('cust-stat-last', 'No activity yet');
      setText('cust-stat-last-note', 'Your transactions will appear here');
    }
    renderTxRows('cust-dash-tx-body', items, 4, true);
  }

  function renderTxRows(tbodyId, items, cols, compact=false) {
    const tb = $(tbodyId);
    if (!items || items.length === 0) { tb.innerHTML = emptyRow(cols, 'No transactions yet.'); return; }
    tb.innerHTML = items.map(e => {
      const amt = e.amount;
      const dir = String(e.direction||'').toUpperCase();
      const sign = dir === 'CREDIT' ? '+' : (dir === 'DEBIT' ? 'ÃƒÂ¢Ã‹â€ ’' : '');
      const amtClass = dir === 'CREDIT' ? 'amt-pos' : (dir === 'DEBIT' ? 'amt-neg' : '');
      const amountHtml = `<span class="${amtClass}">${sign ? sign+' ' : ''}${escapeHtml(fmtEGP(amt))}</span>`;
      if (compact) {
        return `<tr>
          <td>${escapeHtml(fmtDateShort(e.createdAt))}</td>
          <td>${escapeHtml(humanize(e.entryType))}</td>
          <td><span class="muted">${escapeHtml(e.note || e.paymentReference || 'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></td>
          <td class="right">${amountHtml}</td>
        </tr>`;
      }
      return `<tr>
        <td>${escapeHtml(fmtDate(e.createdAt))}</td>
        <td>${escapeHtml(humanize(e.entryType))}</td>
        <td>${dirBadge(dir)}</td>
        <td>${e.paymentReference ? `<span class="code-pill">${escapeHtml(e.paymentReference)}</span>` : '<span class="muted">ÃƒÂ¢Ã¢â€šÂ¬”</span>'}</td>
        <td><span class="muted">${escapeHtml(e.note || 'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></td>
        <td class="right">${amountHtml}</td>
      </tr>`;
    }).join('');
  }
  function dirBadge(dir) {
    const d = String(dir||'').toUpperCase();
    if (d==='CREDIT') return '<span class="badge badge-ok">Credit</span>';
    if (d==='DEBIT') return '<span class="badge badge-danger">Debit</span>';
    return `<span class="badge badge-neutral">${escapeHtml(humanize(d))}</span>`;
  }

  async function loadWalletPage() {
    const bal = await api('/api/wallets/me');
    state.session.walletId = bal.walletId;
    saveSession(state.session);
    setText('wallet-available', fmtEGP(bal.availableBalance));
    setText('wallet-held', fmtEGP(bal.heldBalance));
    setText('wallet-id', bal.walletId ?? 'ÃƒÂ¢Ã¢â€šÂ¬”');
    const tx = await api('/api/wallets/me/transactions?page=0&size=8');
    const items = tx.content || [];
    const tb = $('wallet-tx-body');
    if (!items.length) { tb.innerHTML = emptyRow(5,'No wallet activity yet.'); return; }
    tb.innerHTML = items.map(e => {
      const dir = String(e.direction||'').toUpperCase();
      const sign = dir === 'CREDIT' ? '+' : (dir === 'DEBIT' ? 'ÃƒÂ¢Ã‹â€ ’' : '');
      const amtClass = dir === 'CREDIT' ? 'amt-pos' : (dir === 'DEBIT' ? 'amt-neg' : '');
      return `<tr>
        <td>${escapeHtml(fmtDate(e.createdAt))}</td>
        <td>${escapeHtml(humanize(e.entryType))}</td>
        <td>${dirBadge(dir)}</td>
        <td>${e.paymentReference ? `<span class="code-pill">${escapeHtml(e.paymentReference)}</span>` : `<span class="muted">${escapeHtml(e.note||'ÃƒÂ¢Ã¢â€šÂ¬”')}</span>`}</td>
        <td class="right"><span class="${amtClass}">${sign?sign+' ':''}${escapeHtml(fmtEGP(e.amount))}</span></td>
      </tr>`;
    }).join('');
  }

  async function loadTopupPage() { /* form driven */ }

  async function loadTransactionsPage(page=state.tx.page) {
    state.tx.page = page;
    const data = await api(`/api/wallets/me/transactions?page=${page}&size=${state.tx.size}`);
    state.tx.last = data;
    const items = data.content || [];
    renderTxRowsFull('tx-body', items);
    const total = data.totalElements ?? items.length;
    const from = total === 0 ? 0 : (page * state.tx.size + 1);
    const to = page * state.tx.size + items.length;
    setText('tx-count-label', total === 0 ? 'No transactions' : `Showing ${from}ÃƒÂ¢Ã¢â€šÂ¬“${to} of ${total}`);
    setText('tx-page-label', `Page ${(data.number ?? page) + 1} of ${Math.max(data.totalPages||1,1)}`);
    $('tx-prev').disabled = !!data.first || page === 0;
    $('tx-next').disabled = !!data.last || (data.totalPages ? (page >= data.totalPages-1) : items.length < state.tx.size);
  }
  function renderTxRowsFull(tbodyId, items) {
    const tb = $(tbodyId);
    if (!items.length) { tb.innerHTML = emptyRow(6, 'No transactions found.'); return; }
    tb.innerHTML = items.map(e => {
      const dir = String(e.direction||'').toUpperCase();
      const sign = dir === 'CREDIT' ? '+' : (dir === 'DEBIT' ? 'ÃƒÂ¢Ã‹â€ ’' : '');
      const amtClass = dir === 'CREDIT' ? 'amt-pos' : (dir === 'DEBIT' ? 'amt-neg' : '');
      return `<tr>
        <td>${escapeHtml(fmtDate(e.createdAt))}</td>
        <td>${escapeHtml(humanize(e.entryType))}</td>
        <td>${dirBadge(dir)}</td>
        <td>${e.paymentReference ? `<span class="code-pill">${escapeHtml(e.paymentReference)}</span>` : '<span class="muted">ÃƒÂ¢Ã¢â€šÂ¬”</span>'}</td>
        <td><span class="muted">${escapeHtml(e.note || 'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></td>
        <td class="right"><span class="${amtClass}">${sign?sign+' ':''}${escapeHtml(fmtEGP(e.amount))}</span></td>
      </tr>`;
    }).join('');
  }

  async function loadProfilePage() {
    setText('prof-user-id', state.session?.userId ?? 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('prof-role', roleLabel(state.session?.role));
    setText('prof-wallet-id', state.session?.walletId ?? 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('prof-session-id', state.session?.userId ?? 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('prof-session-role', roleLabel(state.session?.role));
    // enrich from wallet balance if possible
    if (state.session?.role === 'CUSTOMER' || state.session?.role === 'AGENT') {
      try {
        const bal = await api('/api/wallets/me');
        state.session.walletId = bal.walletId;
        setText('prof-wallet-id', bal.walletId ?? 'ÃƒÂ¢Ã¢â€šÂ¬”');
      } catch(e) {}
    }
    // we don't have a /me endpoint; show what we know
    setText('prof-name', state.session?.fullName || 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('prof-mobile', state.session?.mobileNumber || 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('prof-verification', state.session?.verificationLevel || 'ÃƒÂ¢Ã¢â€šÂ¬”');
  }
  // -------------------- Catalog & payment flow --------------------
  async function fetchCatalog() {
    if (state.catalog) return state.catalog;
    const data = await api('/api/v1/billers');
    state.catalog = data || [];
    return state.catalog;
  }

  async function loadCatalogPage() {
    const grid = $('catalog-grid');
    grid.innerHTML = `<div class="empty-state"><div class="empty-icon">ÃƒÂ¢Ã¢â€šÂ¬¦</div><div class="empty-title">Loading catalog...</div></div>`;
    try {
      const data = await api('/api/v1/billers');
      state.catalog = data || [];
      renderCatalog();
    } catch (e) {
      grid.innerHTML = `<div class="empty-state"><div class="empty-icon">!</div><div class="empty-title">Couldn't load catalog</div><div class="empty-text">${escapeHtml(getApiErrorMessage(e))}</div></div>`;
    }
  }

  function renderCatalog() {
    const grid = $('catalog-grid');
    const q = ($('catalog-search').value || '').trim().toLowerCase();
    const cat = $('catalog-category').value;
    const all = state.catalog || [];
    // fill categories
    const cats = Array.from(new Set(all.map(b => b.billerType).filter(Boolean))).sort();
    const catSel = $('catalog-category');
    const prev = catSel.value;
    catSel.innerHTML = `<option value="">All categories</option>` + cats.map(c=>`<option value="${escapeHtml(c)}">${escapeHtml(humanize(c))}</option>`).join('');
    catSel.value = prev;

    const filtered = all.filter(b => {
      if (cat && b.billerType !== cat) return false;
      if (!q) return true;
      const hay = [b.billerCode, b.billerName, b.billerType, ...(b.services||[]).flatMap(s=>[s.serviceCode,s.serviceName,s.serviceCategory])].join(' ').toLowerCase();
      return hay.includes(q);
    });
    if (!filtered.length) {
      grid.innerHTML = `<div class="empty-state"><div class="empty-icon">ÃƒÂ¢Ã…â€™•</div><div class="empty-title">No billers found</div><div class="empty-text">Try a different search or category.</div></div>`;
      return;
    }
    grid.innerHTML = filtered.map(b => {
      const services = (b.services || []);
      return `<div class="catalog-card">
        <div class="catalog-card-header">
          <div>
            <h3 class="catalog-biller-name">${escapeHtml(b.billerName || b.billerCode)}</h3>
            <p class="catalog-biller-meta">${escapeHtml(b.billerCode)} Ãƒâ€š· ${escapeHtml(humanize(b.billerType || 'Service'))}</p>
          </div>
          <span class="badge badge-ok">Active</span>
        </div>
        <div class="catalog-services">
          ${services.length ? services.map(s => `
            <div class="service-row">
              <div>
                <div class="service-name">${escapeHtml(s.serviceName || s.serviceCode)}</div>
                <div class="service-meta">Code: ${escapeHtml(s.serviceCode)} Ãƒâ€š· ${escapeHtml(fmtEGP(s.minAmount))} ÃƒÂ¢Ã¢â€šÂ¬“ ${escapeHtml(fmtEGP(s.maxAmount))}</div>
                <div class="service-tags">
                  <span class="tag">${escapeHtml(humanize(s.serviceCategory || ''))}</span>
                  <span class="tag">${s.inquirySupported ? 'Inquiry available' : 'No inquiry'}</span>
                </div>
              </div>
              <button class="btn btn-secondary btn-small" data-pay-biller="${escapeHtml(b.billerCode)}" data-pay-service="${escapeHtml(s.serviceCode)}">Pay</button>
            </div>`).join('') : `<div class="muted small">No active services.</div>`}
        </div>
      </div>`;
    }).join('');
    grid.querySelectorAll('[data-pay-biller]').forEach(btn => btn.addEventListener('click', () => {
      const biller = btn.getAttribute('data-pay-biller');
      const service = btn.getAttribute('data-pay-service');
      startPaymentFor(biller, service);
    }));
  }

  function startPaymentFor(billerCode, serviceCode) {
    state.paymentFlow = resetPaymentFlow();
    state.paymentFlow.pendingBiller = billerCode;
    state.paymentFlow.pendingService = serviceCode;
    location.hash = '#/app/pay-bill';
  }

  async function loadPayBillPage() {
    const catalog = await fetchCatalog().catch(e => { showToast(getApiErrorMessage(e,'Could not load billers.'),'error'); return []; });
    const bSel = $('pay-biller');
    const pendingB = state.paymentFlow.pendingBiller || state.paymentFlow.billerCode || bSel.value;
    bSel.innerHTML = `<option value="">Select a biller...</option>` + catalog.map(b => `<option value="${escapeHtml(b.billerCode)}">${escapeHtml(b.billerName || b.billerCode)}</option>`).join('');
    if (pendingB) bSel.value = pendingB;
    onBillerChange();
    const pendingS = state.paymentFlow.pendingService || state.paymentFlow.serviceCode;
    if (pendingS) { $('pay-service').value = pendingS; onServiceChange(); }
    if (state.paymentFlow.pendingBiller && state.paymentFlow.pendingService) {
      state.paymentFlow.pendingBiller = null; state.paymentFlow.pendingService = null;
      setPayStep(2);
    } else {
      setPayStep(state.paymentFlow.step || 1);
    }
    updatePaySummary();
  }
  function onBillerChange() {
    const code = $('pay-biller').value;
    const biller = (state.catalog||[]).find(b => b.billerCode === code);
    const sSel = $('pay-service');
    sSel.innerHTML = `<option value="">${biller ? 'Select a service...' : 'Select a biller first'}</option>`;
    sSel.disabled = !biller;
    (biller?.services || []).forEach(s => {
      const opt = document.createElement('option');
      opt.value = s.serviceCode;
      opt.textContent = s.serviceName || s.serviceCode;
      sSel.appendChild(opt);
    });
    state.paymentFlow.billerCode = code;
    state.paymentFlow.biller = biller || null;
    state.paymentFlow.serviceCode = '';
    state.paymentFlow.service = null;
    state.paymentFlow.inquiry = null;
    renderServiceInfo();
    updatePaySummary();
  }
  function onServiceChange() {
    const code = $('pay-service').value;
    const biller = state.paymentFlow.biller;
    const service = (biller?.services || []).find(s => s.serviceCode === code) || null;
    state.paymentFlow.serviceCode = code;
    state.paymentFlow.service = service;
    state.paymentFlow.inquiry = null;
    renderServiceInfo();
    renderDynamicFields();
    updatePaySummary();
  }
  function renderServiceInfo() {
    const box = $('pay-service-info');
    const s = state.paymentFlow.service;
    if (!s) { box.style.display='none'; box.innerHTML=''; return; }
    box.style.display = '';
    box.innerHTML = `<div class="service-info-grid">
      <div class="service-info-item"><span>Service</span><strong>${escapeHtml(s.serviceName || s.serviceCode)}</strong></div>
      <div class="service-info-item"><span>Category</span><strong>${escapeHtml(humanize(s.serviceCategory||''))}</strong></div>
      <div class="service-info-item"><span>Amount range</span><strong>${escapeHtml(fmtEGP(s.minAmount))} ÃƒÂ¢Ã¢â€šÂ¬“ ${escapeHtml(fmtEGP(s.maxAmount))}</strong></div>
      <div class="service-info-item"><span>Bill inquiry</span><strong>${s.inquirySupported ? 'Available' : 'Not available for this service'}</strong></div>
    </div>`;
    $('pay-amount-hint').textContent = `Allowed range: ${fmtEGP(s.minAmount)} to ${fmtEGP(s.maxAmount)}.`;
  }
  function renderDynamicFields() {
    const wrap = $('pay-dynamic-fields');
    const s = state.paymentFlow.service;
    if (!s) { wrap.innerHTML = ''; return; }
    const fields = (s.requiredFields && s.requiredFields.length) ? s.requiredFields : ['accountIdentifier'];
    wrap.innerHTML = fields.map((f, idx) => {
      const id = 'pay-field-' + idx;
      const label = humanize(f);
      const val = state.paymentFlow.fields[f] || '';
      return `<div class="field">
        <label for="${id}">${escapeHtml(label)} <span class="req">*</span></label>
        <input id="${id}" data-field="${escapeHtml(f)}" type="text" placeholder="Enter ${escapeHtml(label.toLowerCase())}" value="${escapeHtml(val)}" required />
      </div>`;
    }).join('');
    wrap.querySelectorAll('[data-field]').forEach(inp => inp.addEventListener('input', () => {
      state.paymentFlow.fields[inp.getAttribute('data-field')] = inp.value;
      updatePaySummary();
    }));
  }
  function collectPayFields() {
    const s = state.paymentFlow.service;
    const fields = (s?.requiredFields && s.requiredFields.length) ? s.requiredFields : ['accountIdentifier'];
    let ok = true;
    const values = {};
    fields.forEach((f, idx) => {
      const inp = document.querySelector(`[data-field="${CSS.escape(f)}"]`);
      const v = (inp?.value || '').trim();
      values[f] = v;
      if (!v) ok = false;
    });
    // Use the first field as accountIdentifier for the backend (backend accepts one accountIdentifier)
    const accountIdentifier = values[fields[0]] || Object.values(values)[0] || '';
    return { ok, values, accountIdentifier, fields };
  }
  function updatePaySummary() {
    const b = state.paymentFlow.biller;
    const s = state.paymentFlow.service;
    const { accountIdentifier } = collectPayFields();
    const amount = parseAmount($('pay-amount').value);
    setText('sum-biller', b ? (b.billerName || b.billerCode) : 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('sum-service', s ? (s.serviceName || s.serviceCode) : 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('sum-account', accountIdentifier || 'ÃƒÂ¢Ã¢â€šÂ¬”');
    setText('sum-amount', amount != null ? fmtEGP(amount) : 'ÃƒÂ¢Ã¢â€šÂ¬”');
    const inq = state.paymentFlow.inquiry;
    if (inq) {
      setText('sum-amount', fmtEGP(inq.billAmount));
      setText('sum-fee', fmtEGP(inq.fee));
      setText('sum-total', fmtEGP(inq.totalAmount));
      $('pay-inquiry-note').innerHTML = `<span class="badge badge-ok">Fee confirmed</span> <span class="muted">Fee and total returned by the server.</span>`;
    } else {
      setText('sum-fee', 'Calculated on review');
      setText('sum-total', amount != null ? `${fmtEGP(amount)} + fee` : 'ÃƒÂ¢Ã¢â€šÂ¬”');
      $('pay-inquiry-note').innerHTML = s?.inquirySupported ? '<span class="muted">You can use ÃƒÂ¢Ã¢â€šÂ¬Ã…â€œCheck billÃƒÂ¢Ã¢â€šÂ¬ to fetch the amount and fee from the biller.</span>' : '<span class="muted">Fee will be calculated by the server when you continue.</span>';
    }
  }
  function parseAmount(v) {
    if (v === null || v === undefined || v === '') return null;
    const n = Number(v);
    if (!Number.isFinite(n)) return null;
    return n;
  }
  function setPayStep(n) {
    state.paymentFlow.step = n;
    [1,2,3,4].forEach(i => {
      const el = $('pay-step-'+i); if (el) el.style.display = i===n ? '' : 'none';
    });
    $$('#pay-stepper .stepper-step').forEach(el => {
      const s = Number(el.getAttribute('data-step'));
      el.classList.toggle('active', s === n);
      el.classList.toggle('done', s < n);
    });
    const titles = {
      1:['Select a biller and service','Pick who you want to pay.'],
      2:['Enter bill details','Provide the account details and amount.'],
      3:['Review and confirm','Check the details and total before paying.'],
      4:['Payment result','See the outcome of your payment.'],
    };
    const [t,sub] = titles[n] || titles[1];
    setText('pay-panel-title', t);
    setText('pay-panel-sub', sub);
  }
  function goPayStep(n) {
    if (n === 2) {
      const b = $('pay-biller').value;
      const s = $('pay-service').value;
      if (!b) { showToast('Please select a biller.', 'warn'); return; }
      if (!s) { showToast('Please select a service.', 'warn'); return; }
      onServiceChange();
    }
    if (n === 3) {
      const { ok, accountIdentifier } = collectPayFields();
      const amount = parseAmount($('pay-amount').value);
      const svc = state.paymentFlow.service;
      setFormError('err-pay-amount',''); setFormError('err-pay-fields','');
      if (!ok || !accountIdentifier) { setFormError('err-pay-fields','Please fill in all required fields.'); return; }
      if (amount == null || amount <= 0) { setFormError('err-pay-amount','Please enter a valid amount.'); return; }
      if (svc) {
        const min = Number(svc.minAmount); const max = Number(svc.maxAmount);
        if (Number.isFinite(min) && amount < min) { setFormError('err-pay-amount', `Amount must be at least ${fmtEGP(min)}.`); return; }
        if (Number.isFinite(max) && amount > max) { setFormError('err-pay-amount', `Amount must be no more than ${fmtEGP(max)}.`); return; }
      }
      state.paymentFlow.amount = amount;
      state.paymentFlow.accountIdentifier = accountIdentifier;
      buildReviewBlock();
    }
    setPayStep(n);
  }
  function buildReviewBlock() {
    const f = state.paymentFlow;
    const inq = f.inquiry;
    const amount = inq ? inq.billAmount : f.amount;
    const fee = inq ? inq.fee : null;
    const total = inq ? inq.totalAmount : null;
    $('pay-review-block').innerHTML = `
      <div class="review-row"><span>Biller</span><strong>${escapeHtml(f.biller?.billerName || f.billerCode)}</strong></div>
      <div class="review-row"><span>Service</span><strong>${escapeHtml(f.service?.serviceName || f.serviceCode)}</strong></div>
      <div class="review-row"><span>Account / reference</span><strong class="mono">${escapeHtml(f.accountIdentifier || 'ÃƒÂ¢Ã¢â€šÂ¬”')}</strong></div>
      <div class="review-row"><span>Bill amount</span><strong>${escapeHtml(fmtEGP(amount))}</strong></div>
      <div class="review-row"><span>Service fee</span><strong>${fee != null ? escapeHtml(fmtEGP(fee)) : '<span class="muted">Calculated by server</span>'}</strong></div>
      <div class="review-row total"><span>Total to pay</span><strong>${total != null ? escapeHtml(fmtEGP(total)) : '<span class="muted">Amount + fee</span>'}</strong></div>
    `;
  }

  async function doInquiry() {
    const { ok, accountIdentifier } = collectPayFields();
    const svc = state.paymentFlow.service;
    const billerCode = $('pay-biller').value;
    const serviceCode = $('pay-service').value;
    const amount = parseAmount($('pay-amount').value);
    setFormError('err-pay-fields',''); setFormError('err-pay-amount','');
    if (!billerCode || !serviceCode) { showToast('Select a biller and service first.', 'warn'); return; }
    if (!ok || !accountIdentifier) { setFormError('err-pay-fields','Please fill in all required fields.'); return; }
    if (!svc?.inquirySupported) { showToast('Inquiry is not available for this service.', 'warn'); return; }
    const btn = $('pay-inquire-btn');
    setLoading(btn, true, 'Checking...');
    try {
      const body = { billerCode, serviceCode, accountIdentifier };
      if (amount != null && amount > 0) body.amount = amount;
      const res = await api('/api/v1/payments/inquiries', { method:'POST', body });
      state.paymentFlow.inquiry = res;
      if (res.billAmount != null) $('pay-amount').value = Number(res.billAmount);
      updatePaySummary();
      showToast('Bill details fetched. Review the fee and total before paying.', 'success');
    } catch (e) {
      showToast(getApiErrorMessage(e, 'Could not check the bill.'), 'error');
    } finally { setLoading(btn, false); }
  }

  async function submitPayment() {
    const f = state.paymentFlow;
    const { accountIdentifier } = collectPayFields();
    const amount = parseAmount($('pay-amount').value);
    setFormError('err-pay-submit','');
    if (!f.billerCode || !f.serviceCode || !accountIdentifier || !amount) { setFormError('err-pay-submit','Missing payment details. Please go back and complete the form.'); return; }
    const btn = $('pay-confirm-btn');
    setLoading(btn, true, 'Processing...');
    try {
      // ensure we have wallet id
      if (!state.session.walletId) {
        const bal = await api('/api/wallets/me');
        state.session.walletId = bal.walletId; saveSession(state.session);
      }
      const body = {
        userId: Number(state.session.userId),
        walletId: Number(state.session.walletId),
        billerCode: f.billerCode,
        serviceCode: f.serviceCode,
        accountIdentifier,
        amount: amount
      };
      // Agent-initiated payments must include matching agentId.
      if (state.session.role === 'AGENT') {
        body.agentId = Number(state.session.userId);
        body.agentWalletId = Number(state.session.walletId);
      }
      const idem = uid();
      const res = await api('/api/v1/payments', { method:'POST', body, idempotencyKey: idem });
      f.lastPayment = res;
      addRecentPayment({
        reference: res.reference, id: res.id, billerCode: res.billerCode, serviceCode: res.serviceCode,
        status: res.status, totalAmount: res.totalAmount, createdAt: res.createdAt
      });
      renderPaymentResult(res);
      setPayStep(4);
      // refresh balances in background
      try { await loadWalletPage(); } catch(_) {}
      showToast(paymentOutcomeMessage(res.status).toast, paymentOutcomeMessage(res.status).type);
    } catch (e) {
      const msg = getApiErrorMessage(e, 'Payment could not be completed.');
      setFormError('err-pay-submit', msg);
      showToast(msg, 'error');
    } finally { setLoading(btn, false); }
  }

  function paymentOutcomeMessage(status) {
    const s = String(status||'').toUpperCase();
    if (s === 'COMPLETED' || s === 'SUCCESS' || s === 'CONFIRMED') return { type:'success', toast:'Payment completed successfully.', title:'Payment successful', icon:'ok', msg:'Your payment was confirmed. The amount and fee were deducted from your wallet.' };
    if (s === 'FAILED' || s === 'REFUSED' || s === 'REJECTED') return { type:'error', toast:'Payment was not completed.', title:'Payment failed', icon:'danger', msg:'The payment was not completed. If funds were held, the hold will be released according to the payment outcome.' };
    if (s === 'UNKNOWN') return { type:'warn', toast:'Payment outcome is unknown. Check status again.', title:'Payment outcome unknown', icon:'warn', msg:'The biller did not return a final confirmation. Do not pay again yet. The system keeps the hold until the outcome is resolved.' };
    if (s === 'ACCEPTED' || s === 'PENDING' || s === 'SENT_TO_BILLER') return { type:'warn', toast:'Payment is pending confirmation.', title:'Payment pending', icon:'warn', msg:'The payment was accepted for processing. Check the status for updates.' };
    return { type:'info', toast:`Payment status: ${s || 'updated'}.`, title:'Payment submitted', icon:'warn', msg:'Your payment was submitted. Check the status for the latest outcome.' };
  }

  function renderPaymentResult(res) {
    const m = paymentOutcomeMessage(res.status);
    const iconChar = m.icon === 'ok' ? 'ÃƒÂ¢Ã…â€œ“' : (m.icon === 'danger' ? '!' : 'ÃƒÂ¢Ã¢â€šÂ¬¦');
    $('pay-result-block').innerHTML = `
      <div class="result-card">
        <div class="result-status">
          <div class="result-icon ${escapeHtml(m.icon)}">${iconChar}</div>
          <div>
            <h3 class="result-title">${escapeHtml(m.title)}</h3>
            <p class="result-msg">${escapeHtml(m.msg)}</p>
          </div>
        </div>
        <div class="review-block">
          <div class="review-row"><span>Status</span><strong>${statusBadge(res.status)}</strong></div>
          <div class="review-row"><span>Reference</span><strong class="mono">${escapeHtml(res.reference || 'ÃƒÂ¢Ã¢â€šÂ¬”')}</strong></div>
          <div class="review-row"><span>Biller / service</span><strong>${escapeHtml(res.billerCode||'ÃƒÂ¢Ã¢â€šÂ¬”')} / ${escapeHtml(res.serviceCode||'ÃƒÂ¢Ã¢â€šÂ¬”')}</strong></div>
          <div class="review-row"><span>Account</span><strong class="mono">${escapeHtml(res.accountIdentifier||'ÃƒÂ¢Ã¢â€šÂ¬”')}</strong></div>
          <div class="review-row"><span>Bill amount</span><strong>${escapeHtml(fmtEGP(res.billAmount))}</strong></div>
          <div class="review-row"><span>Fee</span><strong>${escapeHtml(fmtEGP(res.fee))}</strong></div>
          <div class="review-row total"><span>Total</span><strong>${escapeHtml(fmtEGP(res.totalAmount))}</strong></div>
          ${res.reasonMessage ? `<div class="review-row"><span>Message</span><strong>${escapeHtml(res.reasonMessage)}</strong></div>` : ''}
        </div>
      </div>`;
    const viewBtn = $('pay-view-payment-btn');
    viewBtn.style.display = res.reference ? '' : 'none';
    viewBtn.onclick = () => { $('lookup-type').value='reference'; $('lookup-value').value = res.reference; location.hash = '#/app/payments'; setTimeout(()=>lookupPayment(), 100); };
  }
  // -------------------- Payments lookup --------------------
  async function loadPaymentsPage() {
    renderRecentPayments();
  }
  function renderRecentPayments() {
    const tb = $('recent-payments-body');
    const items = state.myPaymentsRecent || [];
    if (!items.length) { tb.innerHTML = emptyRow(5,'No payments looked up yet.'); return; }
    tb.innerHTML = items.map(p => `
      <tr>
        <td><span class="code-pill">${escapeHtml(p.reference || p.id)}</span></td>
        <td>${escapeHtml(p.billerCode || 'ÃƒÂ¢Ã¢â€šÂ¬”')}${p.serviceCode ? ` <span class="muted">/ ${escapeHtml(p.serviceCode)}</span>`:''}</td>
        <td>${statusBadge(p.status)}</td>
        <td class="right">${escapeHtml(fmtEGP(p.totalAmount))}</td>
        <td class="right"><button class="btn btn-ghost btn-small" data-open-payref="${escapeHtml(p.reference||'')}" data-open-payid="${escapeHtml(p.id||'')}">View</button></td>
      </tr>`).join('');
    tb.querySelectorAll('[data-open-payref]').forEach(btn => btn.addEventListener('click', () => {
      const ref = btn.getAttribute('data-open-payref');
      const id = btn.getAttribute('data-open-payid');
      $('lookup-type').value = ref ? 'reference' : 'id';
      $('lookup-value').value = ref || id;
      lookupPayment();
    }));
  }

  async function lookupPayment() {
    const type = $('lookup-type').value;
    const raw = ($('lookup-value').value || '').trim();
    setFormError('lookup-error','');
    if (!raw) { setFormError('lookup-error','Enter a payment reference or ID.'); return; }
    const btn = $('lookup-submit-btn');
    setLoading(btn, true, 'Looking up...');
    try {
      let url = type === 'id' ? `/api/v1/payments/${encodeURIComponent(raw)}` : `/api/v1/payments/reference/${encodeURIComponent(raw)}`;
      const p = await api(url);
      // also fetch status transitions if possible
      let status = null;
      try { status = await api(type === 'id' ? `/api/v1/payments/${encodeURIComponent(raw)}/status` : `/api/v1/payments/reference/${encodeURIComponent(raw)}/status`); } catch(e) { status = null; }
      renderPaymentDetail(p, status);
      addRecentPayment({ reference: p.reference, id: p.id, billerCode: p.billerCode, serviceCode: p.serviceCode, status: p.status, totalAmount: p.totalAmount, createdAt: p.createdAt });
      renderRecentPayments();
    } catch (e) {
      setFormError('lookup-error', getApiErrorMessage(e, 'Payment not found or access denied.'));
      $('payment-detail-panel').style.display = 'none';
    } finally { setLoading(btn, false); }
  }

  function renderPaymentDetail(p, status) {
    const panel = $('payment-detail-panel');
    panel.style.display = '';
    setText('payment-detail-sub', `Reference ${p.reference || 'ÃƒÂ¢Ã¢â€šÂ¬”'} Ãƒâ€š· ID ${p.id ?? 'ÃƒÂ¢Ã¢â€šÂ¬”'}`);
    const canRefund = (state.session?.role === 'SUPPORT' || state.session?.role === 'ADMIN') && String(p.status).toUpperCase() === 'FAILED';
    $('payment-detail-actions').innerHTML = canRefund ? `<button class="btn btn-danger btn-small" id="refund-payment-btn">Issue refund</button>` : '';
    if (canRefund) $('refund-payment-btn').onclick = () => refundPayment(p.id);

    const transitions = status?.transitions || [];
    $('payment-detail-body').innerHTML = `
      <div class="detail-grid" style="margin-bottom:18px">
        <div class="detail-item"><span class="detail-label">Status</span><span class="detail-value">${statusBadge(p.status)}</span></div>
        <div class="detail-item"><span class="detail-label">Reference</span><span class="detail-value mono">${escapeHtml(p.reference||'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></div>
        <div class="detail-item"><span class="detail-label">Biller</span><span class="detail-value">${escapeHtml(p.billerCode||'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></div>
        <div class="detail-item"><span class="detail-label">Service</span><span class="detail-value">${escapeHtml(p.serviceCode||'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></div>
        <div class="detail-item"><span class="detail-label">Account / reference</span><span class="detail-value mono">${escapeHtml(p.accountIdentifier||'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></div>
        <div class="detail-item"><span class="detail-label">Created</span><span class="detail-value">${escapeHtml(fmtDate(p.createdAt))}</span></div>
        <div class="detail-item"><span class="detail-label">Bill amount</span><span class="detail-value">${escapeHtml(fmtEGP(p.billAmount))}</span></div>
        <div class="detail-item"><span class="detail-label">Fee</span><span class="detail-value">${escapeHtml(fmtEGP(p.fee))}</span></div>
        <div class="detail-item"><span class="detail-label">Total</span><span class="detail-value"><strong>${escapeHtml(fmtEGP(p.totalAmount))}</strong></span></div>
        <div class="detail-item"><span class="detail-label">Reason</span><span class="detail-value">${escapeHtml(p.reasonMessage || p.reasonCode || 'ÃƒÂ¢Ã¢â€šÂ¬”')}</span></div>
      </div>
      ${transitions.length ? `
      <div style="margin-top:8px">
        <h4 style="margin:0 0 10px;font-size:14px;color:#17324a">Status history</h4>
        <div class="table-wrap"><table class="table" style="min-width:520px"><thead><tr><th>Time</th><th>From</th><th>To</th><th>Trigger</th></tr></thead>
        <tbody>${transitions.map(t=>`<tr><td>${escapeHtml(fmtDate(t.transitionedAt))}</td><td>${statusBadge(t.fromState||'ÃƒÂ¢Ã¢â€šÂ¬”')}</td><td>${statusBadge(t.toState||'ÃƒÂ¢Ã¢â€šÂ¬”')}</td><td class="muted">${escapeHtml(t.triggerEvent||t.reason||'ÃƒÂ¢Ã¢â€šÂ¬”')}</td></tr>`).join('')}</tbody></table></div>
      </div>` : ''}
      ${String(p.status).toUpperCase()==='UNKNOWN' ? `<div class="notice notice-warn" style="margin-top:16px;margin-bottom:0"><div class="notice-icon">!</div><div><strong>Outcome unknown.</strong> The biller did not return a final confirmation. Funds remain on hold until the outcome is resolved. Do not retry the same payment blindly.</div></div>` : ''}
    `;
  }

  async function refundPayment(paymentId) {
    const reason = await promptReason('Issue refund', 'Enter a reason for this refund. Refund is only allowed for FAILED payments and will release held funds.', 'Refund');
    if (reason === null) return;
    try {
      await api(`/api/v1/payments/${encodeURIComponent(paymentId)}/refund`, { method:'POST', body: { reason } });
      showToast('Refund processed successfully.', 'success');
      // refresh visible detail if lookup panel exists
      if ($('lookup-value') && $('lookup-type')) { $('lookup-type').value = 'id'; $('lookup-value').value = String(paymentId); lookupPayment(); }
    } catch (e) {
      showToast(getApiErrorMessage(e, 'Refund failed.'), 'error');
    }
  }
  function promptReason(title, message, confirmLabel) {
    return new Promise((resolve) => {
      openModal({
        title,
        bodyHtml: `<p style="margin:0 0 14px;color:#4b6178;line-height:1.7">${escapeHtml(message)}</p>
          <div class="field"><label for="modal-reason">Reason <span class="req">*</span></label><textarea id="modal-reason" class="textarea" rows="3" placeholder="Enter reason"></textarea><div class="field-error" id="err-modal-reason"></div></div>`,
        footerHtml: `<button class="btn btn-secondary" id="modal-cancel">Cancel</button><button class="btn btn-primary" id="modal-confirm">${escapeHtml(confirmLabel)}</button>`,
        onMount: () => {
          $('modal-cancel').onclick = () => { closeModal(); resolve(null); };
          $('modal-confirm').onclick = () => {
            const v = ($('modal-reason').value || '').trim();
            if (!v) { const err=$('err-modal-reason'); err.textContent='Reason is required.'; err.classList.add('show'); return; }
            closeModal(); resolve(v);
          };
        }
      });
    });
  }
  // -------------------- Admin --------------------
  async function loadAdminDashboard() {
    // load billers count
    try {
      const billers = await api('/api/v1/admin/billers');
      const all = billers || [];
      const active = all.filter(b => b.active !== false);
      const services = all.reduce((n,b)=> n + ((b.services||[]).length), 0);
      setText('admin-stat-billers', String(active.length));
      setText('admin-stat-services', String(services));
      $('admin-stat-services').textContent = String(services);
      const catText = $('admin-stat-catalog');
      if (catText) catText.textContent = `${active.length} active / ${all.length} total`;
      const n=$('admin-stat-billers-note'); if(n) n.textContent = `${all.length} total (including inactive)`;
      // dashboard billers table
      const tb = $('admin-dash-billers-body') || $('admin-recent-audit-body');
      if (tb) {
        if (!all.length) { tb.innerHTML = emptyRow(5,'No billers configured yet.'); }
        else {
          tb.innerHTML = all.slice(0,8).map(b => `
            <tr>
              <td><strong>${escapeHtml(b.billerName||b.billerCode)}</strong></td>
              <td><span class="code-pill">${escapeHtml(b.billerCode||'-')}</span></td>
              <td>${escapeHtml(humanize(b.billerType||'-'))}</td>
              <td>${escapeHtml(String((b.services||[]).length))}</td>
              <td class="right"><button class="btn btn-ghost btn-small" data-admin-biller="${escapeHtml(b.billerCode)}">Manage</button></td>
            </tr>`).join('');
          tb.querySelectorAll('[data-admin-biller]').forEach(btn => btn.addEventListener('click', () => openAdminBillerDetail(btn.getAttribute('data-admin-biller'))));
        }
      }
    } catch (e) {
      const tb = $('admin-dash-billers-body') || $('admin-recent-audit-body');
      if (tb) tb.innerHTML = emptyRow(5, getApiErrorMessage(e, 'Could not load biller summary.'));
    }
  }

  async function loadAdminBillers() {
    const tb = $('admin-billers-body');
    if (!tb) return;
    tb.innerHTML = `<tr><td colspan="7" class="empty-cell">Loading billers...</td></tr>`;
    try {
      const list = await api('/api/v1/admin/billers');
      const billers = list || [];
      if (!billers.length) { tb.innerHTML = emptyRow(7,'No billers yet. Add one to get started.'); return; }
      tb.innerHTML = billers.map(b => {
        const svcCount = (b.services||[]).length;
        const active = b.active !== false;
        return `<tr>
          <td><strong>${escapeHtml(b.billerName || b.billerCode)}</strong></td>
          <td><span class="code-pill">${escapeHtml(b.billerCode || '-')}</span></td>
          <td>${escapeHtml(humanize(b.billerType || '-'))}</td>
          <td><span class="code-pill">${escapeHtml(b.providerCode || '-')}</span></td>
          <td>${active ? '<span class="badge badge-ok">Active</span>' : '<span class="badge badge-neutral">Inactive</span>'}</td>
          <td>${escapeHtml(String(svcCount))}</td>
          <td class="right"><div class="row-actions">
            <button class="btn btn-ghost btn-small" data-toggle-biller="${escapeHtml(b.billerCode)}" data-active="${active ? 'true' : 'false'}">${active ? 'Deactivate' : 'Activate'}</button>
            <button class="btn btn-ghost btn-small" data-admin-biller="${escapeHtml(b.billerCode)}">Manage</button>
          </div></td>
        </tr>`;
      }).join('');
      tb.querySelectorAll('[data-admin-biller]').forEach(btn => btn.addEventListener('click', () => {
        openAdminBillerDetail(btn.getAttribute('data-admin-biller'));
      }));
      tb.querySelectorAll('[data-toggle-biller]').forEach(btn => btn.addEventListener('click', async () => {
        const code = btn.getAttribute('data-toggle-biller');
        const wasActive = btn.getAttribute('data-active') === 'true';
        const b = billers.find(x => x.billerCode === code);
        if (!b) return;
        setLoading(btn, true, 'Saving...');
        try {
          await api(`/api/v1/admin/billers/${encodeURIComponent(code)}`, {
            method: 'PUT',
            body: { billerName: b.billerName, billerType: b.billerType, providerCode: b.providerCode, active: !wasActive }
          });
          showToast(`Biller ${code} ${wasActive ? 'deactivated' : 'activated'}.`, 'success');
          state.catalog = null;
          await loadAdminBillers();
        } catch (err) {
          showToast(getApiErrorMessage(err, 'Could not update biller status.'), 'error');
        } finally { setLoading(btn, false); }
      }));
    } catch (e) {
      tb.innerHTML = emptyRow(7, getApiErrorMessage(e, 'Could not load billers.'));
    }
  }
  async function openAdminBillerDetail(billerCode) {
    $$('.view').forEach(v => v.style.display = 'none');
    $('view-admin-biller-detail').style.display = '';
    $('topbar-title').textContent = 'Biller details';
    $('topbar-breadcrumb').textContent = 'Administrator';
    setActiveNav('admin-billers');
    setText('admin-biller-detail-title', billerCode);
    setText('admin-biller-detail-sub', 'Loading biller details...');
    const body = $('admin-services-body') || $('admin-biller-detail-body');
    if (body) body.innerHTML = `<tr><td colspan="7" class="empty-cell">Loading...</td></tr>`;
    try {
      const b = await api(`/api/v1/admin/billers/${encodeURIComponent(billerCode)}`);
      setText('admin-biller-detail-title', b.billerName || b.billerCode);
      setText('admin-biller-detail-sub', `${b.billerCode} | ${b.billerType || ''} | Provider: ${b.providerCode || '-'} | ${b.active===false?'Inactive':'Active'}`);
      const services = b.services || [];
      if (body) {
        body.innerHTML = services.length ? services.map(s => `
              <tr>
                <td><strong>${escapeHtml(s.serviceName||'-')}</strong></td>
                <td><span class="code-pill">${escapeHtml(s.serviceCode||'-')}</span></td>
                <td>${escapeHtml(s.serviceCategory||'-')}</td>
                <td>${escapeHtml(fmtEGP(s.minAmount))} - ${escapeHtml(fmtEGP(s.maxAmount))}</td>
                <td>${s.inquirySupported ? '<span class="badge badge-ok">Yes</span>' : '<span class="badge badge-neutral">No</span>'}</td>
                <td>${s.active===false ? '<span class="badge badge-neutral">Inactive</span>' : '<span class="badge badge-ok">Active</span>'}</td>
                <td class="right"><button class="btn btn-ghost btn-small" data-edit-service="${escapeHtml(s.serviceCode)}">Edit</button></td>
              </tr>`).join('') : '<tr><td colspan="7" class="empty-cell">No services yet. Add one for this biller.</td></tr>';
        body.querySelectorAll('[data-edit-service]').forEach(btn => {
          btn.addEventListener('click', () => {
            const svc = services.find(x => x.serviceCode === btn.getAttribute('data-edit-service'));
            if (svc) openServiceModal(b.billerCode, svc);
          });
        });
      }
      const addSvc = $('admin-add-service-btn'); if (addSvc) addSvc.onclick = () => openServiceModal(b.billerCode, null);
      const editB = $('admin-edit-biller-btn') || $('admin-biller-edit-btn'); if (editB) editB.onclick = () => openBillerModal(b);
    } catch (e) {
      if (body) body.innerHTML = `<tr><td colspan="7" class="empty-cell">${escapeHtml(getApiErrorMessage(e,'Could not load biller details.'))}</td></tr>`;
    }
  }
  function openBillerModal(existing) {
    const isEdit = !!existing;
    openModal({
      title: isEdit ? 'Edit biller' : 'Add biller',
      bodyHtml: `
        <form id="biller-form" class="form" novalidate>
          <div class="field"><label for="bf-code">Biller code <span class="req">*</span></label><input id="bf-code" type="text" value="${escapeHtml(existing?.billerCode||'')}" ${isEdit?'disabled':''} placeholder="e.g. ELECTRICITY_CO" /><div class="field-hint">Uppercase identifier used by the system.</div></div>
          <div class="field"><label for="bf-name">Biller name <span class="req">*</span></label><input id="bf-name" type="text" value="${escapeHtml(existing?.billerName||'')}" placeholder="e.g. Cairo Electricity" /></div>
          <div class="field"><label for="bf-type">Biller type <span class="req">*</span></label><input id="bf-type" type="text" value="${escapeHtml(existing?.billerType||'')}" placeholder="e.g. ELECTRICITY" /></div>
          <div class="field"><label for="bf-provider">Provider code <span class="req">*</span></label><input id="bf-provider" type="text" value="${escapeHtml(existing?.providerCode||'')}" placeholder="e.g. ELECTRICITY_MOCK" /><div class="field-hint">Must match a configured provider (e.g. ELECTRICITY_MOCK, WATER_MOCK, TELECOM_MOCK).</div></div>
          <div class="field"><label for="bf-active">Status</label><select id="bf-active"><option value="true" ${existing?.active!==false?'selected':''}>Active</option><option value="false" ${existing?.active===false?'selected':''}>Inactive</option></select></div>
          <div class="form-error" id="bf-error"></div>
        </form>`,
      footerHtml: `<button class="btn btn-secondary" id="bf-cancel">Cancel</button><button class="btn btn-primary" id="bf-save">${isEdit?'Save changes':'Create biller'}</button>`,
      onMount: () => {
        $('bf-cancel').onclick = closeModal;
        $('bf-save').onclick = async () => {
          const body = {
            billerCode: ($('bf-code').value||'').trim().toUpperCase(),
            billerName: ($('bf-name').value||'').trim(),
            billerType: ($('bf-type').value||'').trim().toUpperCase(),
            providerCode: ($('bf-provider').value||'').trim().toUpperCase(),
            active: $('bf-active').value === 'true'
          };
          const err = $('bf-error');
          if (!body.billerCode || !body.billerName || !body.billerType || !body.providerCode) { err.textContent='All fields are required.'; err.classList.add('show'); return; }
          err.classList.remove('show');
          const btn = $('bf-save'); setLoading(btn,true,'Saving...');
          try {
            if (isEdit) {
              await api(`/api/v1/admin/billers/${encodeURIComponent(existing.billerCode)}`, { method:'PUT', body: { billerName: body.billerName, billerType: body.billerType, providerCode: body.providerCode, active: body.active } });
              showToast('Biller updated.', 'success');
              closeModal();
              openAdminBillerDetail(existing.billerCode);
            } else {
              await api('/api/v1/admin/billers', { method:'POST', body });
              showToast('Biller created.', 'success');
              closeModal();
              loadAdminBillers();
            }
          } catch (e) {
            err.textContent = getApiErrorMessage(e,'Could not save biller.'); err.classList.add('show');
          } finally { setLoading(btn,false); }
        };
      }
    });
  }

  function openServiceModal(billerCode, existing) {
    const isEdit = !!existing;
    openModal({
      title: isEdit ? 'Edit service' : 'Add service',
      bodyHtml: `
        <form id="sf-form" class="form" novalidate>
          <div class="field"><label for="sf-code">Service code <span class="req">*</span></label><input id="sf-code" type="text" value="${escapeHtml(existing?.serviceCode||'')}" ${isEdit?'disabled':''} placeholder="e.g. PREPAID_ELECTRICITY" /></div>
          <div class="field"><label for="sf-name">Service name <span class="req">*</span></label><input id="sf-name" type="text" value="${escapeHtml(existing?.serviceName||'')}" placeholder="e.g. Prepaid Electricity" /></div>
          <div class="field"><label for="sf-cat">Category <span class="req">*</span></label><input id="sf-cat" type="text" value="${escapeHtml(existing?.serviceCategory||'')}" placeholder="e.g. ELECTRICITY" /></div>
          <div class="field"><label for="sf-fields">Required fields (comma-separated) <span class="req">*</span></label><input id="sf-fields" type="text" value="${escapeHtml((existing?.requiredFields||[]).join(','))}" placeholder="meterNumber" /><div class="field-hint">Example: meterNumber or accountNumber. The first field is used as the account identifier for payment.</div></div>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px">
            <div class="field"><label for="sf-min">Minimum amount (EGP) <span class="req">*</span></label><input id="sf-min" type="number" min="0" step="0.01" value="${escapeHtml(existing?.minAmount ?? '')}" /></div>
            <div class="field"><label for="sf-max">Maximum amount (EGP) <span class="req">*</span></label><input id="sf-max" type="number" min="0" step="0.01" value="${escapeHtml(existing?.maxAmount ?? '')}" /></div>
          </div>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px">
            <div class="field"><label for="sf-inquiry">Inquiry supported</label><select id="sf-inquiry"><option value="true" ${existing?.inquirySupported!==false?'selected':''}>Yes</option><option value="false" ${existing?.inquirySupported===false?'selected':''}>No</option></select></div>
            <div class="field"><label for="sf-active">Status</label><select id="sf-active"><option value="true" ${existing?.active!==false?'selected':''}>Active</option><option value="false" ${existing?.active===false?'selected':''}>Inactive</option></select></div>
          </div>
          <div class="form-error" id="sf-error"></div>
        </form>`,
      footerHtml: `<button class="btn btn-secondary" id="sf-cancel">Cancel</button><button class="btn btn-primary" id="sf-save">${isEdit?'Save changes':'Create service'}</button>`,
      onMount: () => {
        $('sf-cancel').onclick = closeModal;
        $('sf-save').onclick = async () => {
          const reqFields = ($('sf-fields').value||'').split(',').map(s=>s.trim()).filter(Boolean);
          const body = {
            serviceCode: ($('sf-code').value||'').trim().toUpperCase(),
            serviceName: ($('sf-name').value||'').trim(),
            serviceCategory: ($('sf-cat').value||'').trim().toUpperCase(),
            requiredFields: reqFields,
            minAmount: Number($('sf-min').value),
            maxAmount: Number($('sf-max').value),
            inquirySupported: $('sf-inquiry').value === 'true',
            active: $('sf-active').value === 'true'
          };
          const err = $('sf-error');
          if (!body.serviceCode || !body.serviceName || !body.serviceCategory || !reqFields.length || !Number.isFinite(body.minAmount) || !Number.isFinite(body.maxAmount)) { err.textContent='Please fill all required fields with valid values.'; err.classList.add('show'); return; }
          if (body.minAmount > body.maxAmount) { err.textContent='Minimum amount cannot be greater than maximum amount.'; err.classList.add('show'); return; }
          err.classList.remove('show');
          const btn = $('sf-save'); setLoading(btn,true,'Saving...');
          try {
            if (isEdit) {
              await api(`/api/v1/admin/billers/${encodeURIComponent(billerCode)}/services/${encodeURIComponent(existing.serviceCode)}`, { method:'PUT', body: { serviceName: body.serviceName, serviceCategory: body.serviceCategory, requiredFields: body.requiredFields, minAmount: body.minAmount, maxAmount: body.maxAmount, inquirySupported: body.inquirySupported, active: body.active } });
              showToast('Service updated.', 'success');
            } else {
              await api(`/api/v1/admin/billers/${encodeURIComponent(billerCode)}/services`, { method:'POST', body });
              showToast('Service created.', 'success');
            }
            closeModal();
            openAdminBillerDetail(billerCode);
          } catch (e) {
            err.textContent = getApiErrorMessage(e,'Could not save service.'); err.classList.add('show');
          } finally { setLoading(btn,false); }
        };
      }
    });
  }
  // -------------------- Audit / Reconciliation / Support --------------------
  async function loadAuditPage(page=state.audit.page) {
    state.audit.page = page;
    const action = ($('audit-action')?.value || '').trim();
    const entityType = ($('audit-entity-type')?.value || '').trim();
    const entityId = ($('audit-entity-id')?.value || '').trim();
    const params = new URLSearchParams({ page: String(page), size: String(state.audit.size) });
    if (action) params.set('action', action);
    if (entityType) params.set('entityType', entityType);
    if (entityId) params.set('entityId', entityId);
    const tb = $('audit-body');
    tb.innerHTML = `<tr><td colspan="5" class="empty-cell">Loading audit logs...</td></tr>`;
    try {
      const data = await api('/api/audit?' + params.toString());
      const items = data.content || [];
      if (!items.length) { tb.innerHTML = emptyRow(5, 'No audit records found for the selected filters.'); }
      else {
        tb.innerHTML = items.map(a => `
          <tr>
            <td>${escapeHtml(fmtDate(a.occurredAt || a.createdAt))}</td>
            <td>${escapeHtml(a.actorName || a.actorType || '-')}${a.actorId!=null?` <span class="muted">#${escapeHtml(String(a.actorId))}</span>`:''}</td>
            <td><span class="code-pill">${escapeHtml(a.action || a.actionType || '-')}</span></td>
            <td>${escapeHtml(a.entityType || '-')}${a.entityId != null ? ` <span class="mono muted">#${escapeHtml(String(a.entityId))}</span>` : ''}</td>
            <td class="muted">${escapeHtml(a.reason || (a.afterValue ? `${a.beforeValue || '—'} → ${a.afterValue}` : '-'))}</td>
          </tr>`).join('');
      }
      const total = data.totalElements ?? items.length;
      const from = total === 0 ? 0 : (page * state.audit.size + 1);
      const to = page * state.audit.size + items.length;
      setText('audit-count-label', total === 0 ? 'No records' : `Showing ${from}–${to} of ${total}`);
      setText('audit-page-label', `Page ${(data.number ?? page) + 1} of ${Math.max(data.totalPages||1,1)}`);
      $('audit-prev').disabled = !!data.first || page === 0;
      $('audit-next').disabled = !!data.last || (data.totalPages ? (page >= data.totalPages-1) : items.length < state.audit.size);
    } catch (e) {
      tb.innerHTML = emptyRow(5, getApiErrorMessage(e, 'Could not load audit logs.'));
      if (e?.status === 403) showToast('Audit logs are available to ADMIN and FINANCE roles only.', 'warn');
    }
  }

  async function runReconciliation(e) {
    if (e && e.preventDefault) e.preventDefault();
    setFormError('recon-form-error','');
    const raw = ($('recon-json').value || '').trim();
    const btn = $('recon-submit-btn');
    if (!raw) { setFormError('recon-form-error','Please paste a settlement report JSON payload.'); return; }
    let body;
    try { body = JSON.parse(raw); } catch (err) { setFormError('recon-form-error','Invalid JSON. Please check the payload format.'); return; }
    if (!body || !body.billerCode || !body.settlementDate || !Array.isArray(body.items)) {
      setFormError('recon-form-error','JSON must include billerCode, settlementDate, and items[].');
      return;
    }
    setLoading(btn, true, 'Running...');
    try {
      const res = await api('/api/v1/reconciliations/run', { method:'POST', body });
      renderReconResult(res);
      showToast('Reconciliation completed.', 'success');
    } catch (err) {
      setFormError('recon-form-error', getApiErrorMessage(err, 'Reconciliation failed.'));
      showToast(getApiErrorMessage(err,'Reconciliation failed.'), 'error');
    } finally { setLoading(btn,false); }
  }
  function renderReconResult(res) {
    const box = $('recon-result');
    const discrepancies = res?.discrepancies || [];
    box.innerHTML = `
      <div class="detail-grid" style="margin-bottom:18px">
        <div class="detail-item"><span class="detail-label">Run ID</span><span class="detail-value mono">${escapeHtml(String(res.runId ?? '-'))}</span></div>
        <div class="detail-item"><span class="detail-label">Biller</span><span class="detail-value">${escapeHtml(res.billerCode || '-')}</span></div>
        <div class="detail-item"><span class="detail-label">Settlement date</span><span class="detail-value">${escapeHtml(String(res.settlementDate || '-'))}</span></div>
        <div class="detail-item"><span class="detail-label">Status</span><span class="detail-value">${statusBadge(res.status || '-')}</span></div>
        <div class="detail-item"><span class="detail-label">Biller items</span><span class="detail-value">${escapeHtml(String(res.billerItemCount ?? 0))}</span></div>
        <div class="detail-item"><span class="detail-label">PayLink payments</span><span class="detail-value">${escapeHtml(String(res.paylinkPaymentCount ?? 0))}</span></div>
        <div class="detail-item"><span class="detail-label">Matched</span><span class="detail-value"><span class="badge badge-ok">${escapeHtml(String(res.matchedCount ?? 0))}</span></span></div>
        <div class="detail-item"><span class="detail-label">Discrepancies</span><span class="detail-value">${(res.discrepancyCount||0) > 0 ? `<span class="badge badge-warn">${escapeHtml(String(res.discrepancyCount))}</span>` : '<span class="badge badge-ok">None</span>'}</span></div>
      </div>
      ${discrepancies.length ? `
        <h4 style="margin:0 0 10px;font-size:14px;color:#17324a">Discrepancies</h4>
        <div class="table-wrap"><table class="table" style="min-width:760px">
          <thead><tr><th>Reference</th><th>Type</th><th>Severity</th><th>Biller status</th><th>PayLink status</th><th class="right">Biller amount</th><th class="right">PayLink amount</th></tr></thead>
          <tbody>${discrepancies.map(d=>`<tr>
            <td class="mono">${escapeHtml(d.paymentReference||'-')}</td>
            <td>${escapeHtml(String(d.type||'-'))}</td>
            <td>${String(d.severity||'').toUpperCase()==='CRITICAL' ? '<span class="badge badge-danger">Critical</span>' : '<span class="badge badge-warn">Warning</span>'}</td>
            <td>${escapeHtml(d.billerStatus||'-')}</td>
            <td>${escapeHtml(d.paylinkStatus||'-')}</td>
            <td class="right">${escapeHtml(fmtEGP(d.billerAmount))}</td>
            <td class="right">${escapeHtml(fmtEGP(d.paylinkAmount))}</td>
          </tr>`).join('')}</tbody>
        </table></div>` : '<p class="muted" style="margin:0">No discrepancies reported.</p>'}
    `;
  }
  async function supportSearchPayments(pageOrEvent) {
    const page = typeof pageOrEvent === 'number' ? pageOrEvent : 0;
    state.sup.page = page;
    const ref = ($('sup-reference')?.value||'').trim();
    const status = ($('sup-status')?.value||'').trim();
    const userId = ($('sup-user-id')?.value||'').trim();
    const tb = $('sup-results-body');
    tb.innerHTML = `<tr><td colspan="7" class="empty-cell">Searching...</td></tr>`;
    setFormError('sup-search-error','');
    try {
      if (ref) {
        const p = await api(`/api/support/payments/${encodeURIComponent(ref)}`);
        const item = p.payment || p;
        renderSupportRows([item]);
        setText('sup-results-label', '1 result');
        setText('sup-page-label', 'Page 1 of 1');
        $('sup-prev').disabled = true;
        $('sup-next').disabled = true;
        openSupportPaymentDetail(ref, true);
        return;
      }
      const params = new URLSearchParams({ page:String(page), size:'20', sort: 'createdAt,desc' });
      if (status) params.set('status', status);
      if (userId) params.set('userId', userId);
      const data = await api('/api/support/payments?' + params.toString());
      const items = data.content || [];
      if (!items.length) {
        tb.innerHTML = emptyRow(7,'No payments found.');
        setText('sup-results-label','No results');
        setText('sup-page-label', 'Page 1 of 1');
        $('sup-prev').disabled = true;
        $('sup-next').disabled = true;
        return;
      }
      renderSupportRows(items);
      const total = data.totalElements ?? items.length;
      setText('sup-results-label', `${total} result(s)`);
      setText('sup-page-label', `Page ${(data.number??0)+1} of ${Math.max(data.totalPages||1,1)}`);
      $('sup-prev').disabled = !!data.first || page === 0;
      $('sup-next').disabled = !!data.last;
      state.sup.last = data;
    } catch (e) {
      tb.innerHTML = emptyRow(7, getApiErrorMessage(e,'Could not search payments.'));
      setFormError('sup-search-error', getApiErrorMessage(e,'Could not search payments.'));
    }
  }
  function renderSupportRows(items) {
    const tb = $('sup-results-body');
    tb.innerHTML = items.map(p => {
      const ref = p.reference || p.paymentReference || '';
      const id = p.id || p.paymentId || '';
      const uidVal = p.userId ?? p.customerId;
      const st = p.status || p.state;
      const tot = p.totalAmount ?? p.total ?? p.amount;
      return `
        <tr>
          <td><span class="code-pill">${escapeHtml(ref||id||'-')}</span></td>
          <td>${escapeHtml(uidVal!=null?String(uidVal):'-')}</td>
          <td>${escapeHtml(p.billerCode||'-')}</td>
          <td>${statusBadge(st)}</td>
          <td>${escapeHtml(fmtDate(p.createdAt))}</td>
          <td class="right">${escapeHtml(fmtEGP(tot))}</td>
          <td class="right"><button class="btn btn-ghost btn-small" data-sup-ref="${escapeHtml(ref)}" data-sup-id="${escapeHtml(String(id))}">Open</button></td>
        </tr>`;
    }).join('');
    tb.querySelectorAll('[data-sup-ref]').forEach(btn => btn.addEventListener('click', async () => {
      const ref = btn.getAttribute('data-sup-ref');
      const id = btn.getAttribute('data-sup-id');
      await openSupportPaymentDetail(ref || id, !!ref);
    }));
  }
  async function openSupportPaymentDetail(value, isRef) {
    try {
      const p = await api(isRef ? `/api/support/payments/${encodeURIComponent(value)}` : `/api/v1/payments/${encodeURIComponent(value)}`);
      const item = p.payment || p;
      const status = p.state || p.status || item.state || item.status;
      const total = item.totalAmount ?? item.total ?? item.amount;
      const ref = item.reference || item.paymentReference || value;
      const panel = $('support-payment-detail');
      const body = $('sup-detail-body');
      if (panel && body) {
        panel.style.display = '';
        setText('sup-detail-sub', `Reference ${ref || '-'} · User ${item.userId ?? item.customerId ?? '-'}`);
        const transitions = p.stateTransitions || [];
        const ledger = p.ledgerEntries || [];
        const notifications = p.notifications || [];
        body.innerHTML = `<div class="detail-grid">
          <div class="detail-item"><span class="detail-label">Status</span><span class="detail-value">${statusBadge(status)}</span></div>
          <div class="detail-item"><span class="detail-label">Reference</span><span class="detail-value mono">${escapeHtml(String(ref||'-'))}</span></div>
          <div class="detail-item"><span class="detail-label">Payment ID</span><span class="detail-value mono">${escapeHtml(String(item.id ?? item.paymentId ?? '-'))}</span></div>
          <div class="detail-item"><span class="detail-label">User / Wallet</span><span class="detail-value mono">${escapeHtml(String(item.userId ?? item.customerId ?? '-'))} / ${escapeHtml(String(item.walletId??'-'))}</span></div>
          <div class="detail-item"><span class="detail-label">Biller / Service</span><span class="detail-value">${escapeHtml(item.billerCode||'-')} / ${escapeHtml(item.serviceCode||'-')}</span></div>
          <div class="detail-item"><span class="detail-label">Account</span><span class="detail-value mono">${escapeHtml(item.accountIdentifier||'-')}</span></div>
          <div class="detail-item"><span class="detail-label">Amount / Fee / Total</span><span class="detail-value">${escapeHtml(fmtEGP(item.billAmount ?? item.amount))} / ${escapeHtml(fmtEGP(item.fee))} / <strong>${escapeHtml(fmtEGP(total))}</strong></span></div>
          <div class="detail-item"><span class="detail-label">Created</span><span class="detail-value">${escapeHtml(fmtDate(item.createdAt))}</span></div>
          <div class="detail-item" style="grid-column:1/-1"><span class="detail-label">Reason</span><span class="detail-value">${escapeHtml(item.reasonMessage||item.reasonCode||item.rejectionReason||item.failureReason||'-')}</span></div>
        </div>
        ${transitions.length ? `<div style="margin-top:16px"><h4 style="margin:0 0 8px;font-size:14px">State transitions</h4><div class="table-wrap"><table class="table"><thead><tr><th>Time</th><th>From</th><th>To</th><th>Trigger</th></tr></thead><tbody>${transitions.map(t=>`<tr><td>${escapeHtml(fmtDate(t.transitionedAt||t.occurredAt||t.createdAt))}</td><td>${statusBadge(t.fromState||'-')}</td><td>${statusBadge(t.toState||'-')}</td><td class="muted">${escapeHtml(t.triggerEvent||t.reason||'-')}</td></tr>`).join('')}</tbody></table></div></div>` : ''}
        ${ledger.length ? `<div style="margin-top:16px"><h4 style="margin:0 0 8px;font-size:14px">Ledger entries</h4><div class="table-wrap"><table class="table"><thead><tr><th>Time</th><th>Type</th><th>Direction</th><th class="right">Amount</th></tr></thead><tbody>${ledger.map(l=>`<tr><td>${escapeHtml(fmtDate(l.createdAt))}</td><td>${escapeHtml(humanize(l.entryType))}</td><td>${dirBadge(l.direction)}</td><td class="right">${escapeHtml(fmtEGP(l.amount))}</td></tr>`).join('')}</tbody></table></div></div>` : ''}
        ${notifications.length ? `<div style="margin-top:16px"><h4 style="margin:0 0 8px;font-size:14px">Notifications</h4><div class="table-wrap"><table class="table"><thead><tr><th>Channel</th><th>Status</th><th>Recipient</th><th>Updated</th></tr></thead><tbody>${notifications.map(n=>`<tr><td>${escapeHtml(n.channel||'-')}</td><td>${statusBadge(n.status)}</td><td class="mono">${escapeHtml(n.recipient||'-')}</td><td>${escapeHtml(fmtDate(n.updatedAt||n.createdAt))}</td></tr>`).join('')}</tbody></table></div></div>` : ''}
        ${String(status).toUpperCase()==='UNKNOWN' ? `<div class="notice notice-warn" style="margin-top:14px;margin-bottom:0"><div class="notice-icon">!</div><div>Outcome is UNKNOWN. Do not treat as success or refunded. Funds remain held until resolved.</div></div>` : ''}
        ${(String(status).toUpperCase()==='FAILED') && (state.session?.role==='SUPPORT'||state.session?.role==='ADMIN') ? `<div style="margin-top:14px"><button class="btn btn-danger btn-small" id="sup-refund-btn">Issue refund</button></div>` : ''}`;
        const rb = $('sup-refund-btn');
        if (rb) rb.onclick = () => refundPayment(item.id ?? item.paymentId);
        return;
      }
      // fallback modal
      openModal({ title:'Payment details', bodyHtml:`<p class="muted">Reference ${escapeHtml(String(ref))}</p>`, footerHtml:`<button class="btn btn-secondary" id="sup-close-btn">Close</button>`, onMount:()=>{$('sup-close-btn').onclick=closeModal;} });
    } catch (e) {
      showToast(getApiErrorMessage(e,'Could not load payment details.'), 'error');
    }
  }
  async function supportBlockUnblockSubmit(e) {
    e.preventDefault();
    const userId = Number(($('block-user-id').value||'').trim());
    const action = $('block-action').value;
    const reason = ($('block-reason').value||'').trim();
    setFormError('block-form-error','');
    setFormError('err-block-user-id',''); setFormError('err-block-reason','');
    if (!Number.isFinite(userId) || userId <= 0) { setFormError('err-block-user-id','Enter a valid user ID.'); return; }
    if (!reason) { setFormError('err-block-reason','Reason is required.'); return; }
    const btn = $('block-submit-btn');
    setLoading(btn,true, action==='block' ? 'Blocking...' : 'Unblocking...');
    try {
      await api(`/api/admin/accounts/${encodeURIComponent(userId)}/${action}`, { method:'POST', body: { reason } });
      showToast(`Account #${userId} was ${action}ed.`, 'success');
      $('block-result').innerHTML = `<div class="notice notice-ok" style="margin:0"><div class="notice-icon">ÃƒÂ¢Ã…â€œ“</div><div>Account <strong>#${escapeHtml(String(userId))}</strong> was ${escapeHtml(action)}ed. Reason: ${escapeHtml(reason)}</div></div>`;
      $('block-reason').value = '';
    } catch (e2) {
      const msg = getApiErrorMessage(e2, `Could not ${action} account.`);
      setFormError('block-form-error', msg);
      showToast(msg,'error');
    } finally { setLoading(btn,false); }
  }
  // -------------------- Forms / actions wiring --------------------
  function wireEvents() {
    // public nav
    $$('.nav-link[data-route]').forEach(a => a.addEventListener('click', (e) => {
      e.preventDefault();
      const r = a.getAttribute('data-route');
      location.hash = r === 'home' ? '#/' : `#/${r}`;
    }));
    $('mobile-nav-toggle')?.addEventListener('click', () => $('mobile-nav').classList.toggle('open'));
    $('mobile-nav')?.querySelectorAll('[data-route]').forEach(a => a.addEventListener('click', (e) => { e.preventDefault(); const r=a.getAttribute('data-route'); location.hash = r==='home'?'#/':`#/${r}`; }));

    // logout / sidebar toggle
    $('logout-btn')?.addEventListener('click', logout);
    $('sidebar-toggle')?.addEventListener('click', () => $('sidebar').classList.toggle('open'));
    document.addEventListener('click', (e) => {
      const sb = $('sidebar') || $('app-sidebar'); const toggle = $('sidebar-toggle');
      if (!sb || !sb.classList.contains('open')) return;
      if (sb.contains(e.target) || toggle?.contains(e.target)) return;
      sb.classList.remove('open');
    });

    // modal close
    $('modal-close')?.addEventListener('click', closeModal);
    $('modal-overlay')?.addEventListener('click', (e) => { if (e.target === $('modal-overlay')) closeModal(); });
    document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeModal(); });

    // cross-page nav buttons
    document.body.addEventListener('click', (e) => {
      const btn = e.target.closest('[data-goto]');
      if (!btn) return;
      const dest = btn.getAttribute('data-goto');
      if (dest === 'admin-biller-create') { openBillerModal(null); return; }
      location.hash = `#/app/${dest}`;
    });

    // login form
    $('login-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      setFormError('login-form-error','');
      const userIdInput = $('login-user-id') || $('login-userid');
      const raw = ((userIdInput?.value)||'').trim();
      const btn = $('login-submit-btn');
      const id = Number(raw);
      const idErr = $('err-login-user-id');
      if (idErr) { idErr.textContent=''; idErr.classList.remove('show'); }
      if (!Number.isFinite(id) || id <= 0 || !Number.isInteger(id)) {
        if (idErr) { idErr.textContent='Please enter a valid numeric user ID.'; idErr.classList.add('show'); }
        setFormError('login-form-error','Please enter a valid numeric user ID.');
        return;
      }
      setLoading(btn, true, 'Signing in...');
      try {
        const session = await loginWithUserId(id);
        if (!session.role) { clearSession(); setFormError('login-form-error','Could not determine your account role. Make sure the user ID exists.'); return; }
        showToast(`Signed in as ${roleLabel(session.role)}.`, 'success');
        location.hash = '#/app/dashboard';
        renderRoute();
      } catch (err) {
        clearSession();
        const msg = err?.status === 401
          ? 'This user ID was not found. Please check the ID and try again.'
          : getApiErrorMessage(err, 'Sign-in failed. Make sure the backend is running.');
        setFormError('login-form-error', msg);
      } finally { setLoading(btn,false); }
    });
    // register form
    $('register-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      ['full-name','mobile','password','confirm'].forEach(f=>{ const el=$('err-reg-'+f); if(el){el.textContent=''; el.classList.remove('show');}});
      setFormError('register-form-error',''); const existingSuccess = $('register-success'); if (existingSuccess) existingSuccess.remove();
      const fullName = (($('reg-full-name')||$('reg-name'))?.value||'').trim();
      const mobile = ($('reg-mobile')?.value||'').trim();
      const password = $('reg-password')?.value || '';
      const confirm = $('reg-confirm')?.value || password; // confirm field optional in UI
      let ok = true;
      if (fullName.length < 2) { showFieldErr('err-reg-full-name','Please enter your full name.'); ok=false; }
      if (!/^01[0125]\d{8}$/.test(mobile)) { showFieldErr('err-reg-mobile','Enter a valid Egyptian mobile number (e.g. 01012345678).'); ok=false; }
      if (password.length < 8) { showFieldErr('err-reg-password','Password must be at least 8 characters.'); ok=false; }
      if ($('reg-confirm') && confirm !== password) { showFieldErr('err-reg-confirm','Passwords do not match.'); ok=false; }
      if (!ok) return;
      const btn = $('register-submit-btn');
      setLoading(btn,true,'Creating account...');
      try {
        const res = await api('/api/accounts/register', { method:'POST', body: { fullName, mobileNumber: mobile, password }, auth:false });
        saveKnownProfile({
          userId: res.userId,
          walletId: res.walletId,
          fullName: res.fullName,
          mobileNumber: res.mobileNumber,
          verificationLevel: res.verificationLevel
        });
        const box = document.createElement('div');
        box.id = 'register-success';
        box.className = 'notice notice-ok';
        box.style.marginTop = '14px';
        box.innerHTML = `<div class="notice-icon">✓</div><div><strong>Account created.</strong> Your user ID is <strong>${escapeHtml(String(res.userId))}</strong>. Use this ID to sign in. ${res.walletId ? `Wallet #${escapeHtml(String(res.walletId))} was created for you (balance ${escapeHtml(fmtEGP(res.availableBalance ?? 0))}).` : ''}<div style="margin-top:10px;display:flex;gap:8px;flex-wrap:wrap"><button type="button" class="btn btn-primary btn-small" id="sign-in-now-after-register">Sign in now</button><a class="btn btn-secondary btn-small" href="#/login" id="go-login-after-register">Go to sign in</a></div></div>`;
        $('register-form').insertAdjacentElement('afterend', box);
        $('sign-in-now-after-register')?.addEventListener('click', async () => {
          try {
            const session = await loginWithUserId(res.userId);
            showToast(`Signed in as ${roleLabel(session.role)}.`, 'success');
            location.hash = '#/app/dashboard';
            renderRoute();
          } catch (e2) {
            location.hash = '#/login';
          }
        });
        $('go-login-after-register')?.addEventListener('click', () => {
          const inp = $('login-user-id');
          if (inp) inp.value = String(res.userId);
        });
        $('register-form').reset();
        showToast('Account created successfully.', 'success');
      } catch (err) {
        const msg = err?.status === 409
          ? (err.message || 'An account with this mobile number already exists.')
          : getApiErrorMessage(err, 'Registration failed. Please check your details and try again.');
        setFormError('register-form-error', msg);
      } finally { setLoading(btn,false); }
    });
    // password toggles
    document.body.addEventListener('click', (e) => {
      const t = e.target.closest('[data-toggle-password]');
      if (!t) return;
      const id = t.getAttribute('data-toggle-password');
      const inp = $(id); if (!inp) return;
      inp.type = inp.type === 'password' ? 'text' : 'password';
      t.textContent = inp.type === 'password' ? 'Show' : 'Hide';
    });

    // topup
    $('topup-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      setFormError('topup-form-error','');
      clearFieldErrors('topup');
      const amount = parseAmount($('topup-amount').value);
      const cardToken = ($('topup-token')?.value || '').trim();
      let idem = ($('topup-idem').value||'').trim();
      const btn = $('topup-submit-btn');
      let ok = true;
      if (amount == null || amount <= 0) { showFieldErr('err-topup-amount','Enter a valid amount greater than zero.'); ok = false; }
      if (!cardToken) { showFieldErr('err-topup-token','Enter a simulated card token (e.g. tok_ok).'); ok = false; }
      if (!ok) return;
      if (!idem) { idem = uid(); $('topup-idem').value = idem; }
      setLoading(btn,true,'Processing top-up...');
      try {
        const res = await api('/api/wallets/me/top-ups/card', { method:'POST', body: { amount, cardToken }, idempotencyKey: idem });
        renderTopupResult(res);
        $('topup-amount').value = '';
        $('topup-idem').value = '';
        showToast('Top-up completed. Balance refreshed.', 'success');
        await loadWalletPage().catch(()=>{});
      } catch (e) {
        setFormError('topup-form-error', getApiErrorMessage(e,'Top-up failed. Please try again.'));
      } finally { setLoading(btn,false); }
    });
    $('topup-gen-idem')?.addEventListener('click', () => { $('topup-idem').value = uid(); });

    // pay bill
    $('pay-biller')?.addEventListener('change', () => { onBillerChange(); updatePaySummary(); });
    $('pay-service')?.addEventListener('change', () => { onServiceChange(); updatePaySummary(); });
    $('pay-amount')?.addEventListener('input', () => { state.paymentFlow.inquiry = null; updatePaySummary(); });
    $('pay-to-step-2')?.addEventListener('click', () => goPayStep(2));
    $('pay-to-step-3')?.addEventListener('click', () => goPayStep(3));
    $('pay-back-1')?.addEventListener('click', () => setPayStep(1));
    $('pay-back-2')?.addEventListener('click', () => setPayStep(2));
    $('pay-inquire-btn')?.addEventListener('click', doInquiry);
    $('pay-confirm-btn')?.addEventListener('click', submitPayment);
    $('pay-new-btn')?.addEventListener('click', () => { state.paymentFlow = resetPaymentFlow(); loadPayBillPage(); setPayStep(1); $('pay-result-block').innerHTML = ''; });

    // dashboard & wallet refresh / profile / access-denied
    $('cust-refresh-dashboard')?.addEventListener('click', () => loadCustomerDashboard().catch(e=>showToast(getApiErrorMessage(e),'error')));
    $('wallet-refresh-btn')?.addEventListener('click', () => loadWalletPage().catch(e=>showToast(getApiErrorMessage(e),'error')));
    $('catalog-refresh-btn')?.addEventListener('click', () => { state.catalog = null; loadCatalogPage(); });
    $('profile-logout-btn')?.addEventListener('click', logout);
    $('access-denied-home')?.addEventListener('click', () => { location.hash = '#/app/dashboard'; });

    // catalog filter
    $('catalog-search')?.addEventListener('input', debounce(renderCatalog, 200));
    $('catalog-category')?.addEventListener('change', renderCatalog);

    // payment lookup
    $('payment-lookup-form')?.addEventListener('submit', (e) => { e.preventDefault(); lookupPayment(); });
    $('lookup-submit-btn')?.addEventListener('click', (e) => { e.preventDefault(); lookupPayment(); });
    $('lookup-value')?.addEventListener('keydown', (e)=>{ if(e.key==='Enter'){ e.preventDefault(); lookupPayment(); } });
    $('clear-recent-payments')?.addEventListener('click', () => { state.myPaymentsRecent = []; saveRecentPayments(); renderRecentPayments(); });

    // tx paging
    $('tx-prev')?.addEventListener('click', () => { if (state.tx.page>0) loadTransactionsPage(state.tx.page-1).catch(e=>showToast(getApiErrorMessage(e),'error')); });
    $('tx-next')?.addEventListener('click', () => loadTransactionsPage(state.tx.page+1).catch(e=>showToast(getApiErrorMessage(e),'error')));
    $('tx-refresh-btn')?.addEventListener('click', () => loadTransactionsPage(state.tx.page).catch(e=>showToast(getApiErrorMessage(e),'error')));

    // admin
    $('admin-refresh-dashboard')?.addEventListener('click', () => loadAdminDashboard().catch(e=>showToast(getApiErrorMessage(e),'error')));
    $('admin-billers-refresh')?.addEventListener('click', () => loadAdminBillers().catch(e=>showToast(getApiErrorMessage(e),'error')));
    $('admin-add-biller-btn')?.addEventListener('click', () => openBillerModal(null));
    $('admin-back-to-billers')?.addEventListener('click', () => { navigateApp('admin-billers'); });
    $('admin-verify-form')?.addEventListener('submit', submitAdminVerify);

    // audit
    $('audit-refresh-btn')?.addEventListener('click', () => loadAuditPage(state.audit.page).catch(err=>showToast(getApiErrorMessage(err,'Could not load audit logs.'),'error')));
    $('audit-filter-form')?.addEventListener('submit', (e) => { e.preventDefault(); loadAuditPage(0).catch(err=>showToast(getApiErrorMessage(err,'Could not load audit logs.'),'error')); });
    $('audit-prev')?.addEventListener('click', () => { if(state.audit.page>0) loadAuditPage(state.audit.page-1); });
    $('audit-next')?.addEventListener('click', () => loadAuditPage(state.audit.page+1));

    // recon
    $('recon-form')?.addEventListener('submit', runReconciliation);

    // support
    $('support-search-form')?.addEventListener('submit', (e)=>{ e.preventDefault(); supportSearchPayments(0); });
    $('sup-prev')?.addEventListener('click', () => { if((state.sup.page||0)>0) supportSearchPayments(state.sup.page-1); });
    $('sup-next')?.addEventListener('click', () => supportSearchPayments((state.sup.page||0)+1));
    $('account-block-form')?.addEventListener('submit', supportBlockUnblockSubmit);

    // agent cash topup
    $('agent-topup-form')?.addEventListener('submit', submitAgentCashTopup);
    $('agent-topup-gen-idem')?.addEventListener('click', () => { $('agent-topup-idem').value = uid(); });

    // hash routing
    window.addEventListener('hashchange', renderRoute);
  }

  function showFieldErr(id, msg) { const el=$(id); if(el){ el.textContent=msg; el.classList.add('show'); } }

  function renderTopupResult(res) {
    const box = $('topup-result');
    const ref = res.reference || res.operationId || res.topUpId || '-';
    const bal = res.availableBalance ?? res.balanceAfter ?? res.newBalance;
    const when = res.createdAt || new Date().toISOString();
    box.innerHTML = `
      <div class="result-card">
        <div class="result-status">
          <div class="result-icon ok">ÃƒÂ¢Ã…â€œ“</div>
          <div>
            <h3 class="result-title">Top-up successful</h3>
            <p class="result-msg">Funds were added to your wallet.</p>
          </div>
        </div>
        <div class="review-block">
          <div class="review-row"><span>Amount</span><strong>${escapeHtml(fmtEGP(res.amount))}</strong></div>
          <div class="review-row"><span>Status</span><strong>${statusBadge(res.status || 'COMPLETED')}</strong></div>
          <div class="review-row"><span>Reference / operation ID</span><strong class="mono">${escapeHtml(String(ref))}</strong></div>
          <div class="review-row"><span>New available balance</span><strong>${escapeHtml(fmtEGP(bal))}</strong></div>
          <div class="review-row"><span>Date</span><strong>${escapeHtml(fmtDate(when))}</strong></div>
        </div>
      </div>`;
  }

  async function submitAgentCashTopup(e) {
    e.preventDefault();
    setFormError('agent-topup-form-error','');
    const customerUserId = Number(($('agent-topup-customer-id').value||'').trim());
    const amount = parseAmount($('agent-topup-amount').value);
    let idem = ($('agent-topup-idem').value||'').trim();
    if (!Number.isFinite(customerUserId) || customerUserId <= 0) { setFormError('agent-topup-form-error','Enter a valid customer user ID.'); return; }
    if (amount == null || amount <= 0) { setFormError('agent-topup-form-error','Enter a valid amount.'); return; }
    if (!idem) { idem = uid(); $('agent-topup-idem').value = idem; }
    const btn = $('agent-topup-submit-btn');
    setLoading(btn,true,'Submitting...');
    try {
      const res = await api('/api/agent/top-ups/cash', { method:'POST', body: { customerUserId, amount }, idempotencyKey: idem });
      $('agent-topup-result').innerHTML = `
        <div class="result-card">
          <div class="result-status"><div class="result-icon ok">ÃƒÂ¢Ã…â€œ“</div><div><h3 class="result-title">Cash top-up completed</h3><p class="result-msg">The customer's wallet was credited.</p></div></div>
          <div class="review-block">
            <div class="review-row"><span>Customer user ID</span><strong>${escapeHtml(String(customerUserId))}</strong></div>
            <div class="review-row"><span>Amount</span><strong>${escapeHtml(fmtEGP(amount))}</strong></div>
            <div class="review-row"><span>Status</span><strong>${statusBadge(res.status || 'COMPLETED')}</strong></div>
            <div class="review-row"><span>Reference</span><strong class="mono">${escapeHtml(res.reference || res.id || res.idempotencyKey || '-')}</strong></div>
          </div>
        </div>`;
      $('agent-topup-form').reset();
      showToast('Cash top-up completed.', 'success');
      loadWalletPage().catch(()=>{});
    } catch (err) {
      setFormError('agent-topup-form-error', getApiErrorMessage(err,'Cash top-up failed.'));
    } finally { setLoading(btn,false); }
  }

  async function submitAdminVerify(e) {
    e.preventDefault();
    setFormError('verify-form-error', '');
    $('verify-result').innerHTML = '';
    const userId = Number(($('verify-user-id')?.value || '').trim());
    const reason = ($('verify-reason')?.value || '').trim();
    if (!Number.isFinite(userId) || userId <= 0 || !Number.isInteger(userId)) {
      setFormError('verify-form-error', 'Enter a valid numeric user ID.');
      return;
    }
    if (!reason) {
      setFormError('verify-form-error', 'Reason is required.');
      return;
    }
    const btn = $('verify-submit-btn');
    setLoading(btn, true, 'Verifying...');
    try {
      const res = await api(`/api/admin/accounts/${encodeURIComponent(userId)}/verify`, {
        method: 'POST',
        body: { reason }
      });
      saveKnownProfile({
        userId: res.userId,
        walletId: res.walletId,
        fullName: res.fullName,
        mobileNumber: res.mobileNumber,
        verificationLevel: res.verificationLevel
      });
      showToast(`Account #${res.userId} upgraded to ${res.verificationLevel}.`, 'success');
      $('verify-result').innerHTML = `<div class="notice notice-ok" style="margin:0"><div class="notice-icon">✓</div><div>Account <strong>#${escapeHtml(String(res.userId))}</strong> (${escapeHtml(res.fullName || 'User')}) is now <strong>${escapeHtml(res.verificationLevel || 'VERIFIED')}</strong>.</div></div>`;
      $('admin-verify-form').reset();
    } catch (err) {
      const msg = getApiErrorMessage(err, 'Could not verify account.');
      setFormError('verify-form-error', msg);
      showToast(msg, 'error');
    } finally {
      setLoading(btn, false);
    }
  }

  // -------------------- Init --------------------
  function init() {
    state.session = loadSession();
    // default route
    if (!location.hash) location.hash = '#/';
    wireEvents();
    // refresh catalog cache bust on session changes? no.
    renderRoute();
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();

})();
