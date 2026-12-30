// By hand, not kept: what the page says of the deliveries that Python was given (ON: duckdb, postgres, snowflake).
import '../../../tools/browser/pinned-chromium.mjs';
import { readFileSync, writeFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { chromium } from 'playwright';
import { serve, siteRoot } from '../../demo/harness.mjs';
import { driver } from '../page-driver.mjs';
const ON = process.env.ON; const W = process.env.WORDS;
const G = `words_${randomUUID().slice(0, 8)}`;
const real = ON === 'snowflake' ? await import('../../../engine-client/test/snowflake-account.ts') : undefined;
const person = real?.signedIn();
const CONNECTION = real?.ACCOUNT ?? (ON === 'postgres' ? "type: Postgres; specification: Static { name: 'lake'; host: 'localhost'; port: 54329; }; auth: Test;" : "type: DuckDB; specification: DuckDB { path: 'words.duckdb'; }; auth: Test;");
const MODEL = readFileSync(`${W}/model.pure`, 'utf8').replace('GROUP', G).replace('CONNECTION', () => CONNECTION);
const PROJECT = { groupId: 'test', artifactId: 'words', versionId: '1.0.0' };
const server = ON === 'postgres' ? await (await import('../../../query-store/test/lite-server.ts')).startServer() : undefined;
const settings = server ? { legendLite: server.api.replace(/\/api$/, '') } : {};
const json = (res, value) => { res.writeHead(200, { 'Content-Type': 'application/json' }); res.end(JSON.stringify(value)); };
const { origin, close } = await serve(siteRoot(), { route: (_q, res, url) => {
  switch (url.pathname) {
    case '/demo/config.json': json(res, { user: 'me', depot: { sdlc: 'page', releases: './releases/' }, vendor: './vendor/', ...settings }); return true;
    case '/demo/releases/index.json': json(res, { versions: [{ ...PROJECT, title: 'Words', files: ['words/model.pure'] }] }); return true;
    case '/demo/releases/words/model.pure': res.writeHead(200, { 'Content-Type': 'text/plain' }); res.end(MODEL); return true;
    default: return false;
  } } });
const browser = await chromium.launch();
const out = [];
try {
  const page = await browser.newPage({ viewport: { width: 1400, height: 900 }, deviceScaleFactor: 2 });
  page.on('pageerror', (e) => console.log('pageerror', ON === 'snowflake' ? '' : e.message));
  if (real) await page.addInitScript(() => {
    const send = window.fetch; const kind = 'X-Snowflake-Authorization-Token-Type';
    window.fetch = (to, init) => send(to, init?.headers?.[kind] ? { ...init, headers: { ...init.headers, [kind]: 'KEYPAIR_JWT' } } : init);
  });
  const d = driver(page);
  await page.goto(`${origin}/demo/index.html`);
  await d.until(() => page.evaluate(() => document.querySelectorAll('.dc-row').length > 0), 'started', 120_000);
  await d.menu('New Page');
  let n = 0;
  const asked = async (name, go) => {
    await d.menu('Data Source…', 'Create');
    await page.locator('.dc-picker-tab[data-section="tables"]').click();
    await d.places('Words', 'desk::D');
    const button = (its) => page.locator('.dc-picker:not(dialog)').getByRole('button', { name: its, exact: true });
    await button(name).click();
    await go?.(button);
    const notes = page.locator('.dc-picker-list .dc-picker-note');
    const window_ = page.getByRole('dialog', { name: 'Sign in to Snowflake' });
    await d.until(async () => {
      if (real && await window_.count() > 0) { await window_.getByLabel('Token').fill((await person.signIn({ account: '' })).token); await window_.getByRole('button', { name: 'Sign in' }).click(); await window_.waitFor({ state: 'detached' }); }
      return await notes.count() > 0 && await page.locator('.dc-picker-list [role=status]').count() === 0;
    }, 'answered', 120_000);
    await page.screenshot({ path: `${W}/${ON}-${n++}.png` });
    const lines = await notes.evaluateAll((all) => all.map((x) => x.firstChild.textContent));
    await page.keyboard.press('Escape');
    await page.locator('.dc-picker').waitFor({ state: 'detached' });
    return lines;
  };
  console.log('deploy', await asked('Deploy'));
  for (const c of JSON.parse(readFileSync(`${W}/cases.json`, 'utf8'))) {
    const said = await asked('Load a file…', async (button) => {
      await page.locator('.dc-picker-list input[type=file]').setInputFiles(c.files.map((f) => ({ name: f.name, mimeType: 'text/csv', buffer: Buffer.from(f.text) })));
      await button('Load').click();
    });
    out.push({ what: c.what, said });
    console.log('-', c.what, '\n    ', said.join(' | '));
  }
} catch (e) { console.log('FAILED', ON === 'snowflake' ? String(e).slice(0, 300) : e); } finally {
  writeFileSync(`${W}/page-${ON}.json`, JSON.stringify(out));
  await browser.close(); await close(); await server?.stop();
  if (real) await real.asked(person, `DROP SCHEMA IF EXISTS ${G} CASCADE`);
}
