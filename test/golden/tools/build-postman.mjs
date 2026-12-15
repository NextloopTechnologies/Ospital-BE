// Builds the Postman collection and environment from contracts/openapi.yaml and the recorded traffic.
// The OpenAPI contract is the source of truth; never edit the collection by hand, regenerate it.
//   node test/golden/tools/build-postman.mjs
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..', '..', '..');
const recDir = path.join(root, 'test', 'golden', 'recordings');
const outDir = path.join(root, 'contracts', 'postman');
const tmp = path.join(os.tmpdir(), `ospital-postman-${process.pid}.json`);
fs.mkdirSync(outDir, { recursive: true });

execFileSync('npx', ['--yes', 'openapi-to-postmanv2', '-s', path.join(root, 'contracts', 'openapi.yaml'), '-o', tmp, '-p',
  '-O', 'folderStrategy=Tags,requestParametersResolution=Example,exampleParametersResolution=Example'], { stdio: 'ignore', shell: process.platform === 'win32' });
const col = JSON.parse(fs.readFileSync(tmp, 'utf8'));
fs.rmSync(tmp, { force: true });

// ---- recordings grouped by method + path template -------------------------------------------
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const toTemplate = (p) => p.replace(/\/[0-9a-f]{8}-[0-9a-f-]{27}/gi, '/{p}').replace(/\/CLM-\d+/g, '/{p}');
const recs = {};
for (const f of fs.readdirSync(recDir).filter((x) => /^\d{3}-/.test(x)).sort()) {
  const r = JSON.parse(fs.readFileSync(path.join(recDir, f), 'utf8'));
  (recs[`${r.request.method} ${toTemplate('/v1' + r.request.path)}`] ??= []).push(r);
}

// ---- variable naming --------------------------------------------------------------------------
const singular = { users: 'user', patients: 'patient', claims: 'claim', leads: 'lead', enhancements: 'enhancement', queries: 'query', comments: 'comment', notifications: 'notification' };
const varFor = (segs, key) => (key === 'id' ? `${singular[segs[1]] ?? segs[1]}Id` : key);
const bodyVars = { patientId: 'patientId', insuranceRequestId: 'claimId', enhancementId: 'enhancementId', hospitalId: 'hospitalId', assignedTo: 'userId', hospitalUserId: 'hospitalId' };
const collectionVars = new Set(['refNumber', 'claimId', 'fileKey', 'userId', 'patientId', 'hospitalId', 'enhancementId', 'queryId', 'leadId']);

const sanitize = (v) => JSON.parse(JSON.stringify(v, (k, x) => {
  if (x === '{{TEST_PASSWORD}}') return '{{password}}';
  if (x === '{{LEADS_KEY}}') return '{{leadsKey}}';
  if (k === 'email' && x === 'admin@larisha.test') return '{{email}}';
  if (typeof x === 'string' && k && bodyVars[k] && uuid.test(x)) return `{{${bodyVars[k]}}}`;
  if (typeof x === 'string' && /^(claims|profiles|hospitals)\/.+\.(webp|pdf|png|xlsx|jpg)$/i.test(x) && k === 'fileName') return '{{fileKey}}';
  return x;
}));
// shrink a response body so every line of the file stays short
function shrink(b) {
  if (Array.isArray(b)) return b.slice(0, 1).map(shrink);
  if (b && typeof b === 'object') return Object.fromEntries(Object.entries(b).map(([k, v]) => [k, shrink(v)]));
  return b;
}
function cut(b, depth) {
  if (depth === 0 && b && typeof b === 'object') return Array.isArray(b) ? ['...'] : { '...': 'omitted' };
  if (Array.isArray(b)) return b.slice(0, 1).map((x) => cut(x, depth - 1));
  if (b && typeof b === 'object') return Object.fromEntries(Object.entries(b).map(([k, v]) => [k, cut(v, depth - 1)]));
  return b;
}
const fit = (b) => { for (const d of [9, 3, 2, 1]) { const t = JSON.stringify(cut(b, d), null, 2); if (t.length < 900) return t; } return null; };
const reason = { 200: 'OK', 201: 'Created', 400: 'Bad Request', 401: 'Unauthorized', 403: 'Forbidden', 404: 'Not Found', 413: 'Payload Too Large', 500: 'Internal Server Error' };

// PoC bodies adjusted for the decided differences of the Java service, so examples never mislead
const MONEY = new Set(['settlementAmount', 'actualQuotedAmount', 'totalBill', 'totalApproval', 'tds', 'deduction', 'provisionalAmount']);
function javaBody(opKey, status, body) {
  if (opKey === 'DELETE /v1/file/bulkDelete' && status === 200) return { deletedFiles: ['claims/report_5c2f0a3e-8f0e-4c6e-9d51-0d7a1d6a7e11.pdf'] };
  return JSON.parse(JSON.stringify(body), (k, v) => (MONEY.has(k) && typeof v === 'string' && /^-?\d+(\.\d+)?$/.test(v) ? Number(v).toFixed(2) : v));
}

const idSetters = {
  'POST /v1/auth/login': "const j = pm.response.json(); pm.collectionVariables.set('token', j.access_token); if (j.user) { pm.collectionVariables.set('userId', j.user.id); if (j.user.hospitalId) pm.collectionVariables.set('hospitalId', j.user.hospitalId); }",
  'POST /v1/users': "const j = pm.response.json(); pm.collectionVariables.set('userId', j.id); if (j.role === 'HOSPITAL') pm.collectionVariables.set('hospitalId', j.id);",
  'POST /v1/patients': "pm.collectionVariables.set('patientId', pm.response.json().id);",
  'POST /v1/claims': "const j = pm.response.json(); pm.collectionVariables.set('claimId', j.id); pm.collectionVariables.set('refNumber', j.refNumber);",
  'POST /v1/enhancements': "pm.collectionVariables.set('enhancementId', pm.response.json().id);",
  'POST /v1/queries': "pm.collectionVariables.set('queryId', pm.response.json().id);",
  'POST /v1/leads': "pm.collectionVariables.set('leadId', pm.response.json().id);",
  'POST /v1/file/upload': "pm.collectionVariables.set('fileKey', pm.response.json().key);",
  'POST /v1/file/bulkUpload': "pm.collectionVariables.set('fileKey', pm.response.json()[0].key);",
};

let items = 0, withExamples = 0;
for (const folder of col.item) {
  for (const it of folder.item) {
    items++;
    const rq = it.request;
    const segs = rq.url.path.map((s) => (s.startsWith(':') ? '{p}' : s));
    const keyTpl = `${rq.method} /${segs.join('/')}`;
    const opKey = `${rq.method} /${rq.url.path.map((s) => (s.startsWith(':') ? `{${s.slice(1)}}` : s)).join('/')}`;
    const group = recs[keyTpl] ?? [];
    const firstOk = group.find((r) => r.response.status < 300);
    const usable = group.filter((r) => r.response.status !== 500);

    // path variables -> collection variables named by resource
    for (const v of rq.url.variable ?? []) {
      const name = varFor(rq.url.path, v.key);
      v.value = `{{${name}}}`;
      collectionVars.add(name);
    }
    // query: only the parameters seen in a successful recording are enabled
    const okQuery = firstOk?.request.query ?? {};
    rq.url.query = (rq.url.query ?? []).map((q) => (q.key in okQuery ? { ...q, value: String(okQuery[q.key]), disabled: false } : { ...q, disabled: true }));
    // body from the recorded request
    if (firstOk?.request.json && rq.body?.mode === 'raw') rq.body.raw = JSON.stringify(sanitize(firstOk.request.json), null, 2);
    if (opKey === 'POST /v1/auth/login' && rq.body?.raw) rq.body.raw = rq.body.raw.replace(/"email": "[^"]+"/, '"email": "{{email}}"');
    if (rq.body?.mode === 'formdata') { /* upload: pick the file in Postman; folder is documented in the contract */ }
    // headers and auth
    const open = ['POST /v1/auth/login', 'POST /v1/leads', 'GET /actuator/health', 'GET /v1/system/info'].includes(opKey);
    rq.auth = open ? { type: 'noauth' } : null;
    rq.header = (rq.header ?? []).map((h) => (h.key === 'x-leads-key' ? { ...h, value: '{{leadsKey}}' } : h));
    // test script
    const setter = idSetters[opKey];
    it.event = [{ listen: 'test', script: { type: 'text/javascript', exec: [
      `pm.test('status is 2xx', () => pm.expect(pm.response.code).to.be.within(200, 299));`,
      ...(setter ? [`if (pm.response.code < 300) { ${setter} }`] : []),
    ] } }];
    // saved examples from real traffic: first success plus up to two distinct errors
    const picks = [];
    if (firstOk) picks.push(firstOk);
    for (const r of usable.filter((x) => x.response.status >= 400)) {
      if (picks.length >= 3) break;
      if (!picks.some((p) => p.response.status === r.response.status)) picks.push(r);
    }
    it.response = picks.map((r) => {
      const body = fit(javaBody(opKey, r.response.status, r.response.body)) ?? '{}';
      return { name: `${r.response.status} ${r.name}`, originalRequest: { ...rq, body: r.request.json ? { mode: 'raw', raw: JSON.stringify(sanitize(r.request.json), null, 2), options: rq.body?.options } : rq.body },
        status: reason[r.response.status] ?? '', code: r.response.status, _postman_previewlanguage: 'json',
        header: [{ key: 'Content-Type', value: 'application/json' }], body };
    }).filter((x) => x.body.split('\n').every((l) => l.length < 900));
    if (it.response.length) withExamples++;
  }
}

const order = ['Auth', 'Users', 'Patients', 'Claims', 'Enhancements', 'Queries', 'Comments', 'Notifications', 'Dashboard', 'File', 'Leads', 'Health'];
col.item.sort((a, b) => order.indexOf(a.name) - order.indexOf(b.name));
col.item.forEach((f, i) => { f.name = `${i + 1}. ${f.name}`; });

const login = (name, who) => ({
  name,
  event: [{ listen: 'test', script: { type: 'text/javascript', exec: [
    "pm.test('logged in', () => pm.response.to.have.status(201));",
    'const j = pm.response.json();',
    "pm.collectionVariables.set('token', j.access_token);",
    "pm.collectionVariables.set('role', j.user.role);",
    "pm.collectionVariables.set('userId', j.user.id);",
    "if (j.user.role === 'HOSPITAL') pm.collectionVariables.set('hospitalId', j.user.id);",
    "if (j.user.role === 'HOSPITAL_MANAGER' && j.user.hospitalId) pm.collectionVariables.set('hospitalId', j.user.hospitalId);",
  ] } }],
  request: { method: 'POST', auth: { type: 'noauth' }, header: [{ key: 'Content-Type', value: 'application/json' }],
    url: { raw: '{{baseUrl}}/v1/auth/login', host: ['{{baseUrl}}'], path: ['v1', 'auth', 'login'] },
    body: { mode: 'raw', raw: JSON.stringify({ email: `{{${who}Email}}`, password: `{{${who}Password}}` }, null, 2), options: { raw: { language: 'json' } } },
    description: 'Logs in and stores the token in the collection variable "token". Every other request sends it automatically.' },
  response: [],
});
col.item.unshift({
  name: '0. Start here',
  description: 'Pick who you are: run one login. The token is stored for you and sent by every other request. Then follow the folders in order, or send any request: when there is no token, the collection logs in as the default user (environment variables email and password) first.',
  item: [login('Login as super admin', 'superAdmin'), login('Login as admin', 'admin'), login('Login as hospital', 'hospital')],
});

col.event = [
  { listen: 'prerequest', script: { type: 'text/javascript', exec: [
    '// Log in by itself when there is no token (not for the public routes).',
    "const path = pm.request.url.getPath();",
    "const isPublic = path.endsWith('/auth/login') || path.includes('/actuator') || path.endsWith('/system/info') || (pm.request.method === 'POST' && path.endsWith('/leads'));",
    "if (isPublic || pm.collectionVariables.get('token')) return;",
    "const base = pm.collectionVariables.get('baseUrl');",
    "pm.sendRequest({ url: base + '/v1/auth/login', method: 'POST', header: { 'Content-Type': 'application/json' },",
    "  body: { mode: 'raw', raw: JSON.stringify({ email: pm.variables.get('email'), password: pm.variables.get('password') }) } }, (err, res) => {",
    "  if (!err && res.code === 201) pm.collectionVariables.set('token', res.json().access_token);",
    "  else console.warn('Automatic login failed: set email and password in the environment, or run a login in 0. Start here.');",
    '});',
  ] } },
  { listen: 'test', script: { type: 'text/javascript', exec: [
    "// A rejected token is cleared, so the next Send logs in again.",
    "if (pm.response.code === 401 && !pm.request.url.getPath().endsWith('/auth/login')) { pm.collectionVariables.set('token', ''); }",
  ] } },
];
col.info.name = 'OSpital API';
col.info.description = { type: 'text/plain', content: 'OSpital API. Generated from contracts/openapi.yaml and recorded traffic (test/golden): do not edit by hand, run node test/golden/tools/build-postman.mjs. Quick start: import this collection and the environment OSpital local, fill the passwords of the seeded users in the environment, run one login in 0. Start here (or just send any request: the collection logs in by itself when there is no token). Created ids (userId, hospitalId, patientId, claimId, refNumber, enhancementId, queryId, fileKey) are saved in collection variables and used by the next requests. See docs/api/README.md.' };
col.auth = { type: 'bearer', bearer: [{ key: 'token', value: '{{token}}', type: 'string' }] };
col.variable = [{ key: 'baseUrl', value: 'http://localhost:8000' }, { key: 'token', value: '' }, { key: 'role', value: '' }, ...[...collectionVars].sort().map((k) => ({ key: k, value: '' }))];

fs.writeFileSync(path.join(outDir, 'ospital-api.postman_collection.json'), JSON.stringify(col, null, 2) + '\n');
const secret = (key) => ({ key, value: '', enabled: true, type: 'secret' });
const plain = (key, value) => ({ key, value, enabled: true });
const env = { id: 'ospital-local', name: 'OSpital local', _postman_variable_scope: 'environment', values: [
  plain('baseUrl', 'http://localhost:8000'),
  plain('leadsKey', 'dev-key'),
  // default user for the automatic login and for 1. Auth > Login: change to any user you want
  plain('email', 'seed-admin@example.test'), secret('password'),
  // the users the local seeder creates (backend/.env.sample, HMS_SEED_*): use the same emails and passwords here
  plain('superAdminEmail', 'superadmin@example.test'), secret('superAdminPassword'),
  plain('adminEmail', 'seed-admin@example.test'), secret('adminPassword'),
  plain('hospitalEmail', 'hospital@example.test'), secret('hospitalPassword'),
] };
fs.writeFileSync(path.join(outDir, 'ospital-local.postman_environment.json'), JSON.stringify(env, null, 2) + '\n');
console.log(`requests ${items}, with examples ${withExamples}, variables ${col.variable.length}`);
