// gc-trace.mjs <module dir> <model> <lite|engine|json> <warm> <runs>: what the browser's collector does while one build compiles.
// Prints, a compile: the compile's time, and the collections of the young and the whole heap, their pauses, and what they leave and free.
import { createServer } from 'node:http'; import { readFile } from 'node:fs/promises'; import { join, resolve, extname } from 'node:path'; import { createRequire } from 'node:module';
const { chromium } = createRequire(import.meta.url)('playwright'); const [dir, modelPath, door, warm, runs] = process.argv.slice(2);
const page = `<!doctype html><meta charset="utf-8"><script type="module">
window.ready = (async () => {
  const opts = { stackDeobfuscator: { enabled: false }, installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } };
  const x = (await (await import('/a/wasm-gc-module-runtime.js')).load('/a/classes.wasm', opts)).exports; const model = await (await fetch('/model.pure')).text(); const door = ${JSON.stringify(door)};
  const head = '"_type":"sectionIndex","name":"SectionIndex'; const cut = model.indexOf(head) + head.length;
  window.compiles = async (from, n) => { const times = []; for (let r = from; r < from + n; r++) { const text = model + '\\n// run ' + r + '\\n';
    const body = door === 'json' ? model.slice(0, cut) + r + model.slice(cut) : door === 'engine' ? JSON.stringify({ _type: 'text', code: text }) : JSON.stringify({ model: text });
    const t = performance.now(); window.answer = door === 'lite' ? x.modelCheckOrError(body) : x.pureV1OrError('/api/pure/v1/compilation/compile', '', body); times.push(performance.now() - t); await new Promise((go) => setTimeout(go, 0)); } return times; };
  await window.compiles(0, ${Number(warm)}); return 'warm';
})();
</script>`;
const server = createServer(async (req, res) => { const path = new URL(req.url, 'http://x').pathname; let body; if (path === '/') body = page; else if (path === '/model.pure') body = await readFile(resolve(modelPath)); else if (path.startsWith('/a/')) body = await readFile(join(resolve(dir), path.slice(3))); else { res.writeHead(404); res.end(); return; }
  res.writeHead(200, { 'content-type': { '.js': 'text/javascript', '.wasm': 'application/wasm' }[extname(path)] ?? 'text/html' }); res.end(body); });
await new Promise((r) => server.listen(0, '127.0.0.1', r)); const browser = await chromium.launch({ args: ['--js-flags=--max-old-space-size=8192'] }); const tab = await browser.newPage();
await tab.goto('http://127.0.0.1:' + server.address().port + '/'); await tab.evaluate(() => window.ready);
await browser.startTracing(tab, { categories: ['v8', 'devtools.timeline', 'disabled-by-default-v8.gc'] });
const n = Number(runs); const times = await tab.evaluate(([w, k]) => window.compiles(w, k), [Number(warm), n]); const events = JSON.parse((await browser.stopTracing()).toString()).traceEvents; const answer = await tab.evaluate(() => window.answer);
const mb = (b) => b / 1e6; const sum = (es, f) => es.reduce((a, e) => a + f(e), 0) / n; const say = {};
for (const [name, key] of [['MinorGC', 'young'], ['MajorGC', 'whole']]) { const es = events.filter((e) => e.name === name && e.ph === 'X' && e.args?.usedHeapSizeBefore); say[key] = es.length ? (es.length / n).toFixed(1) + ' collections, ' + sum(es, (e) => e.dur / 1000).toFixed(1) + ' ms, frees ' + sum(es, (e) => mb(e.args.usedHeapSizeBefore - e.args.usedHeapSizeAfter)).toFixed(1) + ' MB, leaves ' + (sum(es, (e) => mb(e.args.usedHeapSizeAfter)) * n / es.length).toFixed(0) + ' MB' : 'none'; }
if (process.env.NAMES) { const by = {}; for (const e of events) if (e.ph === 'X' && /GC/.test(e.name)) { by[e.name] ??= [0, 0]; by[e.name][0]++; by[e.name][1] += e.dur / 1000; } console.log(Object.entries(by).sort((a, b) => b[1][1] - a[1][1]).slice(0, 24).map(([k, v]) => '  ' + k + ' ' + v[0] + ' ' + (v[1] / n).toFixed(2)).join('\n')); }
times.sort((a, b) => a - b); console.log('median ' + times[times.length >> 1].toFixed(1) + ' | young ' + say.young + ' | whole ' + say.whole + ' | ' + answer.slice(0, 16).replace(/\n/g, ' ')); await browser.close(); server.close();
