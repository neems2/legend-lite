// Scratch: the immediate parents of a function's self samples. usage: node prof-parents.mjs <profile.json> <leaf-substring> <topN>
import { readFileSync } from 'node:fs';
const [path, leaf, topArg] = process.argv.slice(2);
const p = JSON.parse(readFileSync(path, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map();
for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
const hits = new Map();
for (const s of p.samples) hits.set(s, (hits.get(s) ?? 0) + 1);
const name = (id) => id === undefined ? '-' : (byId.get(id).callFrame.functionName || '(anon)');
const agg = new Map();
let self = 0;
for (const [id, h] of hits) {
  if (!name(id).includes(leaf)) continue;
  self += h;
  const k = name(parent.get(id)) + '  <  ' + name(parent.get(parent.get(id)));
  agg.set(k, (agg.get(k) ?? 0) + h);
}
console.log(leaf + ': self ' + (100 * self / p.samples.length).toFixed(2) + '% of all samples');
for (const [k, h] of [...agg].sort((a, b) => b[1] - a[1]).slice(0, Number(topArg))) console.log((100 * h / p.samples.length).toFixed(2).padStart(6) + '%  ' + k.replace(/com\.legend\.(\w+\.)*/g, '').replace(/java\.(\w+\.)*/g, ''));
