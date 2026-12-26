// RECORD (docs/records/mapping-compile-2026-12-25): two builds of one browser module in one Chromium tab, a model's
// compile timed in alternating pairs, after four warm-ups each; the runner behind the plan's Chromium numbers.
//   node chrome-paired.mjs <module dir A> <module dir B> <model.pure> <pairs> <lite|engine>
// lite: the product door's model check (//wasm:planner_dir); engine: legend-engine's compilation/compile of the
// model's text (//wasm:engine_planner_dir). Run it again with A and B swapped: whichever is first reads faster.
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { join, resolve, extname } from 'node:path';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { chromium } = require('playwright');
const [dirA, dirB, modelPath, pairsArg, door] = process.argv.slice(2);
const roots = { a: resolve(dirA), b: resolve(dirB) };
const page = `<!doctype html><meta charset="utf-8"><script type="module">
window.ready = (async () => {
  const opts = { stackDeobfuscator: { enabled: false },
    installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } };
  const A = (await (await import('/a/wasm-gc-module-runtime.js')).load('/a/classes.wasm', opts)).exports;
  const B = (await (await import('/b/wasm-gc-module-runtime.js')).load('/b/classes.wasm', opts)).exports;
  const model = await (await fetch('/model.pure')).text();
  const pairs = ${Number(pairsArg ?? 31)};
  const engine = ${JSON.stringify(door)} === 'engine';
  const ask = (x, r) => {
    const text = model + '\\n// run ' + r + '\\n';
    return engine ? x.pureV1OrError('/api/pure/v1/compilation/compile', '', JSON.stringify({ _type: 'text', code: text }))
      : x.modelCheckOrError(JSON.stringify({ model: text }));
  };
  const check = (x, r) => { const t = performance.now(); const answer = ask(x, r); return [performance.now() - t, answer]; };
  for (let r = 0; r < 4; r++) { check(A, r); check(B, r); }
  const as = [], bs = [], ratios = [];
  let same = 0, bFaster = 0, head = '';
  for (let i = 0; i < pairs; i++) {
    let a, b;
    if (i % 2 === 0) { a = check(A, 100 + i); b = check(B, 100 + i); } else { b = check(B, 100 + i); a = check(A, 100 + i); }
    as.push(a[0]); bs.push(b[0]); ratios.push(a[0] / b[0]);
    if (b[0] < a[0]) bFaster++;
    if (a[1] === b[1]) same++;
    head = a[1].slice(0, 70).replace(/\\n/g, ' ') + ' (' + a[1].length + ' chars)';
  }
  const low = (v, q) => [...v].sort((x, y) => x - y)[Math.floor(v.length * q)];
  return 'median A ' + low(as, 0.5).toFixed(0) + ' B ' + low(bs, 0.5).toFixed(0) + ' (B/A ' + (1 / low(ratios, 0.5)).toFixed(3)
    + '); lower quartile A ' + low(as, 0.25).toFixed(0) + ' B ' + low(bs, 0.25).toFixed(0)
    + '; fastest A ' + low(as, 0).toFixed(0) + ' B ' + low(bs, 0).toFixed(0)
    + '; B faster in ' + bFaster + '/' + pairs + '; same answer ' + same + '/' + pairs + '; ' + head;
})();
</script>`;
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  let body;
  if (path === '/') body = page;
  else if (path === '/model.pure') body = await readFile(resolve(modelPath));
  else if (path.startsWith('/a/')) body = await readFile(join(roots.a, path.slice(3)));
  else if (path.startsWith('/b/')) body = await readFile(join(roots.b, path.slice(3)));
  else { res.writeHead(404); res.end(); return; }
  res.writeHead(200, { 'content-type': { '.js': 'text/javascript', '.wasm': 'application/wasm' }[extname(path)] ?? 'text/html' });
  res.end(body);
});
await new Promise((r) => server.listen(0, '127.0.0.1', r));
const browser = await chromium.launch({ args: ['--js-flags=--max-old-space-size=8192'] });
const tab = await browser.newPage();
tab.on('pageerror', (e) => console.log('pageerror', String(e).slice(0, 500)));
await tab.goto('http://127.0.0.1:' + server.address().port + '/');
console.log(await tab.evaluate(() => window.ready));
await browser.close();
server.close();
