// self and inclusive shares under a root frame, excluding stacks with an excluded frame; share of the root's samples.
// A frame matches a name when it equals it, or contains it where the name ends with '*' (plain text, no regex).
import { readFileSync } from 'node:fs';
const [file, rootRe, exclRe, top, mode] = process.argv.slice(2);
const p = JSON.parse(readFileSync(file, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map();
for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
const matcher = (n) => (n.endsWith('*') ? (x) => x.includes(n.slice(0, -1)) : (x) => x === n);
const re = { test: matcher(rootRe) }, ex = { test: matcher(exclRe) };
let under = 0, excluded = 0; const self = new Map(), incl = new Map();
const msPer = (p.endTime - p.startTime) / 1000 / p.samples.length;
for (const s of p.samples) {
  const names = [];
  for (let cur = s; cur !== undefined; cur = parent.get(cur)) names.push(byId.get(cur).callFrame.functionName || '(anon)');
  if (!names.some((x) => re.test(x))) continue;
  if (names.some((x) => ex.test(x))) { excluded++; continue; }
  under++;
  const own = names.find((x) => x.startsWith('com.legend') && !x.includes('lambda') && !x.includes('@caller')) ?? '?';
  const k = own === names[0] ? own : `${own}  [${names[0].replace(/^java\.util\./, '')}]`;
  self.set(k, (self.get(k) ?? 0) + 1);
  for (const x of new Set(names)) if (x.startsWith('com.legend') && !x.includes('lambda') && !x.includes('@caller')) incl.set(x, (incl.get(x) ?? 0) + 1);
}
console.log(`root samples ${under} (${(under * msPer).toFixed(0)} ms), excluded ${excluded} (${(excluded * msPer).toFixed(0)} ms)`);
const m = mode === 'incl' ? incl : self;
[...m.entries()].sort((a, b) => b[1] - a[1]).slice(0, Number(top)).forEach(([k, v]) => console.log(`${(100 * v / under).toFixed(1).padStart(5)}%  ${k}`));
