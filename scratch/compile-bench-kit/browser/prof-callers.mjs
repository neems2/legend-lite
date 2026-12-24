// Scratch: inclusive samples of a function, split by its nearest different-named ancestor.
//   node prof-callers.mjs <profile.json> <fn-substring> <topN>
import { readFileSync } from 'node:fs';
const [path, fn, topArg] = process.argv.slice(2);
const p = JSON.parse(readFileSync(path, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map();
for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
const hits = new Map();
for (const s of p.samples) hits.set(s, (hits.get(s) ?? 0) + 1);
const name = (id) => byId.get(id).callFrame.functionName || '(anon)';
const agg = new Map();
let incl = 0;
for (const [id, h] of hits) {
  let top;
  for (let cur = id; cur !== undefined; cur = parent.get(cur)) if (name(cur).includes(fn)) top = cur;   // outermost
  if (top === undefined) continue;
  incl += h;
  const up = parent.get(top);
  const k = up === undefined ? '-' : name(up);
  agg.set(k, (agg.get(k) ?? 0) + h);
}
console.log(fn + ': inclusive ' + (100 * incl / p.samples.length).toFixed(2) + '% of all samples');
for (const [k, h] of [...agg].sort((a, b) => b[1] - a[1]).slice(0, Number(topArg))) console.log((100 * h / p.samples.length).toFixed(2).padStart(6) + '%  ' + k.replace(/com\.legend\.(\w+\.)*/g, ''));
