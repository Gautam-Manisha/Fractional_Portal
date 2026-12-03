const C = window.APP_CONFIG;
const $ = s => document.querySelector(s);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const inr = n => '₹' + Number(n || 0).toLocaleString('en-IN');
const cap = s => s ? s[0] + s.slice(1).toLowerCase() : '';
const ST = {DRAFT:'Draft',PENDING_APPROVAL:'Pending approval',APPROVED:'Open for investing',REJECTED:'Rejected',FUNDED:'Fully funded',SOLD:'Sold'};
const GR = ['linear-gradient(135deg,#bfe3e6,#8fc1d4)','linear-gradient(135deg,#f6dfa8,#e8b66b)','linear-gradient(135deg,#d4d9f2,#a7b4e6)','linear-gradient(135deg,#cfe8d3,#8fcca0)'];
const EM = {APARTMENT:'🏢',VILLA:'🏡',COMMERCIAL:'🏬',LAND:'🌿'};
const TABS = {
  INVESTOR: [['market','Marketplace'],['portfolio','My portfolio']],
  BROKER: [['mine','My listings'],['form','New property']],
  ADMIN: [['pending','Approval queue']]
};
const DEFAULT_TAB = {INVESTOR:'market',BROKER:'mine',ADMIN:'pending'};
const S = {token:null,user:null,tab:null,page:0,q:'',type:'ALL',sort:'new',mode:'login',state:'ok',err:'',data:null,edit:null};

/* ---------- session ---------- */
function saveSession(){ try{ S.token ? localStorage.setItem('fractio_token', S.token) : localStorage.removeItem('fractio_token'); }catch(e){} }
function loadSession(){ try{ S.token = localStorage.getItem('fractio_token'); }catch(e){} }
function logout(expired){ S.token = null; S.user = null; saveSession(); render(); if(expired) toast('Your session expired. Log in again.'); }

/* ---------- api ---------- */
async function api(path, opt = {}) {
  const headers = {};
  if (opt.body !== undefined) headers['Content-Type'] = 'application/json';
  if (S.token) headers['Authorization'] = 'Bearer ' + S.token;
  let res;
  try { res = await fetch(C.API_BASE + path, {method: opt.method || 'GET', headers, body: opt.body !== undefined ? JSON.stringify(opt.body) : undefined}); }
  catch (e) { throw new Error('Cannot reach the server at ' + C.API_BASE + '. Start the backend and open this page from http://localhost:3000 or :5173 (allowed by CORS).'); }
  if (res.status === 401 && S.token && !path.startsWith('/api/auth')) { logout(true); throw new Error('Your session expired. Log in again.'); }
  const text = await res.text(); let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) {}
  if (!res.ok) throw Object.assign(new Error((data && data.message) || ('Request failed (' + res.status + ')')), {status: res.status});
  return data;
}
const norm = d => Array.isArray(d) ? {items:d,page:0,totalPages:1,total:d.length} : {items:(d && d.content) || [],page:(d && d.page) || 0,totalPages:(d && d.totalPages) || 1,total:(d && d.totalElements) || 0};

function toast(m) { const t = document.createElement('div'); t.className = 'toast'; t.textContent = m; document.body.append(t); setTimeout(() => t.remove(), 2800); }
const closeModal = () => { $('#layer').innerHTML = ''; };
function modal(html) { $('#layer').innerHTML = `<div class="modal" role="dialog" aria-modal="true"><div>${html}</div></div>`; }

/* ---------- views ---------- */
function authView() {
  const reg = S.mode === 'register';
  return `<div class="auth"><section class="auth-hero"><div class="logo">Fractio<i>.</i></div>
<h1>Own a share of real estate.</h1><p>Buy property one unit at a time. Brokers list, admins review, and investors build a portfolio.</p>
<ul><li>Investors browse approved listings and buy units</li><li>Brokers submit properties for approval</li><li>Admins review every listing before it goes live</li></ul></section>
<section class="auth-form"><div class="panel"><nav class="tabs"><button class="${!reg?'on':''}" data-mode="login">Log in</button><button class="${reg?'on':''}" data-mode="register">Create account</button></nav>
<form id="authForm" class="f1" novalidate>
${reg?'<label>Full name<input name="name" maxlength="100" autocomplete="name"></label>':''}
<label>Email<input name="email" type="email" maxlength="254" autocomplete="email"></label>
<label>Password${reg?' (8 or more characters)':''}<input name="password" type="password" maxlength="72" autocomplete="${reg?'new-password':'current-password'}"></label>
${reg?'<label>I want to<select name="role"><option value="INVESTOR">Invest in properties</option><option value="BROKER">List properties as a broker</option></select></label>':''}
<div class="err" id="authErr" role="alert"></div>
<button class="btn" type="submit">${reg?'Create account':'Log in'}</button></form>
<p class="sub">Admins can’t sign up here. Use the admin account created by the system owner.</p></div></section></div>`;
}
function shell() {
  const u = S.user, tabs = TABS[u.role] || [];
  const hero = {INVESTOR:['Own a share of real estate','Start with one unit. Pick an approved property and invest.'],BROKER:['Broker workspace','Create a listing, submit it for approval and track its funding.'],ADMIN:['Admin console','Review broker listings before they reach investors.']}[u.role] || ['Welcome',''];
  return `<header><div class="logo">Fractio<i>.</i></div><div class="who">${esc(u.name)} <span class="chip">${cap(u.role)}</span></div>
<button class="ico" data-act="theme" aria-label="Toggle theme">◐</button><button class="btn ghost" data-act="logout">Log out</button></header>
<main><div class="hero"><div><h1>${hero[0]}</h1><p>${hero[1]}</p></div></div>
<nav class="tabs">${tabs.map(t => `<button class="${S.tab===t[0]?'on':''}" data-tab="${t[0]}">${t[1]}</button>`).join('')}</nav>
${S.tab==='market' ? filterBar() : ''}<div id="content"></div></main>`;
}
function filterBar() {
  return `<div class="bar"><input id="q" placeholder="Search by title or address" value="${esc(S.q)}" aria-label="Search">
<select id="type" aria-label="Property type"><option value="ALL">All types</option>${C.PROPERTY_TYPES.map(t => `<option value="${t}" ${S.type===t?'selected':''}>${cap(t)}</option>`).join('')}</select>
<select id="sort" aria-label="Sort"><option value="new">Newest</option><option value="price" ${S.sort==='price'?'selected':''}>Lowest unit price</option><option value="funded" ${S.sort==='funded'?'selected':''}>Most funded</option></select></div>`;
}
function card(p, acts) {
  const total = p.totalUnits || 0, avail = p.availableUnits ?? total, pct = total ? Math.round((total - avail) / total * 100) : 0;
  return `<div class="card"><div class="pic" style="background:${GR[(p.id || 0) % 4]}">${EM[p.propertyType] || '🏠'}<span class="badge s-${esc(p.status)}">${esc(ST[p.status] || p.status)}</span></div>
<div class="body"><button class="title-link" data-view="${p.id}">${esc(p.title)}</button><div class="sub">${esc(p.address)} · ${esc(cap(p.propertyType))}</div>
<div class="prog"><div style="width:${pct}%"></div></div>
<div class="row"><span>${pct}% funded</span><span>${avail} of ${total} units left</span></div>
<div class="row"><span>Price per unit</span><b>${inr(p.pricePerUnit)}</b></div>
<div class="row"><span>Total value</span><b>${inr(p.totalValue)}</b></div>
<div class="acts">${acts}</div></div></div>`;
}
function actions(p) {
  const r = S.user.role;
  if (r === 'INVESTOR') { const ok = p.status === 'APPROVED' && p.availableUnits > 0; return `<button class="btn" data-invest="${p.id}" ${ok?'':'disabled'}>${ok?'Invest':(p.status==='FUNDED'?'Fully funded':'Not open')}</button>`; }
  if (r === 'BROKER') {
    if (p.status === 'DRAFT') return `<button class="btn ghost" data-edit="${p.id}">Edit</button><button class="btn" data-submit="${p.id}">Submit for approval</button>`;
    if (p.status === 'REJECTED') return `<button class="btn ghost" data-edit="${p.id}">Edit</button><button class="btn" data-submit="${p.id}">Resubmit</button>`;
    return `<span class="sub">${p.status === 'PENDING_APPROVAL' ? 'Waiting for admin review.' : 'Status is managed automatically.'}</span>`;
  }
  return `<button class="btn ok" data-approve="${p.id}">Approve</button><button class="btn bad" data-reject="${p.id}">Reject</button>`;
}
function pager() {
  const d = S.data; if (!d || d.totalPages < 2) return '';
  return `<div class="pager"><button class="btn ghost" data-page="${S.page-1}" ${S.page<=0?'disabled':''}>Previous</button><span class="sub">Page ${S.page+1} of ${d.totalPages}</span><button class="btn ghost" data-page="${S.page+1}" ${S.page+1>=d.totalPages?'disabled':''}>Next</button></div>`;
}
function formView() {
  const p = S.edit || {};
  return `<div class="panel"><h3 style="margin-top:0">${S.edit?'Edit property':'New property'}</h3>
<form id="propForm" class="f" novalidate>
<label>Title<input name="title" maxlength="150" value="${esc(p.title)}"></label>
<label>Address<input name="address" maxlength="255" value="${esc(p.address)}"></label>
<label>Type<select name="propertyType">${C.PROPERTY_TYPES.map(t => `<option value="${t}" ${p.propertyType===t?'selected':''}>${cap(t)}</option>`).join('')}</select></label>
<label>Total units<input name="totalUnits" type="number" min="1" step="1" value="${p.totalUnits ?? 1000}"></label>
<label>Price per unit (₹)<input name="pricePerUnit" type="number" min="0.01" step="0.01" value="${p.pricePerUnit ?? 1500}"></label>
<label style="grid-column:1/-1">Description<textarea name="description" maxlength="2000">${esc(p.description)}</textarea></label>
<div style="grid-column:1/-1"><div class="sub" id="calc"></div><div class="err" id="formErr" role="alert"></div>
<div class="acts"><button class="btn" type="submit">${S.edit?'Save changes':'Save as draft'}</button>${S.edit?'<button class="btn ghost" type="button" data-act="cancelEdit">Cancel</button>':''}</div></div></form></div>`;
}
function content() {
  if (S.state === 'loading') return '<div class="empty">Loading…</div>';
  if (S.state === 'error') return `<div class="empty">${esc(S.err)}<br><br><button class="btn ghost" data-act="retry">Try again</button></div>`;
  if (S.tab === 'form') return formView();
  let items = S.data.items.slice();
  if (S.tab === 'portfolio') {
    return items.length ? `<div class="panel scroll"><table class="table"><tr><th>Property</th><th>Units</th><th>Ownership</th><th>Value</th></tr>${items.map(h => `<tr><td>${esc(h.propertyTitle || h.title || ('Property #' + (h.propertyId ?? h.id ?? '')))}</td><td>${esc(h.units ?? h.unitsOwned ?? '—')}</td><td>${h.ownershipPercent != null ? Number(h.ownershipPercent).toFixed(2) + '%' : '—'}</td><td>${h.currentValue != null ? inr(h.currentValue) : '—'}</td></tr>`).join('')}</table></div>`
      : '<div class="empty">You don’t own any units yet. Open the marketplace to make your first investment.</div>';
  }
  if (S.tab === 'market') {
    const q = S.q.toLowerCase();
    items = items.filter(p => (S.type === 'ALL' || p.propertyType === S.type) && ((p.title || '') + (p.address || '')).toLowerCase().includes(q));
    if (S.sort === 'price') items.sort((a, b) => a.pricePerUnit - b.pricePerUnit);
    if (S.sort === 'funded') items.sort((a, b) => (b.totalUnits - b.availableUnits) / b.totalUnits - (a.totalUnits - a.availableUnits) / a.totalUnits);
  }
  const empty = {market:'No properties match. Try clearing the filters.',mine:'No listings yet. Create your first property.',pending:'The queue is clear. New submissions will appear here.'}[S.tab];
  return (items.length ? `<div class="grid">${items.map(p => card(p, actions(p))).join('')}</div>` : `<div class="empty">${empty}</div>`) + pager();
}

/* ---------- render + data ---------- */
function render() {
  $('#root').innerHTML = S.user ? shell() : authView();
  if (S.user) renderContent();
}
function renderContent() {
  const el = $('#content'); if (!el) return;
  el.innerHTML = content();
  if (S.tab === 'form') updateCalc();
}
async function loadTab() {
  const t = S.tab;
  if (t === 'form') { S.state = 'ok'; return renderContent(); }
  S.state = 'loading'; renderContent();
  const paging = `page=${S.page}&size=${C.PAGE_SIZE}`;
  try {
    if (t === 'market') { const p = new URLSearchParams({page:S.page,size:C.PAGE_SIZE}); if (S.q) p.set('q', S.q); if (S.type !== 'ALL') p.set('propertyType', S.type); S.data = norm(await api('/api/properties?' + p)); }
    else if (t === 'mine') S.data = norm(await api('/api/properties/my?' + paging));
    else if (t === 'pending') S.data = norm(await api('/api/admin/properties/pending?' + paging));
    else if (t === 'portfolio') S.data = norm(await api('/api/portfolio'));
    S.state = 'ok';
  } catch (e) { if (!S.user) return; S.state = 'error'; S.err = e.message; }
  if (S.tab === t) renderContent();
}
function setTab(t) { S.tab = t; S.page = 0; if (t !== 'form') S.edit = null; render(); loadTab(); }

/* ---------- property actions ---------- */
function updateCalc() {
  const f = $('#propForm'); if (!f) return;
  const u = Number(f.totalUnits.value), p = Number(f.pricePerUnit.value);
  $('#calc').textContent = u > 0 && p > 0 ? 'Total value: ' + inr(u * p) + ' (units × price)' : '';
}
async function saveProperty(f) {
  const v = n => f[n].value.trim(), units = parseInt(v('totalUnits'), 10), price = Number(v('pricePerUnit'));
  const err = !v('title') ? 'Enter a title.' : !v('address') ? 'Enter an address.' : !(units >= 1) ? 'Total units must be at least 1.' : !(price > 0) ? 'Price per unit must be more than 0.' : '';
  if (err) { $('#formErr').textContent = err; return; }
  const body = {title:v('title'),description:v('description'),address:v('address'),propertyType:v('propertyType'),totalUnits:units,pricePerUnit:price,totalValue:Math.round(units * price * 100) / 100};
  try {
    await api(S.edit ? '/api/properties/' + S.edit.id : '/api/properties', {method: S.edit ? 'PUT' : 'POST', body});
    toast(S.edit ? 'Changes saved' : 'Draft saved'); S.edit = null; setTab('mine');
  } catch (e) { $('#formErr').textContent = e.message; }
}
async function transition(path, ok, body) {
  try { await api(path, {method:'POST', body: body || {}}); toast(ok); closeModal(); loadTab(); }
  catch (e) { toast(e.message); }
}
async function viewProperty(id) {
  try {
    const p = await api('/api/properties/' + id);
    modal(`<h3>${esc(p.title)}</h3><span class="badge s-${esc(p.status)}">${esc(ST[p.status] || p.status)}</span>
<p>${esc(p.description) || '<span class="sub">No description.</span>'}</p>
<dl class="kv"><dt>Address</dt><dd>${esc(p.address)}</dd><dt>Type</dt><dd>${esc(cap(p.propertyType))}</dd><dt>Total value</dt><dd>${inr(p.totalValue)}</dd><dt>Price per unit</dt><dd>${inr(p.pricePerUnit)}</dd><dt>Units available</dt><dd>${p.availableUnits} of ${p.totalUnits}</dd></dl>
<div class="acts"><button class="btn ghost" data-act="close">Close</button>${S.user.role === 'INVESTOR' ? actions(p) : ''}</div>`);
  } catch (e) { toast(e.message); }
}
function rejectDialog(id) {
  modal(`<h3>Reject this property?</h3><p class="sub">The broker will see it as rejected. A reason is optional.</p>
<textarea id="reason" maxlength="500" placeholder="Reason (optional)" style="width:100%;padding:10px;border:1px solid var(--line);border-radius:10px;background:var(--card)"></textarea>
<div class="acts" style="margin-top:12px"><button class="btn bad" id="goReject">Reject property</button><button class="btn ghost" data-act="close">Cancel</button></div>`);
  $('#goReject').onclick = () => { const r = $('#reason').value.trim(); transition('/api/admin/properties/' + id + '/reject', 'Property rejected', r ? {reason:r} : {}); };
}
async function investDialog(id) {
  let p; try { p = await api('/api/properties/' + id); } catch (e) { return toast(e.message); }
  if (p.status !== 'APPROVED' || !(p.availableUnits > 0)) return toast('This property isn’t open for investing.');
  modal(`<h3>${esc(p.title)}</h3><div class="sub">${inr(p.pricePerUnit)} per unit · ${p.availableUnits} units left</div>
<label class="sub" style="display:block;margin-top:14px">Units to buy<input id="units" type="number" min="1" max="${p.availableUnits}" step="1" value="1" style="width:100%;padding:10px;border:1px solid var(--line);border-radius:10px;background:var(--card)"></label>
<div class="sum"><div class="row"><span>Cost</span><b id="cost"></b></div><div class="row"><span>Ownership</span><b id="own"></b></div></div>
<div class="err" id="invErr" role="alert"></div>
<div class="acts"><button class="btn" id="go">Confirm investment</button><button class="btn ghost" data-act="close">Cancel</button></div>`);
  const key = (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random());
  const upd = () => { const u = parseInt($('#units').value, 10) || 0; $('#cost').textContent = inr(u * p.pricePerUnit); $('#own').textContent = (u / p.totalUnits * 100).toFixed(2) + '%'; };
  $('#units').oninput = upd; upd();
  $('#go').onclick = async () => {
    const u = parseInt($('#units').value, 10);
    if (!(u >= 1) || u > p.availableUnits) return $('#invErr').textContent = 'Enter between 1 and ' + p.availableUnits + ' units.';
    try { await api('/api/properties/' + id + '/investments', {method:'POST', body:{units:u, idempotencyKey:key}}); toast('Invested ' + inr(u * p.pricePerUnit)); closeModal(); loadTab(); }
    catch (e) { $('#invErr').textContent = (e.status === 404 || e.status === 405) ? 'Investing isn’t available on the server yet.' : e.message; }
  };
}

/* ---------- events ---------- */
document.addEventListener('click', e => {
  const d = e.target.closest('button'); if (!d) return; const D = d.dataset;
  if (D.mode) { S.mode = D.mode; render(); }
  else if (D.tab) setTab(D.tab);
  else if (D.page) { S.page = +D.page; loadTab(); }
  else if (D.view) viewProperty(+D.view);
  else if (D.invest) { closeModal(); investDialog(+D.invest); }
  else if (D.submit) transition('/api/properties/' + D.submit + '/submit', 'Submitted for approval');
  else if (D.approve) transition('/api/admin/properties/' + D.approve + '/approve', 'Property approved and now visible to investors');
  else if (D.reject) rejectDialog(+D.reject);
  else if (D.edit) { S.edit = S.data.items.find(p => p.id == D.edit); S.tab = 'form'; render(); loadTab(); }
  else if (D.act === 'cancelEdit') setTab('mine');
  else if (D.act === 'retry') loadTab();
  else if (D.act === 'close') closeModal();
  else if (D.act === 'logout') logout();
  else if (D.act === 'theme') { const r = document.documentElement; r.dataset.theme = (r.dataset.theme || (matchMedia('(prefers-color-scheme:dark)').matches ? 'dark' : 'light')) === 'dark' ? 'light' : 'dark'; }
});
document.addEventListener('submit', async e => {
  e.preventDefault(); const f = e.target;
  if (f.id === 'propForm') return saveProperty(f);
  if (f.id !== 'authForm') return;
  const reg = S.mode === 'register', v = n => f[n] ? f[n].value.trim() : '', pw = f.password.value, err = $('#authErr');
  if (reg && !v('name')) return err.textContent = 'Enter your name.';
  if (!/^\S+@\S+\.\S+$/.test(v('email'))) return err.textContent = 'Enter a valid email address.';
  if (!pw || (reg && pw.length < 8)) return err.textContent = reg ? 'Password must be at least 8 characters.' : 'Enter your password.';
  err.textContent = '';
  try {
    const r = await api(reg ? '/api/auth/register' : '/api/auth/login', {method:'POST', body: reg ? {name:v('name'),email:v('email'),password:pw,role:v('role')} : {email:v('email'),password:pw}});
    S.token = r.token; S.user = r.user; saveSession(); S.tab = DEFAULT_TAB[S.user.role]; S.page = 0; render(); loadTab();
  } catch (x) { err.textContent = x.message; }
});
let timer;
document.addEventListener('input', e => {
  if (e.target.id === 'q') { clearTimeout(timer); timer = setTimeout(() => { S.q = e.target.value.trim(); S.page = 0; loadTab(); }, 350); }
  if (e.target.closest('#propForm')) updateCalc();
});
document.addEventListener('change', e => {
  if (e.target.id === 'type') { S.type = e.target.value; S.page = 0; loadTab(); }
  if (e.target.id === 'sort') { S.sort = e.target.value; renderContent(); }
});
document.addEventListener('keydown', e => { if (e.key === 'Escape') closeModal(); });

(async function boot() {
  loadSession();
  if (S.token) { try { S.user = await api('/api/users/me'); } catch (e) { S.token = null; saveSession(); } }
  if (S.user) S.tab = DEFAULT_TAB[S.user.role];
  render(); if (S.user) loadTab();
})();
