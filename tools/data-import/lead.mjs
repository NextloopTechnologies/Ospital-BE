// Lead columns are narrower than the PoC's text columns. A lead is never dropped for that: long
// values are cut to the limit and the full original text goes into the report.
export const LEAD_LIMITS = { name: 100, hospital: 150, phone: 20, email: 150, city: 80, volume: 40, message: 2000, source: 40 };

export function fitLead(lead, report) {
  const out = { ...lead };
  for (const [field, max] of Object.entries(LEAD_LIMITS)) {
    const v = lead[field];
    if (typeof v === 'string' && v.length > max) {
      out[field] = v.slice(0, max);
      report.push({ table: 'Lead', id: lead.id, field, note: `cut from ${v.length} to ${max} characters; original: ${JSON.stringify(v)}` });
    }
  }
  return out;
}
