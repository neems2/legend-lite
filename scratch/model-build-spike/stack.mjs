// the commonest ancestor chains (com.legend frames only) above a function
import { readFileSync } from 'node:fs';
const [path, target, depth] = process.argv.slice(2);
const p = JSON.parse(readFileSync(path, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map(); for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
const hits = new Map(); for (const s of p.samples) hits.set(s, (hits.get(s) ?? 0) + 1);
const name = (id) => byId.get(id).callFrame.functionName || '(anon)';
const agg = new Map();
for (const [id, h] of hits) {
  const chain = []; for (let c = id; c !== undefined; c = parent.get(c)) chain.push(name(c));
  const i = chain.findIndex((k) => k.includes(target)); if (i < 0) continue;
  const above = chain.slice(i + 1).filter((k) => k.startsWith('com.legend') && !k.includes('lambda') && !k.endsWith('@caller')).slice(0, Number(depth ?? 5)).map((k) => k.replace(/^com\.legend\.(\w+\.)*/, ''));
  const key = above.join(' < '); agg.set(key, (agg.get(key) ?? 0) + h);
}
[...agg].sort((a, b) => b[1] - a[1]).slice(0, 6).forEach(([k, v]) => console.log((100 * v / p.samples.length).toFixed(2) + '%  ' + k));
