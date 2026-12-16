// One-way import from the NestJS/Prisma database into the Java service's schemas.
//   SOURCE_DATABASE_URL=postgres://...  TARGET_DATABASE_URL=postgres://...  node tools/data-import/import.mjs [--dry-run]
// The source is only read. Everything is written in one transaction; --dry-run rolls it back.
// Ids are kept. Money text is converted; every conversion and every skipped row is printed and
// saved to tools/data-import/report-<time>.json (git-ignored). See docs/migration/data-import.md.
import pg from 'pg';
import { writeFileSync } from 'node:fs';
import { parseMoney } from './money.mjs';
import { fitLead } from './lead.mjs';

// Prisma stores timestamp(3) without time zone, always UTC; read it as UTC, not as local time.
pg.types.setTypeParser(1114, (s) => new Date(s.replace(' ', 'T') + 'Z'));

const dryRun = process.argv.includes('--dry-run');
const src = new pg.Client({ connectionString: need('SOURCE_DATABASE_URL') });
const dst = new pg.Client({ connectionString: need('TARGET_DATABASE_URL') });
const report = { startedAt: new Date().toISOString(), dryRun, counts: {}, cleanups: [], skipped: [] };
const MONEY = ['settlementAmount', 'actualQuotedAmount', 'totalBill', 'totalApproval', 'tds', 'deduction', 'provisionalAmount'];
const ROLES = ['SUPER_ADMIN', 'ADMIN', 'HOSPITAL_MANAGER', 'HOSPITAL'];

function need(name) {
  if (!process.env[name]) { console.error(`Missing ${name}`); process.exit(2); }
  return process.env[name];
}
const cleanup = (table, id, field, note) => report.cleanups.push({ table, id, field, note });
const skip = (table, id, reason) => report.skipped.push({ table, id, reason });
const q = async (c, sql, params) => (await c.query(sql, params)).rows;

async function insert(table, cols, rows) {
  let n = 0;
  for (const r of rows) {
    const ph = cols.map((_, i) => `$${i + 1}`).join(',');
    await dst.query(`insert into ${table} (${cols.join(',')}) values (${ph})`, cols.map((c) => r[c]));
    n++;
  }
  report.counts[table] = { inserted: n };
  return n;
}

async function main() {
  await src.connect(); await dst.connect();
  await src.query('set default_transaction_read_only = on');
  const tables = ['hospitals.hospital', 'identity.app_user', 'hospitals.patient', 'claims.claim', 'claims.enhancement',
    'claims.query', 'claims.document', 'comms.comment', 'comms.notification', 'audit.activity_log', 'leads.lead'];
  for (const t of tables) {
    const [{ c }] = await q(dst, `select count(*)::int c from ${t}`);
    if (c > 0) throw new Error(`Target table ${t} already has ${c} rows. Use an empty database.`);
  }
  await dst.query('begin');
  try {
    // users and hospitals
    const users = await q(src, 'select * from "User" order by "createdAt"');
    const hospitalIds = new Set(users.filter((u) => u.role === 'HOSPITAL').map((u) => u.id));
    const seenEmails = new Map();
    const hospitals = [];
    const appUsers = [];
    for (const u of users) {
      if (!ROLES.includes(u.role)) { throw new Error(`User ${u.id}: unknown role ${u.role}`); }
      const email = u.email.trim().toLowerCase();
      if (email !== u.email) cleanup('User', u.id, 'email', `lower-cased "${u.email}"`);
      if (seenEmails.has(email)) throw new Error(`Users ${seenEmails.get(email)} and ${u.id} share the email ${email} once lower-cased. Resolve in the source first.`);
      seenEmails.set(email, u.id);
      let hospitalId = u.hospitalId;
      if (u.role === 'HOSPITAL_MANAGER' && hospitalId && !hospitalIds.has(hospitalId)) {
        cleanup('User', u.id, 'hospitalId', `manager points to ${hospitalId}, which is not a HOSPITAL user; link removed`);
        hospitalId = null;
      }
      if (u.role === 'HOSPITAL') hospitalId = u.id; // V7: a hospital login points at its own hospital
      else if (u.role !== 'HOSPITAL_MANAGER' && hospitalId) { cleanup('User', u.id, 'hospitalId', `ignored for role ${u.role}`); hospitalId = null; }
      if (u.role === 'HOSPITAL') {
        hospitals.push({ id: u.id, name: u.name, hospital_name: u.hospitalName, rate_list_file_names: u.rateListFileNames || [], rate_list_url: u.rateListUrl, created_at: u.createdAt, updated_at: u.updatedAt });
      }
      appUsers.push({ id: u.id, email, password_hash: u.password, name: u.name, address: u.address, profile_file_name: u.profileFileName, profile_url: u.profileUrl, role: u.role, hospital_id: hospitalId, created_at: u.createdAt, updated_at: u.updatedAt });
    }
    await insert('hospitals.hospital', ['id', 'name', 'hospital_name', 'rate_list_file_names', 'rate_list_url', 'created_at', 'updated_at'], hospitals);
    await insert('identity.app_user', ['id', 'email', 'password_hash', 'name', 'address', 'profile_file_name', 'profile_url', 'role', 'hospital_id', 'created_at', 'updated_at'], appUsers);

    const patients = await q(src, 'select * from "Patient" order by "createdAt"');
    const patientHospital = new Map();
    await insert('hospitals.patient', ['id', 'name', 'age', 'url', 'file_name', 'hospital_id', 'created_at'], patients.map((p) => {
      let h = p.hospitalUserId;
      if (h && !hospitalIds.has(h)) { cleanup('Patient', p.id, 'hospitalUserId', `${h} is not a HOSPITAL user; set to null`); h = null; }
      patientHospital.set(p.id, h);
      return { id: p.id, name: p.name, age: p.age, url: p.url, file_name: p.fileName, hospital_id: h, created_at: p.createdAt };
    }));

    const claims = await q(src, 'select * from "InsuranceRequest" order by "createdAt"');
    const claimRows = claims.map((c) => {
      const row = {
        id: c.id, ref_number: c.refNumber, patient_id: c.patientId, hospital_id: patientHospital.get(c.patientId) ?? null,
        description: c.description, doctor_name: c.doctorName, is_pre_auth: c.isPreAuth, insurance_company: c.insuranceCompany,
        tpa_name: c.tpaName, assigned_to: c.assignedTo, status: c.status, additional_notes: c.additionalNotes,
        discharge_summary: c.dischargeSummary, settlement_summary: c.settlementSummary, transaction_id: c.transactionId,
        settlement_date: c.settlementDate, updated_settlement_date: c.updatedSettlementDate, date_of_admission: c.dateOfAdmission,
        date_of_discharge: c.dateOfDischarge, diagnosis: c.diagnosis, created_at: c.createdAt, updated_at: c.updatedAt,
      };
      for (const f of MONEY) {
        const { value, note } = parseMoney(c[f]);
        if (note) cleanup('InsuranceRequest', c.refNumber, f, note);
        row[f.replace(/[A-Z]/g, (m) => '_' + m.toLowerCase())] = value;
      }
      return row;
    });
    const claimCols = Object.keys(claimRows[0] ?? {});
    if (claimRows.length) await insert('claims.claim', claimCols, claimRows); else report.counts['claims.claim'] = { inserted: 0 };

    // V9: the claim reference sequence continues after the highest imported number
    await dst.query("select setval('claims.claim_ref_seq', coalesce((select max(substring(ref_number from 5)::bigint) from claims.claim where ref_number ~ '^CLM-[0-9]+ ['id', 'claim_id', 'number_of_days', 'doctor_name', 'raised_at', 'responded_at', 'notes', 'discharge_summary', 'settlement_summary', 'status'],
      (await q(src, 'select * from "Enhancement" order by "raisedAt"')).map((e) => ({ id: e.id, claim_id: e.insuranceRequestId, number_of_days: e.numberOfDays, doctor_name: e.doctorName, raised_at: e.raisedAt, responded_at: e.respondedAt, notes: e.notes, discharge_summary: e.dischargeSummary, settlement_summary: e.settlementSummary, status: e.status })));
    await insert('claims.query', ['id', 'claim_id', 'enhancement_id', 'notes', 'resolved_remarks', 'is_resolved', 'raised_at'],
      (await q(src, 'select * from "Query" order by "raisedAt"')).map((x) => ({ id: x.id, claim_id: x.insuranceRequestId, enhancement_id: x.enhancementId, notes: x.notes, resolved_remarks: x.resolvedRemarks, is_resolved: x.isResolved, raised_at: x.raisedAt })));
    await insert('claims.document', ['id', 'url', 'file_name', 'type', 'remark', 'uploaded_by', 'claim_id', 'enhancement_id', 'query_id', 'uploaded_at'],
      (await q(src, 'select * from "Document" order by "uploadedAt"')).map((d) => ({ id: d.id, url: d.url, file_name: d.fileName, type: d.type, remark: d.remark, uploaded_by: d.uploadedBy, claim_id: d.insuranceRequestId, enhancement_id: d.enhancementId, query_id: d.queryId, uploaded_at: d.uploadedAt })));
    await insert('comms.comment', ['id', 'text', 'type', 'claim_id', 'hospital_id', 'file_url', 'is_read', 'created_by', 'created_at'],
      (await q(src, 'select * from "Comment" order by "createdAt"')).map((c) => {
        let h = c.hospitalId;
        if (h && !hospitalIds.has(h)) { cleanup('Comment', c.id, 'hospitalId', `${h} is not a HOSPITAL user; set to null`); h = null; }
        return { id: c.id, text: c.text, type: c.type, claim_id: c.insuranceRequestId, hospital_id: h, file_url: c.fileUrl, is_read: c.isRead, created_by: c.createdBy, created_at: c.createdAt };
      }));
    await insert('comms.notification', ['id', 'user_id', 'message', 'is_read', 'created_at'],
      (await q(src, 'select * from "Notification" order by "createdAt"')).map((n) => ({ id: n.id, user_id: n.userId, message: n.message, is_read: n.isRead, created_at: n.createdAt })));
    await insert('audit.activity_log', ['id', 'user_id', 'action', 'target_type', 'target_id', 'occurred_at'],
      (await q(src, 'select * from "ActivityLog" order by "timestamp"')).map((a) => ({ id: a.id, user_id: a.userId, action: a.action, target_type: a.targetType, target_id: a.targetId, occurred_at: a.timestamp })));

    const leads = [];
    for (const l0 of await q(src, 'select * from "Lead" order by "createdAt"')) {
      const l = fitLead(l0, report.cleanups);
      leads.push({ id: l.id, name: l.name, hospital: l.hospital, phone: l.phone, email: l.email, city: l.city, volume: l.volume, message: l.message, source: l.source, status: l.status, created_at: l.createdAt, updated_at: l.updatedAt });
    }
    await insert('leads.lead', ['id', 'name', 'hospital', 'phone', 'email', 'city', 'volume', 'message', 'source', 'status', 'created_at', 'updated_at'], leads);

    // verification: every source row is either in the target or listed as skipped
    const checks = [['User', 'identity.app_user'], ['Patient', 'hospitals.patient'], ['InsuranceRequest', 'claims.claim'], ['Enhancement', 'claims.enhancement'],
      ['Query', 'claims.query'], ['Document', 'claims.document'], ['Comment', 'comms.comment'], ['Notification', 'comms.notification'], ['ActivityLog', 'audit.activity_log'], ['Lead', 'leads.lead']];
    let bad = 0;
    for (const [s, t] of checks) {
      const [{ c: a }] = await q(src, `select count(*)::int c from "${s}"`);
      const [{ c: b }] = await q(dst, `select count(*)::int c from ${t}`);
      const skipped = report.skipped.filter((x) => x.table === s).length;
      report.counts[t] = { source: a, target: b, skipped };
      if (a !== b + skipped) { bad++; console.error(`COUNT MISMATCH ${s}: source ${a}, target ${b}, skipped ${skipped}`); }
    }
    const [{ c: hs }] = await q(src, `select count(*)::int c from "User" where role = 'HOSPITAL'`);
    const [{ c: ht }] = await q(dst, 'select count(*)::int c from hospitals.hospital');
    if (hs !== ht) { bad++; console.error(`COUNT MISMATCH hospitals: ${hs} vs ${ht}`); }
    if (bad) throw new Error('Row counts do not match; nothing was written.');
    await dst.query(dryRun ? 'rollback' : 'commit');
  } catch (e) {
    await dst.query('rollback').catch(() => {});
    report.error = String(e.message || e);
    throw e;
  } finally {
    report.finishedAt = new Date().toISOString();
    const file = new URL(`./report-${Date.now()}.json`, import.meta.url);
    writeFileSync(file, JSON.stringify(report, null, 2));
    console.log(JSON.stringify({ counts: report.counts, cleanups: report.cleanups.length, skipped: report.skipped.length }, null, 2));
    console.log(`Report: ${file.pathname}`);
    await src.end(); await dst.end();
  }
}
main().then(() => console.log(dryRun ? 'Dry run finished, nothing written.' : 'Import finished.')).catch((e) => { console.error('FAILED:', e.message); process.exit(1); });
), 1), exists (select 1 from claims.claim where ref_number ~ '^CLM-[0-9]+ ['id', 'claim_id', 'number_of_days', 'doctor_name', 'raised_at', 'responded_at', 'notes', 'discharge_summary', 'settlement_summary', 'status'],
      (await q(src, 'select * from "Enhancement" order by "raisedAt"')).map((e) => ({ id: e.id, claim_id: e.insuranceRequestId, number_of_days: e.numberOfDays, doctor_name: e.doctorName, raised_at: e.raisedAt, responded_at: e.respondedAt, notes: e.notes, discharge_summary: e.dischargeSummary, settlement_summary: e.settlementSummary, status: e.status })));
    await insert('claims.query', ['id', 'claim_id', 'enhancement_id', 'notes', 'resolved_remarks', 'is_resolved', 'raised_at'],
      (await q(src, 'select * from "Query" order by "raisedAt"')).map((x) => ({ id: x.id, claim_id: x.insuranceRequestId, enhancement_id: x.enhancementId, notes: x.notes, resolved_remarks: x.resolvedRemarks, is_resolved: x.isResolved, raised_at: x.raisedAt })));
    await insert('claims.document', ['id', 'url', 'file_name', 'type', 'remark', 'uploaded_by', 'claim_id', 'enhancement_id', 'query_id', 'uploaded_at'],
      (await q(src, 'select * from "Document" order by "uploadedAt"')).map((d) => ({ id: d.id, url: d.url, file_name: d.fileName, type: d.type, remark: d.remark, uploaded_by: d.uploadedBy, claim_id: d.insuranceRequestId, enhancement_id: d.enhancementId, query_id: d.queryId, uploaded_at: d.uploadedAt })));
    await insert('comms.comment', ['id', 'text', 'type', 'claim_id', 'hospital_id', 'file_url', 'is_read', 'created_by', 'created_at'],
      (await q(src, 'select * from "Comment" order by "createdAt"')).map((c) => {
        let h = c.hospitalId;
        if (h && !hospitalIds.has(h)) { cleanup('Comment', c.id, 'hospitalId', `${h} is not a HOSPITAL user; set to null`); h = null; }
        return { id: c.id, text: c.text, type: c.type, claim_id: c.insuranceRequestId, hospital_id: h, file_url: c.fileUrl, is_read: c.isRead, created_by: c.createdBy, created_at: c.createdAt };
      }));
    await insert('comms.notification', ['id', 'user_id', 'message', 'is_read', 'created_at'],
      (await q(src, 'select * from "Notification" order by "createdAt"')).map((n) => ({ id: n.id, user_id: n.userId, message: n.message, is_read: n.isRead, created_at: n.createdAt })));
    await insert('audit.activity_log', ['id', 'user_id', 'action', 'target_type', 'target_id', 'occurred_at'],
      (await q(src, 'select * from "ActivityLog" order by "timestamp"')).map((a) => ({ id: a.id, user_id: a.userId, action: a.action, target_type: a.targetType, target_id: a.targetId, occurred_at: a.timestamp })));

    const leads = [];
    for (const l0 of await q(src, 'select * from "Lead" order by "createdAt"')) {
      const l = fitLead(l0, report.cleanups);
      leads.push({ id: l.id, name: l.name, hospital: l.hospital, phone: l.phone, email: l.email, city: l.city, volume: l.volume, message: l.message, source: l.source, status: l.status, created_at: l.createdAt, updated_at: l.updatedAt });
    }
    await insert('leads.lead', ['id', 'name', 'hospital', 'phone', 'email', 'city', 'volume', 'message', 'source', 'status', 'created_at', 'updated_at'], leads);

    // verification: every source row is either in the target or listed as skipped
    const checks = [['User', 'identity.app_user'], ['Patient', 'hospitals.patient'], ['InsuranceRequest', 'claims.claim'], ['Enhancement', 'claims.enhancement'],
      ['Query', 'claims.query'], ['Document', 'claims.document'], ['Comment', 'comms.comment'], ['Notification', 'comms.notification'], ['ActivityLog', 'audit.activity_log'], ['Lead', 'leads.lead']];
    let bad = 0;
    for (const [s, t] of checks) {
      const [{ c: a }] = await q(src, `select count(*)::int c from "${s}"`);
      const [{ c: b }] = await q(dst, `select count(*)::int c from ${t}`);
      const skipped = report.skipped.filter((x) => x.table === s).length;
      report.counts[t] = { source: a, target: b, skipped };
      if (a !== b + skipped) { bad++; console.error(`COUNT MISMATCH ${s}: source ${a}, target ${b}, skipped ${skipped}`); }
    }
    const [{ c: hs }] = await q(src, `select count(*)::int c from "User" where role = 'HOSPITAL'`);
    const [{ c: ht }] = await q(dst, 'select count(*)::int c from hospitals.hospital');
    if (hs !== ht) { bad++; console.error(`COUNT MISMATCH hospitals: ${hs} vs ${ht}`); }
    if (bad) throw new Error('Row counts do not match; nothing was written.');
    await dst.query(dryRun ? 'rollback' : 'commit');
  } catch (e) {
    await dst.query('rollback').catch(() => {});
    report.error = String(e.message || e);
    throw e;
  } finally {
    report.finishedAt = new Date().toISOString();
    const file = new URL(`./report-${Date.now()}.json`, import.meta.url);
    writeFileSync(file, JSON.stringify(report, null, 2));
    console.log(JSON.stringify({ counts: report.counts, cleanups: report.cleanups.length, skipped: report.skipped.length }, null, 2));
    console.log(`Report: ${file.pathname}`);
    await src.end(); await dst.end();
  }
}
main().then(() => console.log(dryRun ? 'Dry run finished, nothing written.' : 'Import finished.')).catch((e) => { console.error('FAILED:', e.message); process.exit(1); });
))");
    await insert('claims.enhancement', ['id', 'claim_id', 'number_of_days', 'doctor_name', 'raised_at', 'responded_at', 'notes', 'discharge_summary', 'settlement_summary', 'status'],
      (await q(src, 'select * from "Enhancement" order by "raisedAt"')).map((e) => ({ id: e.id, claim_id: e.insuranceRequestId, number_of_days: e.numberOfDays, doctor_name: e.doctorName, raised_at: e.raisedAt, responded_at: e.respondedAt, notes: e.notes, discharge_summary: e.dischargeSummary, settlement_summary: e.settlementSummary, status: e.status })));
    await insert('claims.query', ['id', 'claim_id', 'enhancement_id', 'notes', 'resolved_remarks', 'is_resolved', 'raised_at'],
      (await q(src, 'select * from "Query" order by "raisedAt"')).map((x) => ({ id: x.id, claim_id: x.insuranceRequestId, enhancement_id: x.enhancementId, notes: x.notes, resolved_remarks: x.resolvedRemarks, is_resolved: x.isResolved, raised_at: x.raisedAt })));
    await insert('claims.document', ['id', 'url', 'file_name', 'type', 'remark', 'uploaded_by', 'claim_id', 'enhancement_id', 'query_id', 'uploaded_at'],
      (await q(src, 'select * from "Document" order by "uploadedAt"')).map((d) => ({ id: d.id, url: d.url, file_name: d.fileName, type: d.type, remark: d.remark, uploaded_by: d.uploadedBy, claim_id: d.insuranceRequestId, enhancement_id: d.enhancementId, query_id: d.queryId, uploaded_at: d.uploadedAt })));
    await insert('comms.comment', ['id', 'text', 'type', 'claim_id', 'hospital_id', 'file_url', 'is_read', 'created_by', 'created_at'],
      (await q(src, 'select * from "Comment" order by "createdAt"')).map((c) => {
        let h = c.hospitalId;
        if (h && !hospitalIds.has(h)) { cleanup('Comment', c.id, 'hospitalId', `${h} is not a HOSPITAL user; set to null`); h = null; }
        return { id: c.id, text: c.text, type: c.type, claim_id: c.insuranceRequestId, hospital_id: h, file_url: c.fileUrl, is_read: c.isRead, created_by: c.createdBy, created_at: c.createdAt };
      }));
    await insert('comms.notification', ['id', 'user_id', 'message', 'is_read', 'created_at'],
      (await q(src, 'select * from "Notification" order by "createdAt"')).map((n) => ({ id: n.id, user_id: n.userId, message: n.message, is_read: n.isRead, created_at: n.createdAt })));
    await insert('audit.activity_log', ['id', 'user_id', 'action', 'target_type', 'target_id', 'occurred_at'],
      (await q(src, 'select * from "ActivityLog" order by "timestamp"')).map((a) => ({ id: a.id, user_id: a.userId, action: a.action, target_type: a.targetType, target_id: a.targetId, occurred_at: a.timestamp })));

    const leads = [];
    for (const l0 of await q(src, 'select * from "Lead" order by "createdAt"')) {
      const l = fitLead(l0, report.cleanups);
      leads.push({ id: l.id, name: l.name, hospital: l.hospital, phone: l.phone, email: l.email, city: l.city, volume: l.volume, message: l.message, source: l.source, status: l.status, created_at: l.createdAt, updated_at: l.updatedAt });
    }
    await insert('leads.lead', ['id', 'name', 'hospital', 'phone', 'email', 'city', 'volume', 'message', 'source', 'status', 'created_at', 'updated_at'], leads);

    // verification: every source row is either in the target or listed as skipped
    const checks = [['User', 'identity.app_user'], ['Patient', 'hospitals.patient'], ['InsuranceRequest', 'claims.claim'], ['Enhancement', 'claims.enhancement'],
      ['Query', 'claims.query'], ['Document', 'claims.document'], ['Comment', 'comms.comment'], ['Notification', 'comms.notification'], ['ActivityLog', 'audit.activity_log'], ['Lead', 'leads.lead']];
    let bad = 0;
    for (const [s, t] of checks) {
      const [{ c: a }] = await q(src, `select count(*)::int c from "${s}"`);
      const [{ c: b }] = await q(dst, `select count(*)::int c from ${t}`);
      const skipped = report.skipped.filter((x) => x.table === s).length;
      report.counts[t] = { source: a, target: b, skipped };
      if (a !== b + skipped) { bad++; console.error(`COUNT MISMATCH ${s}: source ${a}, target ${b}, skipped ${skipped}`); }
    }
    const [{ c: hs }] = await q(src, `select count(*)::int c from "User" where role = 'HOSPITAL'`);
    const [{ c: ht }] = await q(dst, 'select count(*)::int c from hospitals.hospital');
    if (hs !== ht) { bad++; console.error(`COUNT MISMATCH hospitals: ${hs} vs ${ht}`); }
    if (bad) throw new Error('Row counts do not match; nothing was written.');
    await dst.query(dryRun ? 'rollback' : 'commit');
  } catch (e) {
    await dst.query('rollback').catch(() => {});
    report.error = String(e.message || e);
    throw e;
  } finally {
    report.finishedAt = new Date().toISOString();
    const file = new URL(`./report-${Date.now()}.json`, import.meta.url);
    writeFileSync(file, JSON.stringify(report, null, 2));
    console.log(JSON.stringify({ counts: report.counts, cleanups: report.cleanups.length, skipped: report.skipped.length }, null, 2));
    console.log(`Report: ${file.pathname}`);
    await src.end(); await dst.end();
  }
}
main().then(() => console.log(dryRun ? 'Dry run finished, nothing written.' : 'Import finished.')).catch((e) => { console.error('FAILED:', e.message); process.exit(1); });
