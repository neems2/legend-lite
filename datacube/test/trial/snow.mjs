// A real grid on Snowflake, from a page in Chromium: what it sends, what each click costs, what the values are.
import { createRequire } from 'node:module';
import { readFileSync, writeFileSync } from 'node:fs';
import { driver, site, SESSION } from './site.mjs';
process.env.LEGENDLITE_PCT_CLOUD_PROPERTIES ??= '/root/.legendlite/cloud-pct.properties';
const { signedIn } = await import('/home/user/legend-lite/engine-client/test/snowflake-account.ts');
const { chromium } = createRequire('/opt/node22/lib/node_modules/')('playwright');

const mode = process.argv[2] ?? 'sync';
const tag = process.argv[3];
const own = readFileSync(new URL('own.txt', import.meta.url), 'utf8').trim() + (tag ? `_${tag}` : '');
const on = signedIn();
const { origin, close } = await site(readFileSync(new URL(tag ? `snow-${tag}.pure` : 'snow.pure', import.meta.url), 'utf8'));
const browser = await chromium.launch({ proxy: { server: process.env.HTTPS_PROXY, bypass: 'localhost,127.0.0.1' } });
const page = await browser.newPage({ viewport: { width: 1500, height: 900 } });
page.on('pageerror', (e) => console.log('pageerror', e.message));
page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') console.log('console', m.text().slice(0, 300)); });
await page.exposeFunction('__token', () => on.signIn());
await page.addInitScript((m) => { window.__snowflake = { mode: m, signIn: () => (window.__held ??= window.__token()) }; }, mode);
const d = driver(page);
const sent = () => page.evaluate(() => window.__snowflakeEngine?.sent.splice(0) ?? []);
const said = [];
const report = async (what, r) => {
  const s = await sent();
  const line = { what, ms: r.ms, refused: r.refused ?? undefined, statements: s.length, each: s.map((x) => `${x.ms} ms, ${x.rows} rows, ${x.parts} part(s), ${Math.round(x.bytes / 1024)} KB, ${x.trips} trips`) };
  said.push({ ...line, sql: s.map((x) => x.sql), handles: s.map((x) => x.handle) });
  console.log(`${what}: ${r.ms} ms${r.refused ? ` REFUSED ${r.refused}` : ''}; ${line.each.join(' | ')}`);
};
try {
  await page.goto(`${origin}/demo/index.html`);
  await d.until(() => page.evaluate(() => document.querySelectorAll('.dc-row').length > 0), 'started');
  await d.menu('New Page');
  let at = Date.now();
  const table = await d.pick('tables', `${own}::Kept`, `${own}::Desk::current`);
  await d.filled(table);
  await report('open the access point', { ms: Date.now() - at });
  console.log(JSON.stringify(await d.shown(table), null, 1).slice(0, 1800));
  for (const [what, commands] of SESSION) await report(what, await d.edit(table, commands, what));
  at = Date.now();
  const cls = await d.pick('models', 'The desk: Main', `${own}::Trade`);
  await d.filled(cls);
  await report('open the class', { ms: Date.now() - at });
  console.log(JSON.stringify((await d.shown(cls)).columns));
  await page.screenshot({ path: new URL('snow.png', import.meta.url).pathname });
} catch (e) {
  console.log('FAILED', e.stack);
  await report('what was sent by then', { ms: 0 });
  await page.screenshot({ path: new URL('snow-failed.png', import.meta.url).pathname });
}
writeFileSync(new URL(`snow-${mode}${tag ? `-${tag}` : ''}.json`, import.meta.url), JSON.stringify(said, null, 1));
await browser.close();
close();
