import { readFileSync } from 'node:fs';
const [file, targetRe, up, top] = process.argv.slice(2);
const p = JSON.parse(readFileSync(file, 'utf8'));
const byId = new Map(p.nodes.map((n) => [n.id, n]));
const parent = new Map();
for (const n of p.nodes) for (const c of n.children ?? []) parent.set(c, n.id);
// the target frame: equal to the name, or containing it where the name ends with '*' (plain text, no regex)
const re = { test: targetRe.endsWith('*') ? (x) => x.includes(targetRe.slice(0, -1)) : (x) => x === targetRe }; const m = new Map(); let tot = 0;
for (const s of p.samples) {
  const names = [];
  for (let cur = s; cur !== undefined; cur = parent.get(cur)) names.push(byId.get(cur).callFrame.functionName || '(anon)');
  const i = names.findIndex((x) => re.test(x)); if (i < 0) continue; tot++;
  const chain = [names[i]];
  for (let j = i + 1; j < names.length && chain.length <= Number(up); j++) { const x = names[j]; if (x.includes('lambda') || x.includes('@caller') || re.test(x) || x.startsWith('java')) continue; chain.push(x.replace(/^com\.legend\./, '')); }
  const k = chain.join(' <- '); m.set(k, (m.get(k) ?? 0) + 1);
}
const msPer = (p.endTime - p.startTime) / 1000 / p.samples.length;
console.log(`samples ${tot} (${(tot*msPer).toFixed(0)} ms)`);
[...m.entries()].sort((a, b) => b[1] - a[1]).slice(0, Number(top)).forEach(([k, v]) => console.log(`${(v*msPer).toFixed(0).padStart(5)} ms  ${k}`));
