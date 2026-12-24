// node tree.mjs <profile> <root substring> <minPct of total> <maxDepth>
import { readFileSync } from 'node:fs';
const [path, root, minArg, depthArg] = process.argv.slice(2);
const p = JSON.parse(readFileSync(path, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const self = new Map();
for (const s of p.samples) self.set(s, (self.get(s) ?? 0) + 1);
const total = p.samples.length;
const incl = new Map();
const calc = (id) => { let t = self.get(id) ?? 0; for (const c of byId.get(id).children ?? []) t += calc(c); incl.set(id, t); return t; };
calc(p.nodes[0].id);
const name = (id) => (byId.get(id).callFrame.functionName || '(anon)').replace(/^com\.legend\.(\w+\.)*/, '').replace(/^java\.(\w+\.)*/, 'j.');
const min = Number(minArg) / 100 * total, maxDepth = Number(depthArg);
// merge same-named roots: collect all nodes matching root whose ancestors do not match
const roots = [];
const find = (id, inside) => { const m = (byId.get(id).callFrame.functionName||'').includes(root); if (m && !inside) roots.push(id); for (const c of byId.get(id).children ?? []) find(c, inside || m); };
find(p.nodes[0].id, false);
// merged tree printing: group children by name
const print = (ids, depth) => {
  const t = ids.reduce((a, i) => a + incl.get(i), 0);
  const s = ids.reduce((a, i) => a + (self.get(i) ?? 0), 0);
  if (t < min) return;
  console.log(`${' '.repeat(depth)}${(100 * t / total).toFixed(2)}% (self ${(100 * s / total).toFixed(2)}) ${name(ids[0])}`);
  if (depth >= maxDepth) return;
  const groups = new Map();
  for (const i of ids) for (const c of byId.get(i).children ?? []) { const k = name(c); if (!groups.has(k)) groups.set(k, []); groups.get(k).push(c); }
  [...groups.values()].sort((a, b) => b.reduce((x, i) => x + incl.get(i), 0) - a.reduce((x, i) => x + incl.get(i), 0)).forEach((g) => print(g, depth + 1));
};
print(roots, 0);
