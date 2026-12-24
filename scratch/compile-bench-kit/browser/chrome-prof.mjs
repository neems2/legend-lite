// Scratch: a CPU profile of the model check in one Chromium tab, over a build of the planner module that keeps its
// function names. Writes the raw profile as JSON.
//   node chrome-prof.mjs <dir> <model.pure> <runs> <out.json>
import { createServer } from 'node:http';
import { readFile, writeFile } from 'node:fs/promises';
import { join, resolve, extname } from 'node:path';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { chromium } = require('playwright');
const [dir, modelPath, runsArg, outPath] = process.argv.slice(2);
const page = `<!doctype html><meta charset="utf-8"><script type="module">
window.ready = (async () => {
  const opts = { stackDeobfuscator: { enabled: false },
    installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; } };
  const A = (await (await import('/a/wasm-gc-module-runtime.js')).load('/a/classes.wasm', opts)).exports;
  const model = await (await fetch('/model.pure')).text();
  window.check = (r) => {
    const t = performance.now();
    const answer = A.modelCheckOrError(JSON.stringify({ model: model + '\\n// run ' + r + '\\n' }));
    return [performance.now() - t, answer.length];
  };
  for (let r = 0; r < 5; r++) window.check(r);
  return 'warm';
})();
</script>`;
const server = createServer(async (req, res) => {
  const path = new URL(req.url, 'http://x').pathname;
  let body;
  if (path === '/') body = page;
  else if (path === '/model.pure') body = await readFile(resolve(modelPath));
  else if (path.startsWith('/a/')) body = await readFile(join(resolve(dir), path.slice(3)));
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
const cdp = await tab.context().newCDPSession(tab);
await cdp.send('Profiler.enable');
await cdp.send('Profiler.setSamplingInterval', { interval: 200 });
await cdp.send('Profiler.start');
const times = await tab.evaluate((n) => { const t = []; for (let i = 0; i < n; i++) t.push(window.check(100 + i)[0]); return t; }, Number(runsArg ?? 10));
const { profile } = await cdp.send('Profiler.stop');
console.log('checks under the profiler, ms: ' + times.map((t) => t.toFixed(0)).join(' '));
await writeFile(outPath, JSON.stringify(profile));
console.log('nodes ' + profile.nodes.length + ', samples ' + profile.samples.length);
await browser.close();
server.close();
