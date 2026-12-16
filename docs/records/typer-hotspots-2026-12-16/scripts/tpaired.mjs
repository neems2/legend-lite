// two scratch modules in one Node process, alternating A B B A; the typer export's staying-body and tables times
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
const [dirA, dirB, pmcdPath, pairs, qfile] = process.argv.slice(2);
const mk = async (dir) => {
  const { load } = await import(join(dir, 'wasm-gc-module-runtime.js') + '?' + dir);
  return load(join(dir, 'classes.wasm'), { stackDeobfuscator: { enabled: false },
    installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } });
};
const A = await mk(dirA), B = await mk(dirB);
const qs = readFileSync(qfile, 'utf8').split('\n').filter((l) => l.trim() && !l.startsWith('#')).join('\n');
const pmcd = readFileSync(pmcdPath, 'utf8');
const parse = (s) => { const m = /a model's tables ([\d.]+) ms; staying bodies after them ([\d.]+) ms/.exec(s); return [Number(m[1]), Number(m[2])]; };
const run = (t) => parse(t.exports.typer(pmcd, 4, qs));
run(A); run(B);
const ra = [], rb = [];
for (let i = 0; i < Number(pairs); i++) {
  if (i % 2 === 0) { ra.push(run(A)); rb.push(run(B)); } else { rb.push(run(B)); ra.push(run(A)); }
}
const med = (xs) => { const s = [...xs].sort((a, b) => a - b); return s[Math.floor(s.length / 2)]; };
for (const [k, i] of [['tables', 0], ['bodies', 1]]) {
  const a = ra.map((r) => r[i]), b = rb.map((r) => r[i]);
  const wins = a.filter((x, j) => b[j] < x).length;
  console.log(`${k}: A median ${med(a).toFixed(1)} min ${Math.min(...a).toFixed(1)} | B median ${med(b).toFixed(1)} min ${Math.min(...b).toFixed(1)} | B faster in ${wins}/${a.length}`);
}
