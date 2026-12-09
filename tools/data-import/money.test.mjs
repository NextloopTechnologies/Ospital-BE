import test from 'node:test';
import assert from 'node:assert/strict';
import { parseMoney } from './money.mjs';

test('plain numbers pass without a note', () => {
  assert.deepEqual(parseMoney('1500'), { value: '1500.00', note: null });
  assert.deepEqual(parseMoney('99.5'), { value: '99.50', note: null });
});
test('Indian grouping, currency marks and /- are cleaned and reported', () => {
  assert.equal(parseMoney('1,50,000').value, '150000.00');
  assert.equal(parseMoney('₹ 2,500/-').value, '2500.00');
  assert.equal(parseMoney('Rs. 750 only').value, '750.00');
  assert.match(parseMoney('1,50,000').note, /cleaned/);
});
test('empty is null without a note; junk is null with a note', () => {
  assert.deepEqual(parseMoney(null), { value: null, note: null });
  assert.deepEqual(parseMoney('  '), { value: null, note: null });
  assert.match(parseMoney('about 2 lakh').note, /not a number/);
});
test('extra decimals are rounded and reported; huge values are dropped', () => {
  assert.match(parseMoney('10.456').note, /rounded/);
  assert.match(parseMoney('99999999999999').note, /too large/);
});
