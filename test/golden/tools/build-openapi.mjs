// Merges the recorded traffic into contracts/openapi.yaml: real status codes and inferred response schemas.
// node test/golden/tools/build-openapi.mjs
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const yaml = require('js-yaml');
const root = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/(\w:)/, '$1')), '..', '..', '..');
const specFile = path.join(root, 'contracts', 'openapi.yaml');
const recDir = path.join(root, 'test', 'golden', 'recordings');
const spec = yaml.load(fs.readFileSync(specFile, 'utf8'));
spec.info = { title: 'OSpital API', version: '1.0.0', description: 'Phase 1 contract of the Java service. Same routes and bodies as the NestJS PoC; response schemas are inferred from the recorded PoC traffic (test/golden) and adjusted for the decided differences (docs/migration/inventory.md section 11, docs/modules).' };
spec.servers = [{ url: 'http://localhost:8000' }];
spec.components ??= {}; spec.components.schemas ??= {};

const tpl = Object.keys(spec.paths).map((p) => ({ p, re: new RegExp('^' + p.replace(/\{[^}]+\}/g, '[^/]+') + '$'), lit: p.split('/').filter((s) => s && !s.startsWith('{')).length }));
const match = (rp) => tpl.filter((t) => t.re.test('/v1' + rp)).sort((a, b) => b.lit - a.lit)[0];

const isoDt = /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d+)?Z$/, uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
function infer(v) {
  if (v === null) return { nullable: true };
  if (Array.isArray(v)) return { type: 'array', items: v.length ? v.map(infer).reduce(merge) : {} };
  switch (typeof v) {
    case 'string': return isoDt.test(v) ? { type: 'string', format: 'date-time' } : uuid.test(v) ? { type: 'string', format: 'uuid' } : { type: 'string' };
    case 'number': return { type: Number.isInteger(v) ? 'integer' : 'number' };
    case 'boolean': return { type: 'boolean' };
    default: {
      const properties = {}; for (const [k, x] of Object.entries(v)) properties[k] = infer(x);
      return { type: 'object', properties, required: Object.keys(v) };
    }
  }
}
function merge(a, b) {
  if (a.nullable && !a.type) return { ...b, nullable: true };
  if (b.nullable && !b.type) return { ...a, nullable: true };
  if (a.type !== b.type) { if (a.type === 'integer' && b.type === 'number') return { ...b, nullable: a.nullable || b.nullable || undefined }; return a; }
  const out = { ...a };
  if (b.nullable) out.nullable = true;
  if (a.type === 'array') out.items = merge(a.items ?? {}, b.items ?? {});
  if (a.type === 'object') {
    const props = { ...a.properties };
    for (const [k, x] of Object.entries(b.properties ?? {})) props[k] = props[k] ? merge(props[k], x) : x;
    out.properties = props;
    out.required = (a.required ?? []).filter((k) => (b.required ?? []).includes(k));
    if (!out.required.length) delete out.required;
  }
  return out;
}
const clean = (s) => JSON.parse(JSON.stringify(s));

const groups = {};
const unmatched = [];
for (const f of fs.readdirSync(recDir).filter((x) => /^\d{3}-/.test(x))) {
  const r = JSON.parse(fs.readFileSync(path.join(recDir, f), 'utf8'));
  const m = match(r.request.path || '');
  if (!m) { unmatched.push(`${r.request.method} ${r.request.path}`); continue; }
  const key = `${m.p}|${r.request.method.toLowerCase()}`;
  (groups[key] ??= []).push(r.response);
}

spec.components.schemas.ErrorResponse = { type: 'object', required: ['statusCode', 'message'], properties: { statusCode: { type: 'integer' }, message: { oneOf: [{ type: 'string' }, { type: 'array', items: { type: 'string' } }] }, error: { type: 'string' } } };
const errDesc = { 400: 'Validation or business rule failed', 401: 'Missing, invalid or revoked token', 403: 'Permission missing', 404: 'Not found', 413: 'Payload too large', 500: 'Unhandled server error' };

let ops = 0, withoutRec = [];
for (const [p, item] of Object.entries(spec.paths)) {
  for (const [method, op] of Object.entries(item)) {
    if (!['get', 'post', 'patch', 'put', 'delete'].includes(method)) continue;
    ops++;
    const rs = groups[`${p}|${method}`];
    if (!rs) { withoutRec.push(`${method.toUpperCase()} ${p}`); continue; }
    const byStatus = {};
    for (const r of rs) (byStatus[r.status] ??= []).push(r);
    const responses = {};
    for (const [st, list] of Object.entries(byStatus).sort()) {
      const code = String(st);
      if (code.startsWith('2')) {
        const declared = op.responses?.[code]?.description || op.responses?.[Object.keys(op.responses ?? {})[0]]?.description || 'Success';
        const json = list.filter((x) => typeof x.body === 'object' && x.body !== null);
        if (json.length) {
          const name = `${op.operationId}Response`;
          spec.components.schemas[name] = clean(json.map((x) => infer(x.body)).reduce(merge));
          responses[code] = { description: declared || 'Success', content: { 'application/json': { schema: { $ref: `#/components/schemas/${name}` } } } };
        } else responses[code] = { description: declared || 'Success' };
      } else {
        responses[code] = { description: errDesc[code] ?? 'Error', content: { 'application/json': { schema: { $ref: '#/components/schemas/ErrorResponse' } } } };
      }
    }
    op.responses = responses;
  }
}
// ---- decided differences of the Java service (applied after the inference above, so reruns are stable)
const SORT_FIELDS = {
  '/v1/users': ['createdAt', 'updatedAt', 'name', 'email', 'role', 'address'],
  '/v1/patients': ['createdAt', 'name', 'age'],
  '/v1/claims': ['createdAt', 'updatedAt', 'refNumber', 'status', 'doctorName', 'insuranceCompany', 'tpaName', 'dateOfAdmission', 'dateOfDischarge', 'settlementDate'],
  '/v1/leads': ['createdAt', 'updatedAt', 'name', 'hospital', 'status'],
  '/v1/notifications': ['createdAt', 'message', 'isRead'],
};
const MONEY = ['settlementAmount', 'actualQuotedAmount', 'totalBill', 'totalApproval', 'tds', 'deduction', 'provisionalAmount'];
const MONEY_PATTERN = '^-?\\d+(\\.\\d+)?' + '$';
function javaDeltas() {
  // the service never answers 500 on purpose (D5, D15, D16): unknown sortBy and unknown ids are 4xx
  for (const item of Object.values(spec.paths)) for (const op of Object.values(item)) if (op.responses) delete op.responses['500'];
  // unknown sortBy is a 400 and the allowed fields are listed
  for (const [path, fields] of Object.entries(SORT_FIELDS)) {
    for (const p of spec.paths[path]?.get?.parameters ?? []) if (p.name === 'sortBy') p.schema = { type: 'string', enum: fields, default: 'createdAt' };
  }
  // money is text with digits and optional decimals (no commas); answers come back with two decimals
  const walk = (n) => {
    if (Array.isArray(n)) return n.forEach(walk);
    if (n && typeof n === 'object') {
      for (const k of MONEY) {
        if (n[k] && n[k].type === 'string') {
          n[k].pattern = MONEY_PATTERN;
          n[k].description = 'Amount as text: digits with optional decimals, no commas, for example 85000 or 85000.50. Answers carry two decimals (85000.50).';
          n[k].example = '85000.50';
        }
      }
      Object.values(n).forEach(walk);
    }
  };
  walk(spec.components.schemas);
  const add = (path, method, code, description) => {
    const op = spec.paths[path]?.[method];
    if (op) op.responses[code] = { description, content: { 'application/json': { schema: { $ref: '#/components/schemas/ErrorResponse' } } } };
  };
  // bulk delete answers the deleted keys (Q15) instead of the raw AWS result
  spec.components.schemas.FileController_bulkDeleteResponse = { type: 'object', required: ['deletedFiles'], properties: { deletedFiles: { type: 'array', items: { type: 'string' }, description: 'The keys that were deleted' } } };
  // a draft with enhancements or queries cannot be deleted (Q10)
  add('/v1/claims/{refNumber}', 'delete', '409', 'The claim has enhancements or queries');
  // no storage configured (HMS_STORAGE_PROVIDER=none)
  for (const [path, method] of [['/v1/file/upload', 'post'], ['/v1/file/bulkUpload', 'post'], ['/v1/file/download-url', 'get']]) add(path, method, '503', 'File storage is not configured');
  add('/v1/leads', 'post', '503', 'Lead intake is not configured (no website key)');
  // public health check (replaces GET /v1, which needed a token)
  spec.paths['/actuator/health'] = { get: { operationId: 'health', summary: 'Health check (public)', description: 'Used by load balancers and deployments.', tags: ['Health'], security: [], responses: { 200: { description: 'The service is up', content: { 'application/json': { schema: { type: 'object', required: ['status'], properties: { status: { type: 'string', example: 'UP' } } } } } } } } };
  // service facts, public and read-only (no database writes)
  spec.paths['/v1/system/info'] = { get: { operationId: 'systemInfo', summary: 'Service name, version and database time (public)', tags: ['Health'], security: [], responses: { 200: { description: 'Service facts', content: { 'application/json': { schema: { type: 'object', required: ['name', 'version', 'databaseTime'], properties: { name: { type: 'string', example: 'ospital-api' }, version: { type: 'string', example: 'dev' }, databaseTime: { type: 'string', format: 'date-time' } } } } } } } } };
  // hospital users cannot read another hospital's user (Q6)
  const one = spec.paths['/v1/users/{id}']?.get;
  if (one) { one.description = 'Admins read any user. A hospital reads itself and its managers; a manager itself and its hospital. Anyone else gets 403.'; add('/v1/users/{id}', 'get', '403', 'Not allowed to read that user'); }
}
javaDeltas();

// Remove examples that contradict their declared type (Spectral errors).
(function walk(n) {
  if (Array.isArray(n)) return n.forEach(walk);
  if (n && typeof n === 'object') {
    if ('example' in n && n.type) {
      const t = typeof n.example;
      const ok = n.type === 'array' ? Array.isArray(n.example) : n.type === 'number' || n.type === 'integer' ? t === 'number' : n.type === 'string' ? t === 'string' : true;
      if (!ok) delete n.example;
    }
    Object.values(n).forEach(walk);
  }
})(spec);

const tagNames = new Set();
for (const item of Object.values(spec.paths)) for (const op of Object.values(item)) { (op.tags ?? []).forEach((x) => tagNames.add(x)); if (!op.description && op.summary) op.description = op.summary; }
spec.tags = [...tagNames].map((name) => ({ name }));
spec.info.contact = { name: 'Nextloop' };
const refs = JSON.stringify(spec.paths) + JSON.stringify(spec.components.securitySchemes ?? {});
for (let i = 0; i < 3; i++) { const all = JSON.stringify(spec); for (const k of Object.keys(spec.components.schemas)) if (!all.includes('#/components/schemas/' + k + '"')) delete spec.components.schemas[k]; }
const header = '# Generated by test/golden/tools/build-openapi.mjs from the PoC export, the recorded traffic and the decided differences of the Java service. Do not edit by hand.\n';
fs.writeFileSync(specFile, header + yaml.dump(spec, { lineWidth: 120, noRefs: true }));
console.log(`operations ${ops}, without recordings ${withoutRec.length}`, withoutRec, 'unmatched', unmatched);
