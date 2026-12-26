// DataCube's built site on this machine, with the trial's project among its released ones; `proxy`: where /api/lite goes, if anywhere.
import { createServer, request } from 'node:http';
import { readFile, stat } from 'node:fs/promises';
import { extname, join, normalize } from 'node:path';

const ROOT = '/home/user/legend-lite/bazel-bin/datacube';
const TYPES = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript', '.css': 'text/css', '.wasm': 'application/wasm', '.pure': 'text/plain; charset=utf-8', '.json': 'application/json', '.woff2': 'font/woff2' };
export const PROJECT = { groupId: 'test', artifactId: 'trial', versionId: '1.0.0' };

export async function site(model, config = {}, proxy, port = 0) {
  const server = createServer(async (req, res) => {
    const url = new URL(req.url, 'http://localhost');
    const json = (v) => { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(v)); };
    if (proxy && url.pathname.startsWith('/api/')) {
      const up = request({ host: '127.0.0.1', port: proxy, path: req.url, method: req.method, headers: req.headers }, (a) => { res.writeHead(a.statusCode, a.rawHeaders); a.pipe(res); });
      up.on('error', (e) => { res.writeHead(502); res.end(String(e)); });
      req.pipe(up);
      return;
    }
    if (url.pathname === '/demo/config.json') return json({ user: 'me', depot: { sdlc: 'page', releases: './releases/' }, vendor: './vendor/', ...config });
    if (url.pathname === '/demo/releases/index.json') return json({ versions: [{ ...PROJECT, title: 'Trial', files: ['trial/model.pure'] }] });
    if (url.pathname === '/demo/releases/trial/model.pure') { res.writeHead(200, { 'Content-Type': 'text/plain' }); res.end(model); return; }
    try {
      const path = normalize(join(ROOT, decodeURIComponent(url.pathname)));
      if (!path.startsWith(ROOT)) throw new Error('outside');
      const size = (await stat(path)).size;
      const bytes = await readFile(path);
      const m = /^bytes=(\d*)-(\d*)$/.exec(req.headers.range ?? '');
      const type = { 'Content-Type': TYPES[extname(path)] ?? 'application/octet-stream', 'Accept-Ranges': 'bytes' };
      if (m) {
        const start = m[1] ? Number(m[1]) : Math.max(0, size - Number(m[2]));
        const end = m[1] && m[2] ? Math.min(Number(m[2]), size - 1) : size - 1;
        res.writeHead(206, { ...type, 'Content-Range': `bytes ${start}-${end}/${size}` });
        res.end(bytes.subarray(start, end + 1));
      } else {
        res.writeHead(200, type);
        res.end(bytes);
      }
    } catch { res.writeHead(404); res.end('not found'); }
  });
  await new Promise((r) => server.listen(port, '127.0.0.1', r));
  return { origin: `http://localhost:${server.address().port}`, close: () => server.close() };
}

/** What the trial asks of the page, one way for every database: the picker's table, a command and its time, the rows shown. */
export function driver(page, log = console.log) {
  const until = async (test, what, ms = 120_000) => {
    const end = Date.now() + ms;
    for (;;) {
      const got = await test();
      if (got) return got;
      if (Date.now() > end) throw new Error(`not ${what} in ${ms / 1000} s: ${await page.evaluate(() => document.body.innerText.slice(0, 1500))}`);
      await page.waitForTimeout(50);
    }
  };
  const item = (label) => page.locator(`.dc-menu-item:has(> .dc-menu-label:text-is("${label}"))`).first();
  const menu = async (label, under = 'File') => {
    await page.click('.dc-titlebar-menu');
    if (!(await item(label).isVisible())) await item(under).hover();
    await item(label).click();
  };
  const tiles = () => page.evaluate(() => [...document.querySelectorAll('[data-tile]')].map((t) => t.getAttribute('data-tile')));
  const added = async (section, choose) => {
    const before = await tiles();
    await menu('Data Source…', 'Create');
    await page.locator(`.dc-picker-tab[data-section="${section}"]`).click();
    await choose();
    await until(async () => {
      const refused = page.locator('.dc-picker-status.dc-failed, .dc-picker-note.dc-bad');
      if (await refused.count() > 0) throw new Error(await refused.first().textContent());
      return (await page.locator('.dc-picker').count()) === 0;
    }, 'opened');
    return until(async () => (await tiles()).find((t) => !before.includes(t)), 'on the page');
  };
  const pick = (section, place, offer, values = []) => added(section, async () => {
    const select = (n) => page.locator('.dc-picker select').nth(n);
    await until(() => select(0).evaluate((s) => [...s.options].some((o) => o.textContent === 'Trial')), 'the project offered');
    await select(0).selectOption({ label: 'Trial' });
    await until(() => select(1).evaluate((s) => !s.disabled), 'the places offered');
    await select(1).selectOption({ label: place });
    const row = page.locator(`.dc-picker-row[data-offer="${offer}"]`);
    if (await row.isDisabled()) throw new Error(`${offer} is not offered: ${await row.textContent()}`);
    await row.click();
    if (values.length > 0) {
      for (const [i, v] of values.entries()) await page.locator('.dc-picker-form input').nth(i).fill(v);
      await page.locator('.dc-picker-form .dc-primary').click();
    }
  });
  const shown = (tile) => page.evaluate((t) => {
    const v = window.__dataPage?.grid(t)?.view;
    return v ? { rows: v.rows.rowCount, columns: v.rows.columns.map((c) => `${c.name}:${c.type}`), first: v.rows.columns.map((c) => (typeof c.values[0] === 'bigint' ? `${c.values[0]}n` : c.values[0])) } : null;
  }, tile);
  const filled = (tile) => until(() => shown(tile), `${tile} filled`);
  const edit = (tile, commands, label) => page.evaluate(async ([t, c, l]) => {
    const g = window.__dataPage.grid(t);
    const at = performance.now();
    const refused = await g.edit(c, l);
    await new Promise((r) => requestAnimationFrame(() => r()));
    return { refused, ms: Math.round(performance.now() - at), rows: g.view?.rows.rowCount };
  }, [tile, commands, label]);
  return { until, menu, tiles, pick, shown, filled, edit, log };
}

/** A person's session on a grid of trades, each step a command the page's own controls make. */
export const SESSION = [
  ['sort by QTY', [{ kind: 'clickSort', column: 'QTY', first: 'desc', chained: false }]],
  ['filter DESK = Rates', [{ kind: 'filter', filter: { kind: 'condition', column: 'DESK', operator: 'equal', value: 'Rates' } }]],
  ['take the filter off', [{ kind: 'filter', filter: null }]],
  ['group by DESK', [{ kind: 'group', rows: ['DESK'] }]],
  ['open Rates', [{ kind: 'open', path: ['Rates'], open: true }]],
  ['group by DESK, then SYMBOL', [{ kind: 'group', rows: ['DESK', 'SYMBOL'] }]],
  ['open Rates again', [{ kind: 'open', path: ['Rates'], open: true }]],
  ['pivot on REGION', [{ kind: 'pivot', columns: ['REGION'] }]],
  ['pivot off', [{ kind: 'pivot', columns: [] }]],
  ['sort the groups by NOTIONAL', [{ kind: 'clickSort', column: 'NOTIONAL', first: 'desc', chained: false }]],
];
