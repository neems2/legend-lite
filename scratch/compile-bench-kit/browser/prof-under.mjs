// Scratch: for samples with <root> on the stack: self time by function ("leaf"), or by the innermost of the named
// functions ("inner"), or the leaf and its nearest com.legend caller ("pair").
//   node prof-under.mjs <profile.json> <root-substring> leaf|inner|pair <topN> [named...]
import { readFileSync } from 'node:fs';
const [path, root, mode, topArg, ...named] = process.argv.slice(2);
const p = JSON.parse(readFileSync(path, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map();
for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
const hits = new Map();
for (const s of p.samples) hits.set(s, (hits.get(s) ?? 0) + 1);
const name = (id) => byId.get(id).callFrame.functionName || '(anon)';
const short = (k) => k.replace(/^com\.legend\.(\w+\.)*/, '').replace(/^java\.(\w+\.)*/, '');
const total = p.samples.length;
const agg = new Map();
let under = 0;
const namedSet = new Set(named);
for (const [id, h] of hits) {
  const chain = [];
  for (let cur = id; cur !== undefined; cur = parent.get(cur)) chain.push(name(cur));
  if (!chain.some((k) => k.includes(root))) continue;
  under += h;
  let key;
  if (mode === 'leaf') key = short(chain[0]);
  else if (mode === 'pair') {
    const caller = chain.slice(1).find((k) => k.startsWith('com.legend'));
    key = short(chain[0]) + '  <  ' + (caller ? short(caller) : '-');
  } else {
    key = '(other)';
    for (const k of chain) { const s = short(k).replace(/@caller$/, ''); if (namedSet.has(s)) { key = s; break; } if (k.includes(root)) break; }
  }
  agg.set(key, (agg.get(key) ?? 0) + h);
}
console.log('samples ' + total + ', under ' + root + ': ' + under + ' (' + (100 * under / total).toFixed(1) + '%); shares are of the samples under it');
for (const [k, h] of [...agg].sort((a, b) => b[1] - a[1]).slice(0, Number(topArg))) console.log((100 * h / under).toFixed(2).padStart(6) + '%  ' + k);
