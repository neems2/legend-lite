// A real grid on Postgres, as alice: DataCube's page in Firefox, her Kerberos ticket sent by the browser itself, every query run by lite's server.
import { spawn } from 'node:child_process';
import { mkdtempSync, readFileSync, writeFileSync } from 'node:fs';
import { createServer } from 'node:net';
import { join } from 'node:path';
import { site, SESSION } from './site.mjs';

const who = process.argv[2] ?? 'alice';
const FIREFOX = process.env.FIREFOX; const GECKO = process.env.GECKO;
const said = await (await fetch('http://127.0.0.1:48123/said')).json();
const model = readFileSync('/tmp/lite-trial/pg.pure', 'utf8').replace('PORT', String(said.postgres));
const { origin, close } = await site(model, { legendLite: '' }, said.lite);
const free = () => new Promise((r) => { const s = createServer().listen(0, '127.0.0.1', () => { const { port } = s.address(); s.close(() => r(port)); }); });
const port = await free();
const home = mkdtempSync('/tmp/claude-0/s/376982745063/scratchpad/trial/ff-');
const gecko = spawn(GECKO, ['--port', String(port), '--profile-root', home], { env: { ...process.env, ...said[who], HOME: home, HTTPS_PROXY: '', https_proxy: '' }, stdio: ['ignore', 'pipe', 'pipe'] });
let log = '';
gecko.stdout.on('data', (b) => { log += b; }); gecko.stderr.on('data', (b) => { log += b; });
while (!log.includes('Listening on')) await new Promise((r) => setTimeout(r, 50));
const wd = async (path, body, method = 'POST') => {
  const a = await fetch(`http://127.0.0.1:${port}${path}`, { method, ...(method === 'POST' ? { headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) } : {}) });
  const j = await a.json();
  if (!a.ok) throw new Error(`${path}: ${JSON.stringify(j.value).slice(0, 700)}`);
  return j.value;
};
const prefs = { 'network.negotiate-auth.trusted-uris': 'http://localhost', 'network.negotiate-auth.delegation-uris': 'http://localhost', 'network.negotiate-auth.allow-non-fqdn': true,
  'network.negotiate-auth.using-native-gsslib': false, 'network.negotiate-auth.gsslib': said.library, 'network.proxy.type': 0 };
const { sessionId } = await wd('/session', { capabilities: { alwaysMatch: { 'moz:firefoxOptions': { binary: FIREFOX, args: ['-headless', '--width=1500', '--height=950'], prefs }, timeouts: { script: 240_000 } } } });
const js = (script, ...args) => wd(`/session/${sessionId}/execute/async`, { script: `const done = arguments[arguments.length - 1]; const args = [...arguments].slice(0, -1); (async () => { ${script} })().then((v) => done({ v: v ?? null }), (e) => done({ e: String(e) }));`, args })
  .then((r) => { if (r.e) throw new Error(r.e); return r.v; });
const HELP = `
  const until = async (test, what, ms = 60000) => { const end = Date.now() + ms; for (;;) { const got = await test(); if (got) return got; if (Date.now() > end) throw new Error('not ' + what + ': ' + document.body.innerText.slice(0, 900)); await new Promise((r) => setTimeout(r, 30)); } };
  const item = (label) => [...document.querySelectorAll('.dc-menu-item')].find((e) => e.querySelector(':scope > .dc-menu-label')?.textContent === label);
  const menu = async (label, under = 'File') => { document.querySelector('.dc-titlebar-menu').click(); await until(() => document.querySelector('.dc-menu'), 'a menu'); if (!item(label)) { const u = item(under); for (const t of ['pointerover', 'mouseover', 'pointerenter', 'mouseenter', 'mousemove']) u.dispatchEvent(new MouseEvent(t, { bubbles: true })); await new Promise((r) => setTimeout(r, 400)); if (!item(label)) u.click(); await until(() => item(label), label); } item(label).click(); };
  const tiles = () => [...document.querySelectorAll('[data-tile]')].map((t) => t.getAttribute('data-tile'));
`;
const pick = (section, place, offer) => js(`${HELP}
  const [section, place, offer] = args;
  const before = tiles();
  await menu('Data Source…', 'Create');
  (await until(() => document.querySelector('.dc-picker-tab[data-section="' + section + '"]'), 'the picker')).click();
  const sel = (n) => document.querySelectorAll('.dc-picker select')[n];
  const choose = (s, label) => { s.value = [...s.options].find((o) => o.textContent === label).value; s.dispatchEvent(new Event('change', { bubbles: true })); };
  await until(() => sel(0) && [...sel(0).options].some((o) => o.textContent === 'Trial'), 'the project');
  choose(sel(0), 'Trial');
  await until(() => !sel(1).disabled, 'the places');
  choose(sel(1), place);
  const row = await until(() => document.querySelector('.dc-picker-row[data-offer="' + offer + '"]'), 'the offer');
  if (row.disabled) throw new Error('not offered: ' + row.textContent);
  row.click();
  await until(() => { const bad = document.querySelector('.dc-picker-status.dc-failed, .dc-picker-note.dc-bad'); if (bad) throw new Error(bad.textContent); return !document.querySelector('.dc-picker'); }, 'opened', 120000);
  const tile = await until(() => tiles().find((t) => !before.includes(t)), 'on the page');
  await until(() => window.__dataPage.grid(tile)?.view, 'filled', 120000);
  return tile;`, section, place, offer);
const shown = (tile) => js(`const v = window.__dataPage.grid(args[0]).view; return { rows: v.rows.rowCount, columns: v.rows.columns.map((c) => c.name + ':' + c.type), first: v.rows.columns.map((c) => typeof c.values[0] === 'bigint' ? c.values[0] + 'n' : c.values[0]) };`, tile);
const edit = (tile, commands, label) => js(`const g = window.__dataPage.grid(args[0]); const at = performance.now(); const refused = await g.edit(args[1], args[2]); await new Promise((r) => requestAnimationFrame(() => r())); return { refused, ms: Math.round(performance.now() - at), rows: g.view?.rows.rowCount };`, tile, commands, label);
const sent = () => js(`return (window.__liteSent ?? []).splice(0);`);
const out = [];
const report = async (what, r) => { const s = await sent(); out.push({ what, ms: r.ms, each: s }); console.log(`${what}: ${r.ms} ms${r.refused ? ` REFUSED ${r.refused}` : ''}; ${s.map((x) => `${x.ms} ms, ${x.rows} rows, ${Math.round(x.bytes / 1024)} KB, model ${Math.round(x.sent / 1024)} KB`).join(' | ')}`); };
try {
  await wd(`/session/${sessionId}/url`, { url: `${origin}/demo/index.html` });
  await js(`${HELP} await until(() => document.querySelectorAll('.dc-row').length > 0, 'started', 120000); await menu('New Page');`);
  let at = Date.now();
  const table = await pick('tables', 'lite_grid::Kept', 'lite_grid::Desk::current');
  await report('open the access point', { ms: Date.now() - at });
  console.log(JSON.stringify(await shown(table)).slice(0, 900));
  for (const [what, commands] of SESSION) await report(what, await edit(table, commands, what));
  at = Date.now();
  const cls = await pick('models', 'The desk: Main', 'lite_grid::Trade');
  await report('open the class', { ms: Date.now() - at });
  await report('the class by region', await edit(cls, [{ kind: 'group', rows: ['region'] }], 'by region'));

  const shot = await wd(`/session/${sessionId}/screenshot`, undefined, 'GET');
  writeFileSync(new URL(`pg-${who}.png`, import.meta.url), Buffer.from(shot, 'base64'));
} catch (e) { console.log('FAILED', e.message.slice(0, 1800)); await report('what was sent by then', { ms: 0 }).catch(() => {}); }
writeFileSync(new URL(`pg-${who}.json`, import.meta.url), JSON.stringify(out, null, 1));
await wd(`/session/${sessionId}`, undefined, 'DELETE').catch(() => {});
gecko.kill(); close();
