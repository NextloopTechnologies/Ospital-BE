import test from 'node:test';
import assert from 'node:assert/strict';
import { fitLead } from './lead.mjs';

test('short leads pass unchanged', () => {
  const report = [];
  const lead = { id: '1', name: 'Dr. A', phone: '+91 98765 43210' };
  assert.deepEqual(fitLead(lead, report), lead);
  assert.equal(report.length, 0);
});
test('a long value is cut, the row is kept, and the original is in the report', () => {
  const report = [];
  const out = fitLead({ id: '2', name: 'x'.repeat(130), phone: '1' }, report);
  assert.equal(out.name.length, 100);
  assert.equal(report.length, 1);
  assert.match(report[0].note, /original: "x{130}"/);
});
