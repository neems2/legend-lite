import { readFileSync } from 'node:fs';
import { join } from 'node:path';
const [dir, pmcdPath, reps, qfile] = process.argv.slice(2);
const { load } = await import(join(dir, 'wasm-gc-module-runtime.js'));
const teavm = await load(join(dir, 'classes.wasm'), {
  stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; },
});
const qs = readFileSync(qfile, 'utf8').split('\n').filter((l) => l.trim() && !l.startsWith('#')).join('\n');
console.log(teavm.exports.typer(readFileSync(pmcdPath, 'utf8'), Number(reps), qs));
