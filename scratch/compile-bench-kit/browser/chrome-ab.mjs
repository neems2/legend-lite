// Scratch: two builds of the planner module in one Chromium tab: the model check timed in pairs, and the corpus
// queries planned on a held model in both.
//   node chrome-ab.mjs <dirA> <dirB> <model.pure> <queries.pure> <pairs>
import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { join, resolve, extname } from 'node:path';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { chromium } = require('playwright');
const [dirA, dirB, modelPath, queriesPath, pairsArg] = process.argv.slice(2);
const roots = { a: resolve(dirA), b: resolve(dirB) };
const page = `<!doctype html><meta charset="utf-8"><script type="module">
window.ready = (async () => {
  const out = [];
  const opts = { stackDeobfuscator: { enabled: false },
    installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } };
  const A = (await (await import('/a/wasm-gc-module-runtime.js')).load('/a/classes.wasm', opts)).exports;
  const B = (await (await import('/b/wasm-gc-module-runtime.js')).load('/b/classes.wasm', opts)).exports;
  const model = await (await fetch('/model.pure')).text();
  const qtext = await (await fetch('/queries.pure')).text();
  const pairs = ${Number(pairsArg ?? 9)};
  const med = (v) => [...v].sort((x, y) => x - y)[Math.floor(v.length / 2)];
  const check = (x, r) => {
    const t = performance.now();
    const answer = x.modelCheckOrError(JSON.stringify({ model: model + '\\n// run ' + r + '\\n' }));
    return [performance.now() - t, answer];
  };
  for (let r = 0; r < 4; r++) { check(A, r); check(B, r); }
  const as = [], bs = [], ratios = [];
  let sameAnswers = 0, bFaster = 0, chars = 0;
  for (let i = 0; i < pairs; i++) {
    let a, b;
    if (i % 2 === 0) { a = check(A, 100 + i); b = check(B, 100 + i); } else { b = check(B, 100 + i); a = check(A, 100 + i); }
    as.push(a[0]); bs.push(b[0]); ratios.push(a[0] / b[0]);
    if (b[0] < a[0]) bFaster++;
    if (a[1] === b[1]) sameAnswers++;
    chars = a[1].length;
  }
  out.push('model check, A: ' + med(as).toFixed(0) + ' ms; B: ' + med(bs).toFixed(0) + ' ms; ratio A/B ' + med(ratios).toFixed(3)
    + '; B faster in ' + bFaster + ' of ' + pairs + '; the check answers the same in ' + sameAnswers + ' of ' + pairs + ' (' + chars + ' chars)');
  const ok = (s, what) => { if (!s.startsWith('OK\\n')) throw new Error(what + ': ' + s.slice(0, 400)); return s.slice(3); };
  const queries = [];
  const re = /^Service\\s+([\\w:]+)[\\s\\S]*?query:\\s*(\\|[\\s\\S]*?);\\s*\\n\\s*mapping:\\s*([\\w:]+);\\s*\\n\\s*runtime:\\s*([\\w:]+);/gm;
  for (let m; (m = re.exec(qtext)); ) queries.push({ name: m[1], text: m[2], runtime: m[4] });
  const parsed = [];
  for (const q of queries) {
    try { parsed.push({ ...q, lambda: JSON.parse(ok(A.queryParseOrError(JSON.stringify({ text: q.text })), 'parse')).query }); } catch (e) {}
  }
  const hA = Number(ok(A.holdModelOrError(model), 'hold')), hB = Number(ok(B.holdModelOrError(model), 'hold'));
  let same = 0;
  const plans = (x, h) => parsed.map((q) => x.queryPlanHeldOrError(h, JSON.stringify({ query: q.lambda, runtime: q.runtime })));
  const pa = plans(A, hA), pb = plans(B, hB);
  for (let i = 0; i < pa.length; i++) if (pa[i] === pb[i]) same++;
  out.push('corpus queries planned on a held model: plans the same in ' + same + ' of ' + pa.length
    + ' (planned without error: ' + pa.filter((p) => p.startsWith('OK')).length + ')');
  return out.join('\\n');
})();
</script>`;
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  let body;
  if (path === '/') body = page;
  else if (path === '/model.pure') body = await readFile(resolve(modelPath));
  else if (path === '/queries.pure') body = await readFile(resolve(queriesPath));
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
