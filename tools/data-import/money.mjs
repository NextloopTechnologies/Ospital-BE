// Money in the PoC is free text. Returns { value, note }: value is "1234.50" or null; note says
// what was changed or why the value was dropped (null when the text was already a plain number).
export function parseMoney(raw) {
  if (raw === null || raw === undefined) return { value: null, note: null };
  const original = String(raw);
  const trimmed = original.trim();
  if (trimmed === '') return { value: null, note: null };
  const cleaned = trimmed
    .replace(/^(rs\.?|inr|₹)\s*/i, '')
    .replace(/\s*(\/-|only)$/i, '')
    .replace(/[,\s]/g, '');
  if (!/^-?\d+(\.\d+)?$/.test(cleaned)) return { value: null, note: `not a number, set to null: "${original}"` };
  const n = Number(cleaned);
  if (Math.abs(n) >= 1e12) return { value: null, note: `too large for numeric(14,2), set to null: "${original}"` };
  const value = n.toFixed(2);
  if (Number(value) !== n) return { value, note: `rounded "${original}" to ${value}` };
  if (cleaned !== trimmed) return { value, note: `cleaned "${original}" to ${value}` };
  return { value, note: null };
}
