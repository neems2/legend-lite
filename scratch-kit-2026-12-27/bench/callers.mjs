// callers.mjs <profiles,..> <runs> <root substr> <top> <function substr>..: own time of each class library function under the root, by the nearest compiler method above it (and the one above that)
import { readFileSync } from 'node:fs';
const [paths, runsArg, root, topArg, ...fns] = process.argv.slice(2); const fs = paths.split(','), div = Number(runsArg) * fs.length; const by1 = new Map(fns.map(f => [f, new Map()]));
const short = (n) => n.replace(/com\.legend\.(\w+\.)*/g, '').replace(/java\.(\w+\.)*/g, 'j.').replace(/@caller/, '');
for (const f of fs) { const p = JSON.parse(readFileSync(f)); const by = new Map(p.nodes.map(x => [x.id, x])); const tm = new Map(); p.samples.forEach((s, i) => tm.set(s, (tm.get(s) ?? 0) + (p.timeDeltas[i] ?? 0) / 1000));
  const walk = (id, inside, own, own2) => { const n = by.get(id); const k = n.callFrame.functionName || '(anon)'; inside = inside || k.includes(root); if (inside && k.startsWith('com.legend') && short(k) !== own) { own2 = own; own = short(k); } const t = tm.get(id) ?? 0;
    if (inside && t) for (const fn of fns) if (k.includes(fn)) { const m = by1.get(fn), key = own + '  <-  ' + own2; m.set(key, (m.get(key) ?? 0) + t); } for (const c of n.children ?? []) walk(c, inside, own, own2); }; walk(p.nodes[0].id, false, '-', '-'); }
for (const [fn, m] of by1) { const all = [...m.values()].reduce((a, b) => a + b, 0); console.log('== ' + fn + ' ' + (all / div).toFixed(2)); for (const [k, v] of [...m].sort((a, b) => b[1] - a[1]).slice(0, Number(topArg))) console.log((v / div).toFixed(2).padStart(6) + '  ' + k.slice(0, 120)); }
