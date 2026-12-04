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

const idSetters = {
  'POST /v1/auth/login': "const j = pm.response.json(); pm.collectionVariables.set('token', j.access_token); if (j.user) { pm.collectionVariables.set('userId', j.user.id); if (j.user.hospitalId) pm.collectionVariables.set('hospitalId', j.user.hospitalId); }",
  'POST /v1/users': "pm.collectionVariables.set('userId', pm.response.json().id);",
  'POST /v1/patients': "pm.collectionVariables.set('patientId', pm.response.json().id);",
  'POST /v1/claims': "const j = pm.response.json(); pm.collectionVariables.set('claimId', j.id); pm.collectionVariables.set('refNumber', j.refNumber);",
  'POST /v1/enhancements': "pm.collectionVariables.set('enhancementId', pm.response.json().id);",
  'POST /v1/queries': "pm.collectionVariables.set('queryId', pm.response.json().id);",
  'POST /v1/leads': "pm.collectionVariables.set('leadId', pm.response.json().id);",
  'POST /v1/file/upload': "pm.collectionVariables.set('fileKey', pm.response.json().key);",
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
    const open = ['POST /v1/auth/login', 'POST /v1/leads'].includes(opKey);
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
    for (const r of group.filter((x) => x.response.status >= 400)) {
      if (picks.length >= 3) break;
      if (!picks.some((p) => p.response.status === r.response.status)) picks.push(r);
    }
    it.response = picks.map((r) => {
      const body = fit(r.response.body) ?? '{}';
      return { name: `${r.response.status} ${r.name}`, originalRequest: { ...rq, body: r.request.json ? { mode: 'raw', raw: JSON.stringify(sanitize(r.request.json), null, 2), options: rq.body?.options } : rq.body },
        status: reason[r.response.status] ?? '', code: r.response.status, _postman_previewlanguage: 'json',
        header: [{ key: 'Content-Type', value: 'application/json' }], body };
    }).filter((x) => x.body.split('\n').every((l) => l.length < 900));
    if (it.response.length) withExamples++;
  }
}

col.info.name = 'OSpital API';
col.info.description = { type: 'text/plain', content: 'Generated from contracts/openapi.yaml and recorded PoC traffic (test/golden). Do not edit by hand: run `node test/golden/tools/build-postman.mjs`. Import the environment "OSpital local" too, run Auth > login first, then any request. See docs/api/README.md.' };
col.auth = { type: 'bearer', bearer: [{ key: 'token', value: '{{token}}', type: 'string' }] };
col.variable = [{ key: 'baseUrl', value: 'http://localhost:8000' }, { key: 'token', value: '' }, ...[...collectionVars].sort().map((k) => ({ key: k, value: '' }))];
delete col.event;

fs.writeFileSync(path.join(outDir, 'ospital-api.postman_collection.json'), JSON.stringify(col, null, 2) + '\n');
const env = { id: 'ospital-local', name: 'OSpital local', _postman_variable_scope: 'environment', values: [
  { key: 'baseUrl', value: 'http://localhost:8000', enabled: true },
  { key: 'leadsKey', value: 'dev-key', enabled: true },
  { key: 'email', value: 'admin@larisha.test', enabled: true },
  { key: 'password', value: '', enabled: true, type: 'secret' },
] };
fs.writeFileSync(path.join(outDir, 'ospital-local.postman_environment.json'), JSON.stringify(env, null, 2) + '\n');
console.log(`requests ${items}, with examples ${withExamples}, variables ${col.variable.length}`);
