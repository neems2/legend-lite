import { readFileSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { Session } from 'node:inspector/promises';
const [dir, pmcdPath, reps, qfile, out] = process.argv.slice(2);
const { load } = await import(join(dir, 'wasm-gc-module-runtime.js'));
const teavm = await load(join(dir, 'classes.wasm'), {
  stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; },
});
const qs = readFileSync(qfile, 'utf8').split('\n').filter((l) => l.trim() && !l.startsWith('#')).join('\n');
const pmcd = readFileSync(pmcdPath, 'utf8');
teavm.exports.typer(pmcd, 2, qs);
const session = new Session(); session.connect();
await session.post('Profiler.enable');
await session.post('Profiler.setSamplingInterval', { interval: 200 });
await session.post('Profiler.start');
console.log(teavm.exports.typer(pmcd, Number(reps), qs));
const { profile } = await session.post('Profiler.stop');
writeFileSync(out, JSON.stringify(profile));
