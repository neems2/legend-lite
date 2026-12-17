// the five pure/v1 routes of the benchmark model, each answer written whole to <out>/<route>.txt
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
const [dir, modelDir, out] = process.argv.slice(2);
const { load } = await import(join(dir, 'wasm-gc-module-runtime.js'));
const teavm = await load(join(dir, 'classes.wasm'), { stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } });
const ask = (path, query, body) => teavm.exports.pureV1OrError(`/api/pure/v1/${path}`, query, body);
const text = readFileSync(join(modelDir, 'all.pure'), 'utf8');
const pmcd = readFileSync(join(modelDir, 'all.pmcd.json'), 'utf8');
const rel = readFileSync(join(modelDir, 'rel-lambda.json'), 'utf8');
mkdirSync(out, { recursive: true });
const routes = {
  compile: () => ask('compilation/compile', '', pmcd),
  text: () => ask('compilation/compile', '', JSON.stringify({ _type: 'text', code: text })),
  j2g: () => ask('grammar/jsonToGrammar/model', 'renderStyle=STANDARD', pmcd),
  ltype: () => ask('compilation/lambdaReturnType', '', `{"model":${pmcd},"lambda":{"_type":"lambda","body":[{"_type":"integer","value":1}],"parameters":[]}}`),
  rtype: () => ask('compilation/lambdaRelationType', '', `{"model":${pmcd},"lambda":${rel}}`),
};
for (const [name, run] of Object.entries(routes)) writeFileSync(join(out, `${name}.txt`), run());
console.log('written', Object.keys(routes).join(' '));
