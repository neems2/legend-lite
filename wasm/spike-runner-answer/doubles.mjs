import { pathToFileURL } from 'node:url';
const dir = process.argv[2];
const { load } = await import(pathToFileURL(dir + '/wasm-gc-module-runtime.js').href);
const m = await load(dir + '/classes.wasm', { stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } });
m.exports.doubles(2000);
for (let k = 0; k < 3; k++) console.log(m.exports.doubles(40000));
