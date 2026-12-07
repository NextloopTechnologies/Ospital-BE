// Golden traffic recorder.
// Drives every route of a running backend (the NestJS PoC today, the Java backend later),
// including error cases, and stores each request and response under ./recordings.
//
// Usage (backend running, database freshly migrated and seeded):
//   node test/golden/record.mjs
// Environment (all optional):
//   GOLDEN_BASE_URL   default http://localhost:8000/v1
//   GOLDEN_PASSWORD   shared local test password (see .env.sample)
//   GOLDEN_LEADS_KEY  value of LEADS_API_KEY; read from .env when not set
//   GOLDEN_OUT        output folder, default test/golden/recordings
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const here = path.dirname(fileURLToPath(import.meta.url));
const root = path.resolve(here, '..', '..');
const BASE = process.env.GOLDEN_BASE_URL ?? 'http://localhost:8000/v1';
const PW = process.env.GOLDEN_PASSWORD ?? 'Ospital@Test123';
const OUT = process.env.GOLDEN_OUT ?? path.join(here, 'recordings');

function envFileValue(key) {
  try {
    const m = fs.readFileSync(path.join(root, '.env'), 'utf8').match(new RegExp(`^${key}=(.*)$`, 'm'));
    return m ? m[1].trim() : '';
  } catch { return ''; }
}
const LEADS_KEY = process.env.GOLDEN_LEADS_KEY ?? envFileValue('LEADS_API_KEY');

fs.rmSync(OUT, { recursive: true, force: true });
fs.mkdirSync(OUT, { recursive: true });

const tokens = {};
const index = [];
const mismatches = [];
let seq = 0;

const mask = (v) => {
  if (Array.isArray(v)) return v.map(mask);
  if (v && typeof v === 'object') {
    return Object.fromEntries(Object.entries(v).map(([k, x]) => [
      k,
      k === 'password' || k === 'confirmPassword' ? '{{TEST_PASSWORD}}'
        : k === 'access_token' ? '{{ACCESS_TOKEN}}'
        : mask(x),
    ]));
  }
  return v;
};

async function call(name, o) {
  const { as, method = 'GET', path: p, query, json, form, expect, headers = {} } = o;
  const qs = new URLSearchParams();
  for (const [k, v] of Object.entries(query ?? {})) {
    if (Array.isArray(v)) v.forEach((x) => qs.append(k, x)); else if (v !== undefined) qs.append(k, String(v));
  }
  const url = `${BASE}${p}${qs.toString() ? `?${qs}` : ''}`;
  const h = { ...headers };
  if (as && tokens[as]) h.authorization = `Bearer ${tokens[as]}`;
  let body;
  if (json !== undefined) { h['content-type'] = 'application/json'; body = JSON.stringify(json); }
  if (form) body = form.data;

  const started = Date.now();
  let status = 0, text = '', ctype = '';
  try {
    const res = await fetch(url, { method, headers: h, body });
    status = res.status; ctype = res.headers.get('content-type') ?? ''; text = await res.text();
  } catch (e) { text = `FETCH_ERROR ${e.message}`; }
  let parsed = text;
  try { parsed = JSON.parse(text); } catch { /* keep text */ }

  seq += 1;
  const id = String(seq).padStart(3, '0');
  const file = `${id}-${name.replace(/[^a-z0-9]+/gi, '-').toLowerCase()}.json`;
  const rec = {
    id, name, as: as ?? null,
    request: {
      method, path: p, query: query ?? null,
      headers: { ...(headers['x-leads-key'] ? { 'x-leads-key': headers['x-leads-key'] === LEADS_KEY ? '{{LEADS_KEY}}' : headers['x-leads-key'] } : {}) },
      json: json === undefined ? null : mask(json),
      form: form ? form.summary : null,
    },
    response: { status, contentType: ctype.split(';')[0], body: mask(parsed) },
    ms: Date.now() - started,
  };
  fs.writeFileSync(path.join(OUT, file), JSON.stringify(rec, null, 2));
  index.push({ id, name, as: rec.as, method, path: p, status });
  if (expect !== undefined && expect !== status) {
    mismatches.push(`${id} ${name}: expected ${expect}, got ${status}`);
  }
  return { status, body: parsed };
}

async function login(label, email) {
  const r = await call(`login ${label}`, { method: 'POST', path: '/auth/login', json: { email, password: PW }, expect: 201 });
  tokens[label] = r.body?.access_token;
  return r.body?.user;
}

// ---- file helpers -------------------------------------------------------
const { default: sharp } = await import('sharp');
const png = await sharp({ create: { width: 64, height: 64, channels: 3, background: { r: 30, g: 120, b: 200 } } }).png().toBuffer();
const pdf = Buffer.from('%PDF-1.4\n1 0 obj<</Type/Catalog>>endobj\ntrailer<</Root 1 0 R>>\n%%EOF\n');
const xlsx = Buffer.from('PK\u0003\u0004golden-xlsx-placeholder');
const fileForm = (parts, folder) => {
  const data = new FormData();
  parts.forEach((f) => data.append(f.field, new Blob([f.buf], { type: f.type }), f.name));
  if (folder !== undefined) data.append('folder', folder);
  return { data, summary: { folder: folder ?? null, files: parts.map((f) => ({ field: f.field, name: f.name, type: f.type, bytes: f.buf.length })) } };
};
const one = (name, buf, type, field = 'file') => ({ field, name, buf, type });

async function upload(label, as, folder, f) {
  const r = await call(label, { as, method: 'POST', path: '/file/upload', form: fileForm([f], folder), expect: 201 });
  return r.body?.key;
}

// ---- 1. anonymous and login ---------------------------------------------
await call('anon root', { path: '', expect: 401 });
await call('anon claims', { path: '/claims', expect: 401 });
await call('login empty body', { method: 'POST', path: '/auth/login', json: {}, expect: 400 });
await call('login wrong password', { method: 'POST', path: '/auth/login', json: { email: 'admin@larisha.test', password: 'wrong-password' }, expect: 401 });
await call('login unknown email', { method: 'POST', path: '/auth/login', json: { email: 'nobody@larisha.test', password: PW }, expect: 401 });
await call('login unknown field', { method: 'POST', path: '/auth/login', json: { email: 'admin@larisha.test', password: PW, extra: 1 }, expect: 400 });
const sa = await login('sa', 'superadmin@larisha.test');
const admin = await login('admin', 'admin@larisha.test');
const hospA = await login('hospA', 'hospital@larisha.test');
await call('root with token', { as: 'admin', path: '', expect: 200 });

// ---- 2. users -----------------------------------------------------------
const hospBBody = { name: 'Hospital B', email: 'hospital-b@larisha.test', password: PW, role: 'HOSPITAL', hospitalName: 'Hospital B', address: '2 B Street', rateListFileNames: ['hospitals/sample.pdf'] };
const hospBRes = await call('users create hospital B', { as: 'admin', method: 'POST', path: '/users', json: hospBBody, expect: 201 });
const hospBId = hospBRes.body?.id;
const mgrRes = await call('users create manager A', { as: 'admin', method: 'POST', path: '/users', json: { name: 'Manager A', email: 'manager-a@larisha.test', password: PW, role: 'HOSPITAL_MANAGER', hospitalId: hospA.id }, expect: 201 });
await call('users create second manager same hospital', { as: 'admin', method: 'POST', path: '/users', json: { name: 'Manager A2', email: 'manager-a2@larisha.test', password: PW, role: 'HOSPITAL_MANAGER', hospitalId: hospA.id }, expect: 400 });
await call('users create duplicate email', { as: 'admin', method: 'POST', path: '/users', json: hospBBody, expect: 400 });
await call('users create hospital without rate list', { as: 'admin', method: 'POST', path: '/users', json: { ...hospBBody, email: 'x1@larisha.test', rateListFileNames: undefined }, expect: 400 });
await call('users create manager without hospital', { as: 'admin', method: 'POST', path: '/users', json: { name: 'M', email: 'x2@larisha.test', password: PW, role: 'HOSPITAL_MANAGER' }, expect: 400 });
await call('users create superadmin role', { as: 'admin', method: 'POST', path: '/users', json: { name: 'S', email: 'x3@larisha.test', password: PW, role: 'SUPER_ADMIN' }, expect: 400 });
await call('users create short password', { as: 'admin', method: 'POST', path: '/users', json: { name: 'S', email: 'x4@larisha.test', password: '123', role: 'ADMIN' }, expect: 400 });
await call('users create as hospital', { as: 'hospA', method: 'POST', path: '/users', json: { name: 'S', email: 'x5@larisha.test', password: PW, role: 'ADMIN' }, expect: 403 });
await call('users create admin', { as: 'sa', method: 'POST', path: '/users', json: { name: 'Admin Two', email: 'admin2@larisha.test', password: PW, role: 'ADMIN', address: '1 Admin Road' }, expect: 201 });
const hospB = await login('hospB', 'hospital-b@larisha.test');
const mgrA = await login('mgrA', 'manager-a@larisha.test');

await call('users list admin', { as: 'admin', path: '/users', expect: 200 });
await call('users list filters', { as: 'admin', path: '/users', query: { role: 'HOSPITAL', name: 'hosp', sortBy: 'name', sortOrder: 'asc' }, expect: 200 });
await call('users list paging', { as: 'admin', path: '/users', query: { skip: 1, take: 2 }, expect: 200 });
await call('users list take too large', { as: 'admin', path: '/users', query: { take: 51 }, expect: 400 });
await call('users list take zero', { as: 'admin', path: '/users', query: { take: 0 }, expect: 200 });
await call('users list negative take', { as: 'admin', path: '/users', query: { take: -2 }, expect: 200 });
await call('users list bad sortBy', { as: 'admin', path: '/users', query: { sortBy: 'nope' }, expect: 500 });
await call('users list as hospital', { as: 'hospA', path: '/users', expect: 403 });
await call('users dropdown', { as: 'admin', path: '/users/dropdown', expect: 200 });
await call('users dropdown filtered', { as: 'admin', path: '/users/dropdown', query: { role: 'HOSPITAL', search: 'hospital' }, expect: 200 });
await call('users dropdown as hospital', { as: 'hospA', path: '/users/dropdown', expect: 403 });
await call('users get hospital', { as: 'admin', path: `/users/${hospA.id}`, expect: 200 });
await call('users get self as hospital', { as: 'hospA', path: `/users/${hospA.id}`, expect: 200 });
await call('users get other hospital as hospital', { as: 'hospA', path: `/users/${hospB.id}`, expect: 200 });
await call('users get unknown', { as: 'admin', path: '/users/00000000-0000-4000-8000-000000000000', expect: 404 });
await call('users patch self', { as: 'hospA', method: 'PATCH', path: `/users/${hospA.id}`, json: { name: 'Larisha Hospital', address: '141 Uptown Hill', role: 'ADMIN' }, expect: 200 });
await call('users patch other as hospital', { as: 'hospA', method: 'PATCH', path: `/users/${hospB.id}`, json: { name: 'Hacked' }, expect: 403 });
await call('users patch hospital by admin', { as: 'admin', method: 'PATCH', path: `/users/${hospBId}`, json: { hospitalName: 'Hospital B Pvt', rateListFileNames: ['hospitals/rates-b.pdf'] }, expect: 200 });
await call('users patch superadmin', { as: 'admin', method: 'PATCH', path: `/users/${sa.id}`, json: { name: 'Nope' }, expect: 400 });
await call('users patch manager self', { as: 'mgrA', method: 'PATCH', path: `/users/${mgrA.id}`, json: { name: 'Manager A Renamed', hospitalId: hospBId }, expect: 200 });
await call('users patch unknown', { as: 'admin', method: 'PATCH', path: '/users/00000000-0000-4000-8000-000000000000', json: { name: 'X' }, expect: 404 });
const tmp = await call('users create temp admin', { as: 'admin', method: 'POST', path: '/users', json: { name: 'Temp', email: 'temp@larisha.test', password: PW, role: 'ADMIN' }, expect: 201 });
await call('users delete as hospital', { as: 'hospA', method: 'DELETE', path: `/users/${tmp.body?.id}`, expect: 403 });
await call('users delete temp', { as: 'admin', method: 'DELETE', path: `/users/${tmp.body?.id}`, expect: 200 });
await call('users delete superadmin', { as: 'admin', method: 'DELETE', path: `/users/${sa.id}`, expect: 400 });
await call('users delete unknown', { as: 'admin', method: 'DELETE', path: '/users/00000000-0000-4000-8000-000000000000', expect: 500 });

// ---- 3. auth register ---------------------------------------------------
await call('register as admin', { as: 'admin', method: 'POST', path: '/auth/register', json: { email: 'reg1@larisha.test', password: PW, name: 'Reg One', role: 'ADMIN' }, expect: 201 });
await call('register duplicate', { as: 'admin', method: 'POST', path: '/auth/register', json: { email: 'reg1@larisha.test', password: PW, name: 'Reg One', role: 'ADMIN' }, expect: 400 });
await call('register as hospital', { as: 'hospA', method: 'POST', path: '/auth/register', json: { email: 'reg2@larisha.test', password: PW, name: 'Reg Two', role: 'ADMIN' }, expect: 403 });
await call('register superadmin', { as: 'admin', method: 'POST', path: '/auth/register', json: { email: 'reg3@larisha.test', password: PW, name: 'Reg Three', role: 'SUPER_ADMIN' }, expect: 400 });
await call('register anonymous', { method: 'POST', path: '/auth/register', json: { email: 'reg4@larisha.test', password: PW, name: 'Reg Four', role: 'ADMIN' }, expect: 401 });

// ---- 4. file uploads ----------------------------------------------------
const k1 = await upload('file upload png claims', 'hospA', 'claims', one('Scan One.png', png, 'image/png'));
const k2 = await upload('file upload pdf claims', 'hospA', 'claims', one('discharge summary.pdf', pdf, 'application/pdf'));
const k3 = await upload('file upload xlsx claims', 'hospA', 'claims', one('report.xlsx', xlsx, 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'));
const k4 = await upload('file upload png claims 2', 'hospA', 'claims', one('Scan Two.png', png, 'image/png'));
const k5 = await upload('file upload png claims by admin', 'admin', 'claims', one('Admin Scan.png', png, 'image/png'));
const kB = await upload('file upload png hospital B', 'hospB', 'claims', one('B Scan.png', png, 'image/png'));
await upload('file upload profile', 'admin', 'profiles', one('avatar.png', png, 'image/png'));
await upload('file upload hospitals folder', 'admin', 'hospitals', one('rates.pdf', pdf, 'application/pdf'));
await call('file upload bad folder', { as: 'hospA', method: 'POST', path: '/file/upload', form: fileForm([one('a.png', png, 'image/png')], 'other'), expect: 400 });
await call('file upload no file', { as: 'hospA', method: 'POST', path: '/file/upload', form: fileForm([], 'claims'), expect: 400 });
await call('file upload bad mime', { as: 'hospA', method: 'POST', path: '/file/upload', form: fileForm([one('a.txt', Buffer.from('hello'), 'text/plain')], 'claims'), expect: 400 });
await call('file upload too large', { as: 'hospA', method: 'POST', path: '/file/upload', form: fileForm([one('big.pdf', Buffer.alloc(10 * 1024 * 1024 + 2, 1), 'application/pdf')], 'claims'), expect: 413 });
await call('file upload anonymous', { method: 'POST', path: '/file/upload', form: fileForm([one('a.png', png, 'image/png')], 'claims'), expect: 401 });
await call('file bulk upload two', { as: 'hospA', method: 'POST', path: '/file/bulkUpload', form: fileForm([one('b1.png', png, 'image/png', 'files'), one('b2.pdf', pdf, 'application/pdf', 'files')], 'claims'), expect: 201 });
await call('file bulk upload seven', { as: 'hospA', method: 'POST', path: '/file/bulkUpload', form: fileForm(Array.from({ length: 7 }, (_, i) => one(`m${i}.png`, png, 'image/png', 'files')), 'claims'), expect: 400 });
await call('file bulk upload none', { as: 'hospA', method: 'POST', path: '/file/bulkUpload', form: fileForm([], 'claims'), expect: 400 });

// ---- 5. patients --------------------------------------------------------
await call('patients create invalid name', { as: 'hospA', method: 'POST', path: '/patients', json: { name: 'ab', age: 30 }, expect: 400 });
await call('patients create invalid age', { as: 'hospA', method: 'POST', path: '/patients', json: { name: 'Asha Patel', age: 'old' }, expect: 400 });
const p1 = (await call('patients create hospital A', { as: 'hospA', method: 'POST', path: '/patients', json: { name: 'Asha Patel', age: 40 }, expect: 201 })).body;
const p2 = (await call('patients create hospital A second', { as: 'hospA', method: 'POST', path: '/patients', json: { name: 'Ravi Kumar', age: 55 }, expect: 201 })).body;
await call('patients create admin without hospital', { as: 'admin', method: 'POST', path: '/patients', json: { name: 'Meera Shah', age: 33 }, expect: 400 });
const p3 = (await call('patients create admin for hospital B', { as: 'admin', method: 'POST', path: '/patients', json: { name: 'Meera Shah', age: 33, hospitalId: hospBId }, expect: 201 })).body;
const p4 = (await call('patients create manager', { as: 'mgrA', method: 'POST', path: '/patients', json: { name: 'Kiran Rao', age: 61 }, expect: 201 })).body;
await call('patients list hospital A', { as: 'hospA', path: '/patients', expect: 200 });
await call('patients list filters', { as: 'hospA', path: '/patients', query: { name: 'asha', age: 40 }, expect: 200 });
await call('patients list admin all', { as: 'admin', path: '/patients', expect: 200 });
await call('patients list admin hospital B', { as: 'admin', path: '/patients', query: { hospitalId: hospBId }, expect: 200 });
await call('patients list manager', { as: 'mgrA', path: '/patients', expect: 200 });
await call('patients dropdown hospital', { as: 'hospA', path: '/patients/dropdown', expect: 200 });
await call('patients dropdown search', { as: 'hospA', path: '/patients/dropdown', query: { search: 'ravi' }, expect: 200 });
await call('patients dropdown admin hospital', { as: 'admin', path: '/patients/dropdown', query: { hospitalId: hospBId }, expect: 200 });
await call('patients get own', { as: 'hospA', path: `/patients/${p1.id}`, expect: 200 });
await call('patients get other hospital', { as: 'hospA', path: `/patients/${p3.id}`, expect: 404 });
await call('patients get admin', { as: 'admin', path: `/patients/${p3.id}`, expect: 200 });
await call('patients patch own', { as: 'hospA', method: 'PATCH', path: `/patients/${p1.id}`, json: { age: 41 }, expect: 200 });
await call('patients patch other hospital', { as: 'hospA', method: 'PATCH', path: `/patients/${p3.id}`, json: { age: 1 }, expect: 404 });
await call('patients patch as admin', { as: 'admin', method: 'PATCH', path: `/patients/${p3.id}`, json: { name: 'Meera S Shah' }, expect: 200 });

// ---- 6. claims ----------------------------------------------------------
const seedPatient = (await call('patients list seed hospital', { as: 'hospA', path: '/patients', query: { name: 'John' }, expect: 200 })).body?.data?.[0];
const docs = (list) => list.map(([fileName, type, remark]) => ({ fileName, type, ...(remark ? { remark } : {}) }));
const claimBase = { doctorName: 'Dr. Mehta', tpaName: 'Medi Assist', insuranceCompany: 'Star Health' };
const c1 = (await call('claims create', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p1.id, isPreAuth: true, description: 'Knee surgery', diagnosis: 'Osteoarthritis', dateOfAdmission: '2026-11-20T00:00:00.000Z', provisionalAmount: '150000', documents: docs([[k1, 'PRE_AUTH', 'pre-auth form'], [k2, 'ICP']]) }, expect: 201 })).body;
const c2 = (await call('claims create draft', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: seedPatient?.id, status: 'DRAFT', documents: docs([[k3, 'OTHER']]) }, expect: 201 })).body;
const c3 = (await call('claims create settled by admin', { as: 'admin', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p3.id, status: 'SETTLED', settlementAmount: '85000.50', actualQuotedAmount: '100000', totalBill: '100000', documents: docs([[kB, 'SETTLEMENT_LETTER']]) }, expect: 201 })).body;
const c4 = (await call('claims create draft for delete rule', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p4.id, status: 'DRAFT', documents: docs([[k4, 'OTHER']]) }, expect: 201 })).body;
await call('claims create other hospital patient', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p3.id, documents: docs([[k1, 'OTHER']]) }, expect: 400 });
await call('claims create empty documents', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p2.id, documents: [] }, expect: 400 });
await call('claims create missing fields', { as: 'hospA', method: 'POST', path: '/claims', json: { patientId: p2.id }, expect: 400 });
await call('claims create bad document type', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p2.id, documents: [{ fileName: k1, type: 'BAD' }] }, expect: 400 });
await call('claims create date only', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p2.id, dateOfAdmission: '2026-11-20', documents: docs([[k1, 'OTHER']]) }, expect: 500 });
await call('claims create bad date', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: p2.id, dateOfAdmission: 'tomorrow', documents: docs([[k1, 'OTHER']]) }, expect: 400 });
await call('claims list after failed create', { as: 'admin', path: '/claims', expect: 200 });
await call('claims list hospital A', { as: 'hospA', path: '/claims', expect: 200 });
await call('claims list hospital B', { as: 'hospB', path: '/claims', expect: 200 });
await call('claims list manager A', { as: 'mgrA', path: '/claims', expect: 200 });
await call('claims list status filter', { as: 'admin', path: '/claims', query: { status: 'DRAFT' }, expect: 200 });
await call('claims list status csv', { as: 'admin', path: '/claims', query: { status: 'DRAFT,SETTLED' }, expect: 200 });
await call('claims list status repeated', { as: 'admin', path: '/claims', query: { status: ['DRAFT', 'PENDING'] }, expect: 200 });
await call('claims list or filters', { as: 'admin', path: '/claims', query: { patientName: 'asha', hospitalName: 'hospital b' }, expect: 200 });
await call('claims list text filters', { as: 'admin', path: '/claims', query: { doctorName: 'mehta', tpaName: 'medi', insuranceCompany: 'star' }, expect: 200 });
await call('claims list ref filter', { as: 'admin', path: '/claims', query: { refNumber: c1.refNumber }, expect: 200 });
await call('claims list dates', { as: 'admin', path: '/claims', query: { createdFrom: '2026-01-01', createdTo: '2030-01-01' }, expect: 200 });
await call('claims list sorted paged', { as: 'admin', path: '/claims', query: { sortBy: 'refNumber', sortOrder: 'asc', take: 2, skip: 1 }, expect: 200 });
await call('claims list bad status', { as: 'admin', path: '/claims', query: { status: 'NOPE' }, expect: 400 });
await call('claims list bad sortBy', { as: 'admin', path: '/claims', query: { sortBy: 'nope' }, expect: 500 });
await call('claims get own', { as: 'hospA', path: `/claims/${c1.refNumber}`, expect: 200 });
await call('claims get other hospital', { as: 'hospB', path: `/claims/${c1.refNumber}`, expect: 404 });
await call('claims get admin', { as: 'admin', path: `/claims/${c3.refNumber}`, expect: 200 });
await call('claims get unknown', { as: 'admin', path: '/claims/CLM-99999', expect: 404 });
await call('claims assign as hospital', { as: 'hospA', method: 'PATCH', path: `/claims/assign/${c1.refNumber}`, json: { assignedTo: admin.id }, expect: 403 });
await call('claims assign unknown assignee', { as: 'admin', method: 'PATCH', path: `/claims/assign/${c1.refNumber}`, json: { assignedTo: '00000000-0000-4000-8000-000000000000' }, expect: 404 });
await call('claims assign missing body', { as: 'admin', method: 'PATCH', path: `/claims/assign/${c1.refNumber}`, json: {}, expect: 400 });
await call('claims assign', { as: 'admin', method: 'PATCH', path: `/claims/assign/${c1.refNumber}`, json: { assignedTo: admin.id }, expect: 200 });
await call('claims update unassigned', { as: 'hospA', method: 'PATCH', path: `/claims/${c2.refNumber}`, json: { description: 'x' }, expect: 400 });
await call('claims update basic', { as: 'hospA', method: 'PATCH', path: `/claims/${c2.refNumber}`, json: { isBasicClaimUpdate: true, description: 'Updated draft', status: 'PENDING' }, expect: 200 });
await call('claims update status', { as: 'hospA', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { status: 'SENT_TO_TPA' }, expect: 200 });
await call('claims update preauth flag', { as: 'hospA', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { isPreAuth: false }, expect: 200 });
await call('claims update settled', { as: 'admin', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { status: 'SETTLED', settlementAmount: '120000', actualQuotedAmount: '150000' }, expect: 200 });
await call('claims update settled with date', { as: 'admin', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { status: 'SETTLED', settlementDate: '2026-12-01T00:00:00.000Z' }, expect: 200 });
await call('claims update date only', { as: 'admin', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { status: 'SETTLED', settlementDate: '2026-12-01' }, expect: 500 });
const c1Detail = (await call('claims get after updates', { as: 'hospA', path: `/claims/${c1.refNumber}`, expect: 200 })).body;
const doc0 = c1Detail?.documents?.[0];
await call('claims update add document', { as: 'hospA', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { documents: [{ fileName: k5, type: 'DIAGNOSTIC' }] }, expect: 200 });
await call('claims update existing document', { as: 'hospA', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { documents: [{ id: doc0?.id, fileName: doc0?.fileName, type: 'CLINIC_PAPER', remark: 'edited' }] }, expect: 200 });
await call('claims update foreign document id', { as: 'hospA', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { documents: [{ id: '00000000-0000-4000-8000-000000000000', fileName: k1, type: 'OTHER' }] }, expect: 400 });
await call('claims update other hospital', { as: 'hospB', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { description: 'x' }, expect: 400 });
await call('claims update other hospital patient', { as: 'hospA', method: 'PATCH', path: `/claims/${c1.refNumber}`, json: { patientId: p3.id }, expect: 400 });

// ---- 7. enhancements ----------------------------------------------------
const e1 = (await call('enhancements create', { as: 'hospA', method: 'POST', path: '/enhancements', json: { insuranceRequestId: c1.id, numberOfDays: 3, doctorName: 'Dr. Mehta', notes: 'Extra 3 days', documents: docs([[k1, 'ENHANCEMENT_ESTIMATE']]) }, expect: 201 })).body;
await call('enhancements create with status', { as: 'hospA', method: 'POST', path: '/enhancements', json: { insuranceRequestId: c1.id, numberOfDays: 1, status: 'APPROVED', documents: docs([[k1, 'OTHER']]) }, expect: 400 });
await call('enhancements create other hospital claim', { as: 'hospB', method: 'POST', path: '/enhancements', json: { insuranceRequestId: c1.id, numberOfDays: 1, documents: docs([[kB, 'OTHER']]) }, expect: 400 });
await call('enhancements create empty documents', { as: 'hospA', method: 'POST', path: '/enhancements', json: { insuranceRequestId: c1.id, numberOfDays: 1, documents: [] }, expect: 400 });
await call('enhancements create bad days', { as: 'hospA', method: 'POST', path: '/enhancements', json: { insuranceRequestId: c1.id, numberOfDays: 'x', documents: docs([[k1, 'OTHER']]) }, expect: 400 });
await call('enhancements create on draft claim', { as: 'hospA', method: 'POST', path: '/enhancements', json: { insuranceRequestId: c4.id, numberOfDays: 2, documents: docs([[k4, 'ENHANCEMENT_ESTIMATE']]) }, expect: 500 });
await call('enhancements update status', { as: 'admin', method: 'PATCH', path: `/enhancements/${e1.id}`, json: { status: 'APPROVED' }, expect: 200 });
await call('enhancements update invalid status', { as: 'admin', method: 'PATCH', path: `/enhancements/${e1.id}`, json: { status: 'SETTLED' }, expect: 400 });
await call('enhancements update documents', { as: 'hospA', method: 'PATCH', path: `/enhancements/${e1.id}`, json: { notes: 'Revised', documents: [{ fileName: k2, type: 'ENHANCEMENT_ESTIMATE' }] }, expect: 200 });
await call('enhancements update other hospital', { as: 'hospB', method: 'PATCH', path: `/enhancements/${e1.id}`, json: { notes: 'x' }, expect: 400 });
await call('enhancements update unknown', { as: 'admin', method: 'PATCH', path: '/enhancements/00000000-0000-4000-8000-000000000000', json: { notes: 'x' }, expect: 400 });

// ---- 8. queries ---------------------------------------------------------
const q1 = (await call('queries create', { as: 'admin', method: 'POST', path: '/queries', json: { insuranceRequestId: c1.id, notes: 'Need discharge card', documents: docs([[k5, 'OTHER']]) }, expect: 201 })).body;
const q2 = (await call('queries create for enhancement', { as: 'admin', method: 'POST', path: '/queries', json: { insuranceRequestId: c1.id, enhancementId: e1.id, notes: 'Why 3 days', documents: docs([[k5, 'OTHER']]) }, expect: 201 })).body;
await call('queries create resolved on create', { as: 'admin', method: 'POST', path: '/queries', json: { insuranceRequestId: c1.id, isResolved: true, documents: docs([[k5, 'OTHER']]) }, expect: 400 });
await call('queries create wrong enhancement', { as: 'admin', method: 'POST', path: '/queries', json: { insuranceRequestId: c3.id, enhancementId: e1.id, documents: docs([[k5, 'OTHER']]) }, expect: 400 });
await call('queries create other hospital', { as: 'hospB', method: 'POST', path: '/queries', json: { insuranceRequestId: c1.id, documents: docs([[kB, 'OTHER']]) }, expect: 400 });
await call('queries update resolve', { as: 'hospA', method: 'PATCH', path: `/queries/${q1.id}`, json: { isResolved: true, resolvedRemarks: 'Card attached', documents: [{ fileName: k2, type: 'DISCHARGE_SUMMARY' }] }, expect: 200 });
await call('queries update enhancement query', { as: 'hospA', method: 'PATCH', path: `/queries/${q2.id}`, json: { isResolved: true }, expect: 200 });
await call('queries update other hospital', { as: 'hospB', method: 'PATCH', path: `/queries/${q1.id}`, json: { notes: 'x' }, expect: 400 });
await call('claims get with enhancements and queries', { as: 'hospA', path: `/claims/${c1.refNumber}`, expect: 200 });
await call('claims delete draft with enhancement', { as: 'hospA', method: 'DELETE', path: `/claims/${c4.refNumber}`, expect: 500 });

// ---- 9. comments --------------------------------------------------------
await call('comments create note', { as: 'hospA', method: 'POST', path: '/comments', json: { text: 'Please review', type: 'NOTE', insuranceRequestId: c1.id }, expect: 201 });
await call('comments create query', { as: 'admin', method: 'POST', path: '/comments', json: { text: 'TPA asked for report', type: 'QUERY', insuranceRequestId: c1.id, hospitalId: hospA.id }, expect: 201 });
await call('comments create tpa reply', { as: 'admin', method: 'POST', path: '/comments', json: { text: 'TPA replied', type: 'TPA_REPLY', insuranceRequestId: c1.id, hospitalId: hospA.id }, expect: 201 });
await call('comments create admin without hospital', { as: 'admin', method: 'POST', path: '/comments', json: { text: 'x', type: 'NOTE', insuranceRequestId: c1.id }, expect: 400 });
await call('comments create hospital note as hospital', { as: 'hospA', method: 'POST', path: '/comments', json: { text: 'x', type: 'HOSPITAL_NOTE', hospitalId: hospA.id }, expect: 400 });
await call('comments create hospital note as admin', { as: 'admin', method: 'POST', path: '/comments', json: { text: 'Manager chat from admin', type: 'HOSPITAL_NOTE', hospitalId: hospA.id }, expect: 201 });
await call('comments create hospital note as manager', { as: 'mgrA', method: 'POST', path: '/comments', json: { text: 'Manager chat from manager', type: 'HOSPITAL_NOTE' }, expect: 400 });
await call('comments create manager hospital note', { as: 'mgrA', method: 'POST', path: '/comments', json: { text: 'Manager reply', type: 'HOSPITAL_NOTE', hospitalId: hospA.id }, expect: 201 });
await call('comments create hospital note with claim', { as: 'admin', method: 'POST', path: '/comments', json: { text: 'x', type: 'HOSPITAL_NOTE', hospitalId: hospA.id, insuranceRequestId: c1.id }, expect: 400 });
await call('comments create system type', { as: 'admin', method: 'POST', path: '/comments', json: { text: 'x', type: 'SYSTEM', insuranceRequestId: c1.id, hospitalId: hospA.id }, expect: 400 });
await call('comments create unknown claim', { as: 'hospA', method: 'POST', path: '/comments', json: { text: 'x', type: 'NOTE', insuranceRequestId: '00000000-0000-4000-8000-000000000000' }, expect: 400 });
await call('comments list hospital', { as: 'hospA', path: '/comments', query: { insuranceRequestId: c1.id }, expect: 200 });
await call('comments list hospital without claim', { as: 'hospA', path: '/comments', expect: 400 });
await call('comments list hospital with hospital id', { as: 'hospA', path: '/comments', query: { insuranceRequestId: c1.id, hospitalId: hospA.id }, expect: 400 });
await call('comments list admin claim', { as: 'admin', path: '/comments', query: { insuranceRequestId: c1.id }, expect: 200 });
await call('comments list admin manager chat', { as: 'admin', path: '/comments', query: { hospitalId: hospA.id }, expect: 200 });
await call('comments list paged', { as: 'admin', path: '/comments', query: { insuranceRequestId: c1.id, take: 2 }, expect: 200 });
await call('comments list by type', { as: 'admin', path: '/comments', query: { insuranceRequestId: c1.id, type: 'SYSTEM', take: 3 }, expect: 200 });
await call('comments unread count manager', { as: 'mgrA', path: '/comments/manager_chats_unReadCount', expect: 200 });
await call('comments unread count admin', { as: 'admin', path: '/comments/manager_chats_unReadCount', expect: 200 });
await call('comments unread count hospital', { as: 'hospA', path: '/comments/manager_chats_unReadCount', expect: 403 });
await call('comments list manager chats', { as: 'admin', path: '/comments/list_manager_comments', expect: 200 });
await call('comments list manager chats as hospital', { as: 'hospA', path: '/comments/list_manager_comments', expect: 403 });
await call('comments list as manager marks read', { as: 'mgrA', path: '/comments', query: { insuranceRequestId: c1.id }, expect: 200 });
await call('comments mark read hospital', { as: 'admin', method: 'PATCH', path: `/comments/markRead/${hospA.id}`, expect: 200 });
await call('comments mark read unknown hospital', { as: 'admin', method: 'PATCH', path: '/comments/markRead/00000000-0000-4000-8000-000000000000', expect: 400 });
await call('comments mark read as hospital', { as: 'hospA', method: 'PATCH', path: `/comments/markRead/${hospA.id}`, expect: 403 });
await call('comments mark read by claim admin', { as: 'admin', method: 'PATCH', path: '/comments/mark_read', json: { insuranceRequestId: c1.id }, expect: 200 });
await call('comments mark read by claim hospital', { as: 'hospA', method: 'PATCH', path: '/comments/mark_read', json: { insuranceRequestId: c1.id }, expect: 200 });
await call('comments mark read by claim missing', { as: 'hospA', method: 'PATCH', path: '/comments/mark_read', json: {}, expect: 400 });

// ---- 10. notifications --------------------------------------------------
const n1 = (await call('notifications list admin', { as: 'admin', path: '/notifications', expect: 200 })).body;
await call('notifications list unread', { as: 'hospA', path: '/notifications', query: { isRead: 'false' }, expect: 200 });
await call('notifications list sorted paged', { as: 'hospA', path: '/notifications', query: { sortBy: 'createdAt', sortOrder: 'asc', take: 1, skip: 1 }, expect: 200 });
await call('notifications list bad isRead', { as: 'hospA', path: '/notifications', query: { isRead: 'maybe' }, expect: 400 });
await call('notifications mark batch', { as: 'admin', method: 'PATCH', path: '/notifications', json: { markAllRead: false, batchRead: (n1?.data ?? []).slice(0, 2).map((n) => n.id) }, expect: 200 });
await call('notifications mark batch empty', { as: 'admin', method: 'PATCH', path: '/notifications', json: { markAllRead: false, batchRead: [] }, expect: 400 });
await call('notifications mark batch bad id', { as: 'admin', method: 'PATCH', path: '/notifications', json: { markAllRead: false, batchRead: ['abc'] }, expect: 400 });
await call('notifications mark missing flag', { as: 'admin', method: 'PATCH', path: '/notifications', json: {}, expect: 400 });
await call('notifications mark all', { as: 'hospA', method: 'PATCH', path: '/notifications', json: { markAllRead: true }, expect: 200 });
await call('notifications list after read', { as: 'hospA', path: '/notifications', expect: 200 });

// ---- 11. dashboard ------------------------------------------------------
const range = { fromDate: '2026-01-01', toDate: '2030-12-31' };
await call('dashboard admin', { as: 'admin', path: '/dashboard', query: range, expect: 200 });
await call('dashboard superadmin', { as: 'sa', path: '/dashboard', query: range, expect: 200 });
await call('dashboard admin hospital filter', { as: 'admin', path: '/dashboard', query: { ...range, hospitalUserId: hospA.id }, expect: 200 });
await call('dashboard hospital', { as: 'hospA', path: '/dashboard', query: range, expect: 200 });
await call('dashboard manager', { as: 'mgrA', path: '/dashboard', query: range, expect: 200 });
await call('dashboard empty range', { as: 'admin', path: '/dashboard', query: { fromDate: '2000-01-01', toDate: '2000-01-02' }, expect: 200 });
await call('dashboard missing dates', { as: 'admin', path: '/dashboard', expect: 400 });
await call('dashboard invalid date', { as: 'admin', path: '/dashboard', query: { fromDate: 'x', toDate: 'y' }, expect: 400 });

// ---- 12. file download and delete --------------------------------------
await call('file download url own', { as: 'hospA', path: '/file/download-url', query: { key: k1 }, expect: 200 });
await call('file download url admin', { as: 'admin', path: '/file/download-url', query: { key: k1 }, expect: 200 });
await call('file download url other hospital', { as: 'hospB', path: '/file/download-url', query: { key: k1 }, expect: 404 });
await call('file download url unknown', { as: 'admin', path: '/file/download-url', query: { key: 'claims/none.png' }, expect: 404 });
await call('file download url missing key', { as: 'admin', path: '/file/download-url', expect: 400 });
await call('file bulk delete other hospital', { as: 'hospB', method: 'DELETE', path: '/file/bulkDelete', json: { fileNames: [k2] }, expect: 403 });
await call('file bulk delete duplicates', { as: 'hospA', method: 'DELETE', path: '/file/bulkDelete', json: { fileNames: [k2, k2] }, expect: 400 });
await call('file bulk delete empty', { as: 'hospA', method: 'DELETE', path: '/file/bulkDelete', json: { fileNames: [] }, expect: 400 });
await call('file bulk delete eleven', { as: 'admin', method: 'DELETE', path: '/file/bulkDelete', json: { fileNames: Array.from({ length: 11 }, (_, i) => `claims/x${i}.png`) }, expect: 400 });
await call('file bulk delete own', { as: 'hospA', method: 'DELETE', path: '/file/bulkDelete', json: { fileNames: [k3] }, expect: 200 });
await call('file bulk delete as admin', { as: 'admin', method: 'DELETE', path: '/file/bulkDelete', json: { fileNames: [k5] }, expect: 200 });

// ---- 13. claims delete --------------------------------------------------
await call('claims delete not draft', { as: 'hospA', method: 'DELETE', path: `/claims/${c1.refNumber}`, expect: 400 });
await call('claims delete other hospital', { as: 'hospB', method: 'DELETE', path: `/claims/${c2.refNumber}`, expect: 400 });
await call('claims delete as admin role check', { as: 'sa', method: 'DELETE', path: `/claims/${c2.refNumber}`, expect: 400 });
const pDel = (await call('patients create for delete', { as: 'hospA', method: 'POST', path: '/patients', json: { name: 'Delete Me', age: 20 }, expect: 201 })).body;
await call('patients delete fresh patient', { as: 'hospA', method: 'DELETE', path: `/patients/${pDel.id}`, expect: 200 });
const kD = await upload('file upload for delete claim', 'hospA', 'claims', one('d.png', png, 'image/png'));
const pDel2 = (await call('patients create for draft delete', { as: 'hospA', method: 'POST', path: '/patients', json: { name: 'Draft Owner', age: 30 }, expect: 201 })).body;
const cDel = (await call('claims create draft without children', { as: 'hospA', method: 'POST', path: '/claims', json: { ...claimBase, patientId: pDel2.id, status: 'DRAFT', documents: docs([[kD, 'OTHER']]) }, expect: 201 })).body;
await call('claims delete draft without children', { as: 'hospA', method: 'DELETE', path: `/claims/${cDel.refNumber}`, expect: 200 });
await call('patients delete with claims', { as: 'hospA', method: 'DELETE', path: `/patients/${p1.id}`, expect: 400 });
await call('patients delete without claims', { as: 'hospA', method: 'DELETE', path: `/patients/${p2.id}`, expect: 400 });
await call('patients delete other hospital', { as: 'hospA', method: 'DELETE', path: `/patients/${p3.id}`, expect: 400 });

// ---- 14. leads ----------------------------------------------------------
const lead = { name: 'Dr. Rao', hospital: 'City Care', phone: '+91 98765 43210', email: 'rao@example.test', city: 'Pune', volume: '25 - 100', message: 'Interested in a demo' };
const leadRes = await call('leads create', { method: 'POST', path: '/leads', headers: { 'x-leads-key': LEADS_KEY }, json: lead, expect: 201 });
await call('leads create wrong key', { method: 'POST', path: '/leads', headers: { 'x-leads-key': 'wrong' }, json: lead, expect: 401 });
await call('leads create no key', { method: 'POST', path: '/leads', json: lead, expect: 401 });
await call('leads create bad phone', { method: 'POST', path: '/leads', headers: { 'x-leads-key': LEADS_KEY }, json: { ...lead, phone: 'abc' }, expect: 400 });
await call('leads create minimal trimmed', { method: 'POST', path: '/leads', headers: { 'x-leads-key': LEADS_KEY }, json: { name: '  Ann  ', hospital: ' Metro ', phone: '9876543210', email: '' }, expect: 201 });
await call('leads list', { as: 'admin', path: '/leads', expect: 200 });
await call('leads list filtered', { as: 'admin', path: '/leads', query: { status: 'NEW', search: 'city', sortBy: 'name', sortOrder: 'asc' }, expect: 200 });
await call('leads list bad sortBy', { as: 'admin', path: '/leads', query: { sortBy: 'phone' }, expect: 400 });
await call('leads list as hospital', { as: 'hospA', path: '/leads', expect: 403 });
await call('leads update', { as: 'admin', method: 'PATCH', path: `/leads/${leadRes.body?.id}`, json: { status: 'CONTACTED' }, expect: 200 });
await call('leads update bad status', { as: 'admin', method: 'PATCH', path: `/leads/${leadRes.body?.id}`, json: { status: 'LOST' }, expect: 400 });
await call('leads update bad id', { as: 'admin', method: 'PATCH', path: '/leads/abc', json: { status: 'CLOSED' }, expect: 400 });
await call('leads update unknown id', { as: 'admin', method: 'PATCH', path: '/leads/00000000-0000-4000-8000-000000000000', json: { status: 'CLOSED' }, expect: 404 });
await call('notifications after lead', { as: 'admin', path: '/notifications', query: { isRead: 'false' }, expect: 200 });

// ---- 15. cascade: delete a hospital ------------------------------------
await call('users delete hospital with data', { as: 'admin', method: 'DELETE', path: `/users/${hospBId}`, expect: 200 });
await call('claims list after hospital delete', { as: 'admin', path: '/claims', expect: 200 });
await call('claims get after hospital delete', { as: 'admin', path: `/claims/${c3.refNumber}`, expect: 200 });
await call('token of deleted user', { as: 'hospB', path: '/claims', expect: 401 });

fs.writeFileSync(path.join(OUT, '_index.json'), JSON.stringify({ base: BASE, recorded: index.length, calls: index }, null, 2));
const byStatus = index.reduce((a, c) => ({ ...a, [c.status]: (a[c.status] ?? 0) + 1 }), {});
console.log(`recorded ${index.length} calls`, byStatus);
if (mismatches.length) { console.log(`${mismatches.length} calls differ from my expectation:`); mismatches.forEach((m) => console.log('  ' + m)); }
