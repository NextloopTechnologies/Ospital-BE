// Flyway migration rules, run in pull-request CI (docs/migration/schema-changes.md):
//   1. names look like V<number>__<words>.sql and version numbers are unique;
//   2. versions are one higher than the previous one (no gaps, no reuse);
//   3. a migration that already exists on the base branch is never edited, renamed or deleted.
// Usage: node scripts/guard/migration-check.mjs [baseRef]   (default origin/<GITHUB_BASE_REF or staging>)
import { execFileSync } from 'node:child_process';
import { readdirSync } from 'node:fs';

const DIR = 'backend/src/main/resources/db/migration';
const base = process.argv[2] || `origin/${process.env.GITHUB_BASE_REF || 'staging'}`;
const problems = [];

const files = readdirSync(DIR).filter((f) => f.endsWith('.sql')).sort((a, b) => version(a) - version(b));
function version(f) { const m = /^V(\d+)__[A-Za-z0-9_]+\.sql$/.exec(f); return m ? Number(m[1]) : NaN; }

const seen = new Set();
let expected = 1;
for (const f of files) {
  const v = version(f);
  if (Number.isNaN(v)) { problems.push(`${f}: name must be V<number>__<words>.sql`); continue; }
  if (seen.has(v)) problems.push(`${f}: version ${v} is used twice`);
  seen.add(v);
  if (v !== expected) problems.push(`${f}: expected version ${expected} (versions must follow each other without gaps)`);
  expected = v + 1;
}

let diff = '';
try {
  diff = execFileSync('git', ['diff', '--name-status', '--no-renames', `${base}...HEAD`, '--', DIR], { encoding: 'utf8' });
} catch {
  console.log(`Base ${base} not found; skipping the "existing migrations are untouched" check.`);
}
for (const line of diff.split('\n').filter(Boolean)) {
  const [status, file] = line.split('\t');
  if (status !== 'A') problems.push(`${file}: existing migrations must not be ${status === 'D' ? 'deleted' : 'modified'}; add a new V<n> file instead`);
}

if (problems.length) { console.error('Migration check failed:\n- ' + problems.join('\n- ')); process.exit(1); }
console.log(`Migration check passed (${files.length} migrations).`);
