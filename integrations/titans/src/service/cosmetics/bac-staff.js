const field = id => document.getElementById(id);
let page = 1;
let currentCase = null;
let revision = 0;
const labels = new Map([
  ['ban', 'Sperre'], ['unban', 'Aufhebung'], ['appeal', 'Einspruch'], ['note', 'Fallnotiz'],
  ['appeal-accepted', 'Einspruch angenommen'], ['appeal-denied', 'Einspruch abgelehnt'],
]);

async function request(path, body) {
  const headers = body === undefined ? {} : { 'Content-Type': 'application/json', 'X-BAC-Staff': '1' };
  const result = await fetch(path, { method: body === undefined ? 'GET' : 'POST',
    headers, credentials: 'same-origin', redirect: 'error', body: JSON.stringify(body) });
  if (!result.ok) {
    if (result.status === 401 || result.status === 403) showSignedOut();
    const data = await result.json().catch(() => ({}));
    throw Error(data.error ?? 'BAC-Dienst momentan nicht verfügbar.');
  }
  return result.json();
}

function showSignedOut() {
  revision++;
  page = 1;
  currentCase = null;
  field('workspace').hidden = true;
  field('case-panel').hidden = true;
  field('history').replaceChildren();
  field('case-events').replaceChildren();
  field('case-id').textContent = '';
  field('message').value = '';
  field('sign-in').hidden = false;
  field('sign-out').hidden = true;
}

function eventText(event) {
  return `${labels.get(event.action) ?? event.action} · ${new Date(event.at).toLocaleString('de-DE')}`;
}

async function overview() {
  const expected = revision;
  const data = await request(`./overview?page=${page}`);
  if (expected !== revision) return;
  field('sign-in').hidden = true;
  field('sign-out').hidden = false;
  field('workspace').hidden = false;
  field('overview').textContent = `${data.activeBans} aktive Sperren · ${data.pendingAppeals} offene Einsprüche · ${data.total} Einträge`;
  field('previous').disabled = page <= 1;
  field('next').disabled = page * 50 >= data.total;
  field('history').replaceChildren(...data.events.map(event => {
    const item = document.createElement('li');
    const button = document.createElement('button');
    button.textContent = eventText(event);
    button.onclick = () => loadCase(event.caseId).catch(showError);
    item.append(button, document.createTextNode(' ' + event.uuid));
    return item;
  }));
}

async function loadCase(id) {
  const expected = ++revision;
  currentCase = null;
  field('case-panel').hidden = true;
  const data = await request('./case/' + encodeURIComponent(id));
  if (expected !== revision) return;
  currentCase = id;
  field('case-panel').hidden = false;
  field('case-id').textContent = id;
  field('case-events').replaceChildren(...data.events.map(event => {
    const item = document.createElement('li');
    item.textContent = eventText(event) + (event.reason || event.message ? ' · ' + (event.reason ?? event.message) : '');
    return item;
  }));
}

function showError(error) { field('status').textContent = error.message; }
async function openDashboard() {
  await overview();
  const caseId = new URLSearchParams(location.hash.slice(1)).get('case');
  if (caseId && /^[a-f0-9-]{36}$/.test(caseId)) await loadCase(caseId);
}
field('sign-in').onsubmit = async event => {
  event.preventDefault();
  const code = field('code').value.trim();
  field('code').value = '';
  try { await request('./session', { code }); await openDashboard(); field('status').textContent = ''; }
  catch (error) { showError(error); }
};
field('sign-out').onclick = async () => {
  showSignedOut();
  try { await request('./sign-out', {}); field('status').textContent = 'Abgemeldet.'; }
  catch (error) { showError(error); }
};
field('previous').onclick = () => { if (page > 1) { page--; revision++; overview().catch(showError); } };
field('next').onclick = () => { page++; revision++; overview().catch(showError); };
field('annotation').onsubmit = async event => {
  event.preventDefault();
  const caseId = currentCase;
  if (!caseId) return;
  const expected = revision;
  try {
    await request('./annotation', { caseId, action: field('action').value, message: field('message').value });
    if (expected !== revision) return;
    field('message').value = '';
    await loadCase(caseId);
    await overview();
    field('status').textContent = 'Gespeichert.';
  } catch (error) { showError(error); }
};
openDashboard().catch(() => {});
