// Scratch: aggregates a Chromium CPU profile. usage: node prof-agg.mjs <profile.json> self|incl <topN> [filter-regex]
import { readFileSync } from 'node:fs';
const [path, mode, topArg, filter] = process.argv.slice(2);
const p = JSON.parse(readFileSync(path, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map();
for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
const hits = new Map();
for (const s of p.samples) hits.set(s, (hits.get(s) ?? 0) + 1);
const name = (n) => n.callFrame.functionName || '(anon)';
const total = p.samples.length;
const agg = new Map();
const re = filter ? new RegExp(filter) : null;
for (const [id, h] of hits) {
  if (mode === 'self') {
    const k = name(byId.get(id));
    agg.set(k, (agg.get(k) ?? 0) + h);
  } else {
    const seen = new Set();
    for (let cur = id; cur !== undefined; cur = parent.get(cur)) {
      const k = name(byId.get(cur));
      if (!seen.has(k)) { seen.add(k); agg.set(k, (agg.get(k) ?? 0) + h); }
    }
  }
}
const rows = [...agg].filter(([k]) => !re || re.test(k)).sort((a, b) => b[1] - a[1]).slice(0, Number(topArg));
console.log('samples ' + total);
for (const [k, h] of rows) console.log((100 * h / total).toFixed(2).padStart(6) + '%  ' + k);
