// phases.mjs <profiles,..> <runs> name=substr[|substr].. : each sample goes to the innermost named frame on its stack
import { readFileSync } from 'node:fs';
const [paths, runsArg, ...defs] = process.argv.slice(2); const fs = paths.split(','), div = Number(runsArg) * fs.length; const D = defs.map(d => { const [n, s] = d.split('='); return [n, s.split('|')]; }); const out = new Map(); let all = 0;
for (const f of fs) { const p = JSON.parse(readFileSync(f)); const by = new Map(p.nodes.map(x => [x.id, x])); const tm = new Map(); p.samples.forEach((s, i) => tm.set(s, (tm.get(s) ?? 0) + (p.timeDeltas[i] ?? 0) / 1000));
  const walk = (id, cur) => { const n = by.get(id), k = n.callFrame.functionName || '(anon)'; for (const [name, subs] of D) if (subs.some(s => k.includes(s))) { cur = name; break; } const t = tm.get(id) ?? 0; if (t) { out.set(cur, (out.get(cur) ?? 0) + t); all += t; } for (const c of n.children ?? []) walk(c, cur); }; walk(p.nodes[0].id, 'rest'); }
console.log('all ' + (all / div).toFixed(0) + ' ms a run'); for (const [k, v] of [...out].sort((a, b) => b[1] - a[1])) console.log((v / div).toFixed(1).padStart(7) + ' ' + (100 * v / all).toFixed(1).padStart(5) + '%  ' + k);
