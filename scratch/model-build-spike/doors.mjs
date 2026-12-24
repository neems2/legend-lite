// Scratch: the two doors' model compile in one Chromium tab.
//   node doors.mjs ab <liteA> <liteB> <engineA> <engineB> <model.pure> <model.json> <pairs>
//   node doors.mjs prof <dir> lite|engine <model.pure|model.json> <runs> <out.cpuprofile>
import { createServer } from 'node:http';
import { readFile, writeFile } from 'node:fs/promises';
import { join, resolve, extname } from 'node:path';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { chromium } = require('playwright');
const [mode, ...rest] = process.argv.slice(2);
const dirs = {}; const files = {};
let pairs = 9, runs = 6, door = 'lite', outPath = null;
if (mode === 'ab') { [dirs.la, dirs.lb, dirs.ea, dirs.eb, files.text, files.json] = rest.slice(0, 6); pairs = Number(rest[6] ?? 9); }
else { dirs.a = rest[0]; door = rest[1]; files[door === 'lite' ? 'text' : 'json'] = rest[2]; runs = Number(rest[3] ?? 6); outPath = rest[4]; }
const common = `
  const opts = { stackDeobfuscator: { enabled: false },
    installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } };
  const load = async (d) => (await (await import('/' + d + '/wasm-gc-module-runtime.js')).load('/' + d + '/classes.wasm', opts)).exports;
  const lite = (x, text, r) => { const t = performance.now(); const a = x.modelCheckOrError(JSON.stringify({ model: text + '\\n// run ' + r + '\\n' })); return [performance.now() - t, a]; };
  const engine = (x, json, r) => { const t = performance.now(); const a = x.pureV1OrError('/api/pure/v1/compilation/compile', '', json + '\\n' + ' '.repeat(r % 97)); return [performance.now() - t, a]; };
  const med = (v) => [...v].sort((x, y) => x - y)[Math.floor(v.length / 2)];
`;
const page = mode === 'ab' ? `<!doctype html><meta charset="utf-8"><script type="module">
window.ready = (async () => {${common}
  const out = [];
  const text = await (await fetch('/f/text')).text(), json = await (await fetch('/f/json')).text();
  const run = async (name, fn, A, B, input) => {
    for (let r = 0; r < 4; r++) { fn(A, input, r); fn(B, input, r); }
    const as = [], bs = [], ratios = []; let same = 0, bFaster = 0, answer = '';
    for (let i = 0; i < ${pairs}; i++) {
      let a, b;
      if (i % 2 === 0) { a = fn(A, input, 100 + i); b = fn(B, input, 100 + i); } else { b = fn(B, input, 100 + i); a = fn(A, input, 100 + i); }
      as.push(a[0]); bs.push(b[0]); ratios.push(a[0] / b[0]); if (b[0] < a[0]) bFaster++; if (a[1] === b[1]) same++; answer = a[1];
    }
    out.push(name + ', A: ' + med(as).toFixed(0) + ' ms; B: ' + med(bs).toFixed(0) + ' ms; ratio A/B ' + med(ratios).toFixed(3)
      + '; B faster in ' + bFaster + ' of ${pairs}; answers the same in ' + same + ' of ${pairs} (' + answer.length + ' chars: ' + JSON.stringify(answer.slice(0, 60)) + ')');
  };
  await run('engine door compile', engine, await load('ea'), await load('eb'), json);
  await run('lite door modelCheck', lite, await load('la'), await load('lb'), text);
  return out.join('\\n');
})();
</script>` : `<!doctype html><meta charset="utf-8"><script type="module">
window.ready = (async () => {${common}
  const A = await load('a');
  const input = await (await fetch('/f/${door === 'lite' ? 'text' : 'json'}')).text();
  const fn = ${door};
  window.check = (r) => { const x = fn(A, input, r); return [x[0], x[1].length, x[1].slice(0, 60)]; };
  let last; for (let r = 0; r < 5; r++) last = window.check(r);
  return 'warm: ' + JSON.stringify(last);
})();
</script>`;
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  let body;
  const m = /^\/(\w+)\/(.+)$/.exec(path);
  if (path === '/') body = page;
  else if (m && m[1] === 'f') body = await readFile(resolve(files[m[2]]));
  else if (m && dirs[m[1]]) body = await readFile(join(resolve(dirs[m[1]]), m[2]));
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
if (mode === 'prof') {
  const cdp = await tab.context().newCDPSession(tab);
  await cdp.send('Profiler.enable');
  await cdp.send('Profiler.setSamplingInterval', { interval: 200 });
  await cdp.send('Profiler.start');
  const times = await tab.evaluate((n) => { const t = []; for (let i = 0; i < n; i++) t.push(window.check(100 + i)[0]); return t; }, runs);
  const { profile } = await cdp.send('Profiler.stop');
  console.log('under the profiler, ms: ' + times.map((t) => t.toFixed(0)).join(' '));
  await writeFile(outPath, JSON.stringify(profile));
  console.log('samples ' + profile.samples.length);
}
await browser.close();
server.close();
