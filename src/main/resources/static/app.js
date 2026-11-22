const SLOTS = ['MORNING', 'AFTERNOON', 'EVENING'];
const app = document.getElementById('app');
let session = JSON.parse(localStorage.getItem('servesync') || 'null');
let services = [], tab = null, regRole = 'CUSTOMER';

const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const form = e => { e.preventDefault(); return new FormData(e.target); };
const fmt = t => t ? new Date(t).toLocaleString([], {dateStyle:'medium', timeStyle:'short'}) : '–';
const badge = (s, cls) => `<span class="badge ${cls || ({COMPLETED:'ok',VERIFIED:'ok',PAID:'ok',ACCEPTED:'ok',CANCELLED:'bad',REJECTED:'bad',NO_WORKER_AVAILABLE:'bad',PENDING:'new'}[s] || '')}">${esc(String(s).replace(/_/g,' '))}</span>`;
const btn = (label, fn, cls = '') => `<button class="btn ${cls}" onclick="${fn}">${label}</button>`;

function toast(msg, bad) {
  const t = document.getElementById('toast');
  t.textContent = msg; t.className = 'show' + (bad ? ' bad' : '');
  clearTimeout(toast.t); toast.t = setTimeout(() => t.className = '', 3800);
}

async function api(path, method = 'GET', body) {
  const res = await fetch('/api' + path, {
    method,
    headers: {'Content-Type': 'application/json', ...(session ? {Authorization: 'Bearer ' + session.token} : {})},
    body: body ? JSON.stringify(body) : undefined
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    if (res.status === 401 && session) { setSession(null); render(); }
    throw new Error(data.message || 'Something went wrong');
  }
  return data;
}

function setSession(s) {
  session = s;
  s ? localStorage.setItem('servesync', JSON.stringify(s)) : localStorage.removeItem('servesync');
  tab = null;
}
function logout() { setSession(null); render(); }
function go(t) { tab = t; render(); }
const tabs = (list, active) => `<div class="tabs">${list.map(([k, l]) => `<button class="${k === active ? 'on' : ''}" onclick="go('${k}')">${l}</button>`).join('')}</div>`;

async function render() {
  document.getElementById('nav').innerHTML = session
    ? `<span>${esc(session.name)} (${session.role.toLowerCase()})</span><button onclick="logout()">Log out</button>` : '';
  try {
    services = await api('/services');
    if (!session) return viewPublic();
    if (session.role === 'CUSTOMER') return await viewCustomer();
    if (session.role === 'WORKER') return await viewWorker();
    return await viewAdmin();
  } catch (e) { toast(e.message, true); }
}

/* ---------------- public: login + register ---------------- */
function viewPublic() {
  app.innerHTML = `
  <section class="hero"><h1>Find a verified cooperative worker you can rely on.</h1>
  <p>Tell us what you need and when. SERVESYNC filters verified, available workers near you and ranks them on skill, reliability, distance and availability – with the reasons shown.</p></section>
  <div class="grid2">
    <div class="card"><h2>Log in</h2>
      <form onsubmit="doLogin(event)">
        <label>I am a<select name="role"><option value="CUSTOMER">Customer</option><option value="WORKER">Worker</option><option value="ADMIN">Cooperative admin</option></select></label>
        <label>Phone number or admin username<input name="identifier" required></label>
        <label>Password<input type="password" name="password" required></label>
        <button class="btn">Log in</button>
      </form>
      <p class="muted small">Demo accounts: customer 9000000001 / customer123 · worker 9100000001 / worker123 · admin / admin123</p>
    </div>
    <div class="card"><h2>Create an account</h2>
      <div class="seg"><button class="${regRole === 'CUSTOMER' ? 'on' : ''}" onclick="setReg('CUSTOMER')">Customer</button><button class="${regRole === 'WORKER' ? 'on' : ''}" onclick="setReg('WORKER')">Worker</button></div>
      ${regForm()}
    </div>
  </div>`;
}
function setReg(r) { regRole = r; viewPublic(); }
function regForm() {
  const common = `<label>Full name<input name="name" required></label><label>Phone (10 digits)<input name="phone" required pattern="\\d{10}"></label><label>Password (min 6)<input type="password" name="password" required minlength="6"></label>`;
  if (regRole === 'CUSTOMER') return `<form onsubmit="doRegister(event)">${common}<label>Your area / town<input name="area"></label><button class="btn">Create customer account</button></form>`;
  return `<form onsubmit="doRegister(event)">${common}
    <label>Skill<select name="skill">${services.map(s => `<option>${esc(s.name)}</option>`).join('')}</select></label>
    <label>Years of experience<input type="number" name="experienceYears" min="0" value="1" required></label>
    <label>Service areas (comma separated)<input name="serviceArea" placeholder="Erode, Perundurai" required></label>
    <div class="checks">Availability: ${SLOTS.map(s => `<label><input type="checkbox" name="av" value="${s}" checked>${s.toLowerCase()}</label>`).join('')}</div>
    <label>Training, qualification or experience notes (certificates are optional)<textarea name="qualificationNotes"></textarea></label>
    <button class="btn">Register as worker</button></form>`;
}
async function doLogin(e) {
  const d = Object.fromEntries(form(e));
  try { setSession(await api('/auth/login', 'POST', d)); render(); } catch (err) { toast(err.message, true); }
}
async function doRegister(e) {
  const f = form(e), d = Object.fromEntries(f);
  try {
    if (regRole === 'CUSTOMER') { await api('/auth/register/customer', 'POST', d); toast('Account created. Please log in.'); }
    else {
      d.availability = f.getAll('av').join(','); delete d.av; d.experienceYears = +d.experienceYears;
      await api('/auth/register/worker', 'POST', d);
      toast('Registered. Status is PENDING until the cooperative admin verifies you.');
    }
    e.target.reset();
  } catch (err) { toast(err.message, true); }
}

/* ---------------- shared booking card ---------------- */
const FLOW = ['BOOKED', 'ACCEPTED', 'IN_PROGRESS', 'COMPLETED'];
function bookingCard(b) {
  const idx = FLOW.indexOf(b.status), R = session.role;
  const track = b.status === 'CANCELLED' ? badge('CANCELLED')
    : `<div class="track">${FLOW.map((s, i) => `<span class="${i <= idx ? 'done' : ''}">${s.replace('_', ' ').toLowerCase()}</span>`).join('')}</div>`;
  let act = '';
  if (R === 'CUSTOMER') {
    if (['BOOKED', 'ACCEPTED'].includes(b.status)) act += btn('Cancel booking', `act(${b.id},'cancel')`, 'ghost');
    if (b.status === 'IN_PROGRESS' && b.workerMarkedComplete) act += btn('Confirm job is complete', `act(${b.id},'confirm')`, 'go');
    if (b.status !== 'CANCELLED' && b.paymentStatus === 'PENDING') act += btn('Mark as paid', `act(${b.id},'pay')`, 'ghost');
    if (b.status === 'COMPLETED' && !b.feedbackGiven) act += feedbackForm(b.id);
  } else {
    if (b.status === 'BOOKED') act += btn('Accept job', `act(${b.id},'accept')`, 'go') + btn('Reject', `act(${b.id},'reject')`, 'ghost');
    if (b.status === 'ACCEPTED') act += btn('Start job', `act(${b.id},'start')`) + btn('Cancel (counts against reliability)', `act(${b.id},'cancel')`, 'ghost');
    if (b.status === 'IN_PROGRESS' && !b.workerMarkedComplete) act += btn('Complete job', `act(${b.id},'complete')`, 'go');
    if (b.status === 'IN_PROGRESS' && b.workerMarkedComplete) act += `<p class="muted small">Waiting for the customer to confirm completion.</p>`;
  }
  const who = R === 'CUSTOMER'
    ? `<div><span>Worker:</span> ${esc(b.workerName)} (${esc(b.workerPhone)})</div>`
    : `<div><span>Customer:</span> ${esc(b.customerName)} (${esc(b.customerPhone)})</div>`;
  return `<div class="card"><div class="row"><b>Booking #${b.id} · ${esc(b.serviceName)}</b><span>${badge(b.status)} ${badge('Payment ' + b.paymentStatus, b.paymentStatus === 'PAID' ? 'ok' : 'new')}</span></div>
    ${track}
    <div class="kv">${who}<div><span>When:</span> ${esc(b.serviceDate)}, ${esc(b.preferredTime.toLowerCase())}</div><div><span>Where:</span> ${esc(b.location)}</div>
    <div><span>Request:</span> ${esc(b.requestCode || '–')}</div><div><span>Due by:</span> ${fmt(b.scheduledCompletion)}</div>
    <div><span>Completed at:</span> ${fmt(b.actualCompletion)} ${b.onTime == null ? '' : b.onTime ? badge('on time', 'ok') : badge('late', 'bad')}</div></div>
    ${b.description ? `<p class="muted small">${esc(b.description)}</p>` : ''}${act}</div>`;
}
async function act(id, action) {
  try { await api(`/bookings/${id}/${action}`, 'POST'); toast('Done'); render(); } catch (e) { toast(e.message, true); }
}
const rate = n => `<select name="${n}">${[5,4,3,2,1].map(v => `<option>${v}</option>`).join('')}</select>`;
function feedbackForm(id) {
  return `<details><summary>Rate this service</summary><form onsubmit="sendFeedback(event,${id})">
    <label>Overall rating (1–5)${rate('overallRating')}</label><label>Worker behaviour (1–5)${rate('workerBehaviour')}</label><label>Service quality (1–5)${rate('serviceQuality')}</label>
    <label>Was the worker on time?<select name="onTime"><option value="true">Yes</option><option value="false">No</option></select></label>
    <label>Was the work completed properly?<select name="completedProperly"><option value="true">Yes</option><option value="false">No</option></select></label>
    <label>Comments (optional)<textarea name="comments"></textarea></label><button class="btn">Submit feedback</button></form></details>`;
}
async function sendFeedback(e, id) {
  const d = Object.fromEntries(form(e));
  ['overallRating', 'workerBehaviour', 'serviceQuality'].forEach(k => d[k] = +d[k]);
  d.onTime = d.onTime === 'true'; d.completedProperly = d.completedProperly === 'true';
  try { await api(`/bookings/${id}/feedback`, 'POST', d); toast('Thanks! Feedback saved and reliability updated.'); render(); } catch (err) { toast(err.message, true); }
}

/* ---------------- customer ---------------- */
async function viewCustomer() {
  tab = tab || 'new';
  let body = '';
  if (tab === 'new') body = newRequestForm();
  else if (tab === 'requests') body = await requestsHtml();
  else body = await bookingsHtml();
  app.innerHTML = `<h2>Hello, ${esc(session.name)}</h2>${tabs([['new', 'New request'], ['requests', 'My requests'], ['bookings', 'My bookings']], tab)}${body}`;
}
function newRequestForm() {
  const today = new Date().toISOString().slice(0, 10);
  return `<div class="card"><h3>What do you need?</h3><form onsubmit="submitRequest(event)">
    <label>Service<select name="serviceName">${services.map(s => `<option>${esc(s.name)}</option>`).join('')}</select></label>
    <label>Describe the problem<textarea name="description" required></textarea></label>
    <label>Location (area / town)<input name="location" required placeholder="Erode"></label>
    <div class="grid2"><label>Date<input type="date" name="serviceDate" min="${today}" value="${today}" required></label>
    <label>Preferred time<select name="preferredTime">${SLOTS.map(s => `<option value="${s}">${s.toLowerCase()}</option>`).join('')}</select></label></div>
    <button class="btn">Find workers</button></form></div>`;
}
async function submitRequest(e) {
  const d = Object.fromEntries(form(e));
  try { const r = await api('/requests', 'POST', d); toast('Request ' + r.request.code + ' created'); tab = 'requests'; render(); } catch (err) { toast(err.message, true); }
}
const bar = (l, v) => `<div class="bar"><span>${l}</span><i><b style="width:${v}%"></b></i><em>${v}</em></div>`;
function candCard(c, rid, i) {
  const rel = c.reliability == null ? badge('Reliability: not rated yet', 'new') : badge('Reliability ' + c.reliability + '/100', 'ok');
  return `<div class="cand ${i === 0 ? 'top' : ''}"><div class="row"><div><b>${esc(c.name)}</b> ${i === 0 ? badge('Recommended', 'ok') : ''} ${c.opportunitySlot ? badge('Opportunity slot', 'new') : ''}
    <div class="muted small">${esc(c.skill)}, ${c.experienceYears} yrs, serves ${esc(c.serviceArea)}</div></div><div class="score">${c.matchScore}<small>match score</small></div></div>
    ${rel}${bar('Skill', c.skillScore)}${bar('Distance', c.distanceScore)}${bar('Availability', c.availabilityScore)}
    <p class="small muted">${esc(c.explanation)}</p>${btn(i === 0 ? 'Book recommended worker' : 'Book this worker', `book(${rid},${c.workerId})`, i === 0 ? '' : 'ghost')}</div>`;
}
async function book(rid, wid) {
  try { await api('/bookings', 'POST', {requestId: rid, workerId: wid}); toast('Booked. Waiting for the worker to accept.'); tab = 'bookings'; render(); } catch (e) { toast(e.message, true); }
}
async function requestsHtml() {
  const list = await api('/requests/mine');
  if (!list.length) return `<div class="card">No requests yet. Create one in "New request".</div>`;
  return list.map(({request: r, recommendations}) => `<div class="card"><div class="row"><b>${esc(r.code)} · ${esc(r.serviceName)}</b>${badge(r.status)}</div>
    <p class="small muted">${esc(r.serviceDate)}, ${esc(r.preferredTime.toLowerCase())}, ${esc(r.location)}<br>${esc(r.description)}</p>
    ${r.status === 'MATCHED' ? `<h4>Ranked workers</h4>${recommendations.map((c, i) => candCard(c, r.id, i)).join('')}` : ''}
    ${r.status === 'NO_WORKER_AVAILABLE' ? `<p class="warn-text">No eligible worker is available. Try another date, time or location.</p>` : ''}</div>`).join('');
}
async function bookingsHtml() {
  const list = await api('/bookings/mine');
  return list.length ? list.map(bookingCard).join('') : `<div class="card">No bookings yet.</div>`;
}

/* ---------------- worker ---------------- */
async function viewWorker() {
  tab = tab || 'jobs';
  let body = '';
  if (tab === 'profile') body = await workerProfile();
  else { const l = await api('/bookings/mine'); body = l.length ? l.map(bookingCard).join('') : `<div class="card">No job requests yet.</div>`; }
  app.innerHTML = `<h2>Hello, ${esc(session.name)}</h2>${tabs([['jobs', 'My jobs'], ['profile', 'Profile & availability']], tab)}${body}`;
}
async function workerProfile() {
  const {worker: w, feedback} = await api('/worker/me');
  const av = (w.availability || '').split(',');
  return `<div class="card"><div class="row"><h3>${esc(w.name)} · ${esc(w.skill)}</h3>${badge(w.verificationStatus)}</div>
    ${w.verificationStatus === 'PENDING' ? `<p class="muted">Waiting for admin verification. You can receive jobs once verified.</p>` : ''}
    ${w.verificationStatus === 'REJECTED' ? `<p class="warn-text">Your verification was rejected. Contact your cooperative admin.</p>` : ''}
    <div class="kv"><div><span>Reliability:</span> <b>${w.reliabilityScore == null ? 'NOT RATED YET' : w.reliabilityScore + ' / 100'}</b></div><div><span>Completed jobs:</span> ${w.completedJobs}</div><div><span>Cancelled after accepting:</span> ${w.cancelledJobs}</div></div></div>
    <div class="card"><h3>Availability</h3><form onsubmit="saveProfile(event)">
      <label>Service areas (comma separated)<input name="serviceArea" value="${esc(w.serviceArea)}"></label>
      <label>Years of experience<input type="number" min="0" name="experienceYears" value="${w.experienceYears}"></label>
      <div class="checks">${SLOTS.map(s => `<label><input type="checkbox" name="av" value="${s}" ${av.includes(s) ? 'checked' : ''}>${s.toLowerCase()}</label>`).join('')}</div>
      <div class="checks"><label><input type="checkbox" name="available" ${w.available ? 'checked' : ''}>Accepting new jobs</label></div>
      <button class="btn">Save</button></form></div>
    <div class="card"><h3>Recent feedback</h3>${feedback.length ? feedback.map(f => `<p class="small"><b>${f.overallRating}/5</b> overall · behaviour ${f.workerBehaviour}/5 · quality ${f.serviceQuality}/5 · ${f.onTime ? 'on time' : 'late'}${f.comments ? ' · ' + esc(f.comments) : ''}</p>`).join('') : '<p class="muted">No feedback yet. Reliability is generated after your first completed, rated job.</p>'}</div>`;
}
async function saveProfile(e) {
  const f = form(e);
  const body = {serviceArea: f.get('serviceArea'), experienceYears: +f.get('experienceYears'), availability: f.getAll('av').join(','), available: f.has('available')};
  try { await api('/worker/me', 'PUT', body); toast('Profile saved'); render(); } catch (err) { toast(err.message, true); }
}

/* ---------------- admin ---------------- */
async function viewAdmin() {
  tab = tab || 'dash';
  let body = '';
  if (tab === 'dash') body = await adminDash();
  else if (tab === 'workers') body = await adminWorkers();
  else if (tab === 'services') body = adminServices();
  else body = await adminBookings();
  app.innerHTML = `<h2>Cooperative dashboard</h2>${tabs([['dash', 'Overview'], ['workers', 'Workers'], ['services', 'Services'], ['bookings', 'Bookings']], tab)}${body}`;
}
async function adminDash() {
  const d = await api('/admin/dashboard');
  const t = [['Workers', d.workersTotal], ['Awaiting verification', d.workersPending], ['Verified', d.workersVerified], ['Verified, not rated yet', d.workersNotRated],
    ['Customers', d.customersTotal], ['Requests', d.requestsTotal], ['Bookings', d.bookingsTotal], ['Completed', d.completed], ['Paid', d.paid],
    ['Average rating', d.avgRating], ['Bookings to new workers', d.opportunitySharePercent + '%']];
  return `<div class="tiles">${t.map(([l, v]) => `<div class="tile"><b>${v}</b><span>${l}</span></div>`).join('')}</div>
    <div class="card"><h3>Bookings by status</h3>${Object.entries(d.bookingsByStatus).map(([k, v]) => `${badge(k)} ${v} `).join('') || '<span class="muted">None yet</span>'}</div>
    <div class="card"><h3>Opportunity distribution</h3><div class="tablewrap"><table><tr><th>Worker</th><th>Skill</th><th>Reliability</th><th>Bookings</th><th>Completed</th><th>Cancelled</th></tr>
    ${d.opportunityDistribution.map(r => `<tr><td>${esc(r.name)} ${r.newWorker ? badge('new', 'new') : ''}</td><td>${esc(r.skill)}</td><td>${esc(r.reliability)}</td><td>${r.bookings}</td><td>${r.completed}</td><td>${r.cancelled}</td></tr>`).join('')}</table></div></div>`;
}
async function adminWorkers() {
  const list = await api('/admin/workers');
  return `<div class="card tablewrap"><table><tr><th>Worker</th><th>Skill</th><th>Experience</th><th>Areas</th><th>Notes</th><th>Status</th><th>Reliability</th><th></th></tr>
  ${list.map(w => `<tr><td>${esc(w.name)}<br><span class="muted small">${esc(w.phone)}</span></td><td>${esc(w.skill)}</td><td>${w.experienceYears} yrs</td><td>${esc(w.serviceArea)}</td><td class="small">${esc(w.qualificationNotes || '–')}</td>
  <td>${badge(w.verificationStatus)}</td><td>${esc(w.reliabilityLabel)}</td><td>${w.verificationStatus !== 'VERIFIED' ? btn('Verify', `setStatus(${w.id},'VERIFIED')`, 'go') : ''}${w.verificationStatus !== 'REJECTED' ? btn('Reject', `setStatus(${w.id},'REJECTED')`, 'ghost') : ''}</td></tr>`).join('')}</table></div>`;
}
async function setStatus(id, v) {
  try { await api(`/admin/workers/${id}/status?value=${v}`, 'POST'); toast('Worker ' + v.toLowerCase()); render(); } catch (e) { toast(e.message, true); }
}
function adminServices() {
  return `<div class="grid2"><div class="card"><h3>Service categories</h3>${services.map(s => `<div class="row"><span>${esc(s.name)} <span class="muted small">${esc(s.description || '')}</span></span>${btn('Remove', `delService(${s.id})`, 'ghost')}</div>`).join('')}</div>
  <div class="card"><h3>Add a service</h3><form onsubmit="addService(event)"><label>Name<input name="name" required></label><label>Description<input name="description"></label><button class="btn">Add service</button></form></div></div>`;
}
async function addService(e) {
  const d = Object.fromEntries(form(e));
  try { await api('/admin/services', 'POST', d); toast('Service added'); render(); } catch (err) { toast(err.message, true); }
}
async function delService(id) {
  try { await api('/admin/services/' + id, 'DELETE'); toast('Service removed'); render(); } catch (e) { toast(e.message, true); }
}
async function adminBookings() {
  const list = await api('/admin/bookings');
  return `<div class="card tablewrap"><table><tr><th>#</th><th>Service</th><th>Customer</th><th>Worker</th><th>When</th><th>Status</th><th>Payment</th><th>On time</th></tr>
  ${list.map(b => `<tr><td>${b.id}</td><td>${esc(b.serviceName)}</td><td>${esc(b.customerName)}</td><td>${esc(b.workerName)}${b.opportunityBooking ? ' ' + badge('new', 'new') : ''}</td><td>${esc(b.serviceDate)} ${esc(b.preferredTime.toLowerCase())}</td><td>${badge(b.status)}</td><td>${esc(b.paymentStatus)}</td><td>${b.onTime == null ? '–' : b.onTime ? 'Yes' : 'No'}</td></tr>`).join('')}</table></div>`;
}

render();
