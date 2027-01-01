// THE SWAPS DESK LIVE IN THE TAB, CHECKED (//datacube:verify_swaps_desk_test): DataCube's own site as it is published --
// no config, no server behind it -- opened on the swaps desk (`#example=swaps-desk`, as Open…'s Examples open it), its
// rates market simulated and its swaps priced in the tab's own DuckDB (swaps/live-swaps.ts): its eight tabs, on each every
// grid's rows and every chart drawn, and the tab moving with the market (desk-tabs.mjs); the first tab then come back to
// while a read of its grids is refused, and moving again once none is. Then the trading desk opened in the same tab, and the
// swaps desk again: two desks with tables of the same names, each reading its own, and each moving once the page is left and
// come back to; and each said to have stopped once its database answers no more. A small book, 100 swaps, keeps it short. A
// screenshot of each tab is the test's output.
//
//   bazel run //datacube:verify_swaps_desk

// first: points Playwright at the Chromium Bazel fetched (as a browser_test; a no-op under bazel run)
import '../../tools/browser/pinned-chromium.mjs';
import { dirname } from 'node:path';
import { chromium } from 'playwright';
import { checkDeskTabs, drawnTiles, shownTiles } from './desk-tabs.mjs';
import { outPath, serve, siteRoot } from './harness.mjs';

const TABS = ['Book', 'P&L', 'Risk', 'Stress', 'Swaps', 'Rates', 'Clients', 'History'];
const outputs = dirname(outPath('desk/opened.png'));
const site = await serve(siteRoot());
const DESK = `http://127.0.0.1:${site.port}/demo/index.html?swaps=100&market-names=40&market-tape=5000&market-feed=off#example=swaps-desk`;

let failed = false;
const fail = (why) => { console.log(`FAIL ${why}`); failed = true; };
const ok = (what) => console.log(`ok   ${what}`);

let browser;
try {
  browser = await chromium.launch();
  const page = await (await browser.newContext({ viewport: { width: 1680, height: 1050 } })).newPage();
  page.on('pageerror', (e) => fail(`page error: ${e.message}`));
  page.on('console', (m) => { if (m.type() === 'error' || m.type() === 'warning') console.log(`[page ${m.type()}] ${m.text().slice(0, 300)}`); });
  // nothing leaves the loopback: the site is the page's whole world
  const away = [];
  page.on('request', (r) => { if (!/^(http:\/\/127\.0\.0\.1:|blob:|data:)/.test(r.url())) away.push(r.url()); });
  const started = Date.now();
  await page.goto(DESK);
  // the Stress tab's figures are worked out again every ten moves, half a minute apart
  await checkDeskTabs(page, { ok, fail, outputs, started, names: TABS, tickMs: 60_000 });

  // THE SWAPS PRICED: once at the start, then each time the market moved (local-host.ts `__swaps`, for this harness only)
  const priced = async () => {
    const { counts, live } = await page.evaluate(() => window.__swaps());
    if (counts.moves > 0 && counts.stresses > 0 && counts.lastFailure === null && live.lastFailure === null) ok(`the swaps priced at each of ${counts.moves} moves of the market, ${counts.deals} dealt since the start: ${JSON.stringify(counts)}`);
    else fail(`the swaps were not priced: ${JSON.stringify({ counts, live })}`);
  };
  await priced();

  /** The tiles of the tab shown that change, nothing touched: the first to, within 30 s. */
  const moving = async () => {
    const before = new Map((await shownTiles(page)).map((t) => [t.id, t.shows]));
    const end = Date.now() + 30_000;
    let changed = [];
    while (changed.length === 0 && Date.now() < end) {
      await page.waitForTimeout(1000);
      changed = (await shownTiles(page)).filter((t) => before.has(t.id) && before.get(t.id) !== t.shows);
    }
    return changed;
  };

  // A TAB LEFT, COME BACK TO WHILE A READ OF ITS GRIDS IS REFUSED (their grand total's): said in the status line, and no
  // longer once it is answered, what the tab shows moving again
  await page.evaluate(() => {
    const send = Worker.prototype.postMessage;
    Worker.prototype.postMessage = function (message, ...rest) {
      const [on, asked] = Array.isArray(message?.data) ? message.data : [];
      const total = typeof asked === 'string' && asked.includes("'[ROOT]'");
      // words the database cannot read: it refuses them, and says them
      return send.call(this, total ? { ...message, data: [on, 'refused by the harness'] } : message, ...rest);
    };
    window.__answer = () => { Worker.prototype.postMessage = send; };
  });
  await page.locator(`.dc-sheet-tab:has(.dc-sheet-label:text-is("${TABS[0]}"))`).first().click();
  const refusal = page.locator('.dc-app-status.bad');
  await refusal.waitFor({ timeout: 60_000 });
  const words = await refusal.textContent();
  await page.evaluate(() => window.__answer());
  await refusal.waitFor({ state: 'detached', timeout: 60_000 });
  const back = await moving();
  if (words.includes('refused by the harness') && back.length > 0) ok(`${TABS[0]}, come back to while a read of its grids was refused (${words}), says no more and moves: ${back.map((t) => t.id).join(', ')}`);
  else fail(`${TABS[0]}, come back to while a read of its grids was refused: ${JSON.stringify({ words, moving: back.map((t) => t.id) })}`);

  // STOPPED, AND SAID SO (desk-stopped.ts): the tab's workers sent nothing more -- each message kept, or `refused` -- the page
  // says that `what` has stopped, above the app and whole on a phone's screen, and no longer once the kept ones are answered
  const warning = page.locator('body > .warn:first-child');
  const stops = async (what, refused = false) => {
    if (await warning.count() > 0) fail(`${what}, going on, is said to have stopped`);
    await page.evaluate((why) => {
      const send = Worker.prototype.postMessage;
      const kept = [];
      Worker.prototype.postMessage = function (...message) {
        if (why !== undefined) throw new Error(why);
        kept.push([this, message]);
      };
      window.__answer = () => {
        Worker.prototype.postMessage = send;
        for (const [worker, message] of kept) send.apply(worker, message);
      };
    }, refused ? 'refused by the harness' : undefined);
    const screen = page.viewportSize();
    const phone = { width: 390, height: 664 };
    await page.setViewportSize(phone);
    await warning.waitFor({ timeout: 60_000 });
    await page.screenshot({ path: outPath(`desk/stopped-${what.replace(/[^A-Za-z]+/g, '-')}.png`) });
    const said = await warning.textContent();
    const [box, app] = await page.evaluate(() => ['.warn', '#app'].map((at) => document.querySelector(`body > ${at}`).getBoundingClientRect().toJSON()));
    const whole = box.top >= 0 && box.right <= phone.width && box.bottom <= app.top && Math.round(app.bottom) === phone.height;
    if (said.startsWith(`${what} has stopped on at least part of this page.`) && said.includes('refused by the harness') === refused && whole) ok(`stopped, and said so: ${said}`);
    else fail(`stopped, and the page says ${JSON.stringify({ said, box, app })}`);
    await page.setViewportSize(screen);
    if (refused) return;
    await page.evaluate(() => window.__answer());
    await warning.waitFor({ state: 'detached', timeout: 60_000 });
    ok(`${what}, answered again, goes on, and the page says no more`);
  };

  // THE OTHER DESK IN THE SAME TAB, and this one again, each from Open…'s Examples
  const open = async (example) => {
    await page.click('.dc-titlebar-menu');
    const item = page.locator('.dc-menu-item:has(> .dc-menu-label:text-is("Open…"))').first();
    if (!(await item.isVisible())) await page.locator('.dc-menu-item:has(> .dc-menu-label:text-is("File"))').first().hover();
    await item.click();
    await page.locator(`.dc-open-example[data-example="${example}"]`).click();
  };
  for (const [example, first] of [['trading-desk', 'Markets'], ['swaps-desk', 'Book']]) {
    await open(example);
    await page.locator(`.dc-sheet-tab .dc-sheet-label:text-is("${first}")`).waitFor({ timeout: 120_000 });
    const tiles = await drawnTiles(page, 120_000);
    await page.screenshot({ path: outPath(`desk/then-${example}.png`) });
    const wrong = tiles.filter((t) => t.errors.length > 0 || (t.kind === 'grid' ? t.rows === 0 : !t.drawn));
    if (wrong.length > 0) fail(`${example}, opened after the other: ${wrong.map((t) => `${t.id}: ${t.errors.join(' / ') || 'empty'}`).join('; ').slice(0, 600)}`);
    // left and come back to, as Safari keeps a page: told it is hidden and kept. What was under way then lands before the look
    await page.evaluate(() => dispatchEvent(new PageTransitionEvent('pagehide', { persisted: true })));
    await page.waitForTimeout(6000);
    if ((await moving()).length > 0) ok(`${example}, opened after the other: ${tiles.length} tiles filled, and moving, the page left and come back to`);
    else fail(`${example}, opened after the other, does not move once the page is left and come back to`);
    if (example === 'trading-desk') await stops('The market');
  }
  await priced();
  // last: a run refused halfway leaves its database in it
  await stops('Pricing', true);

  if (away.length === 0) ok('nothing asked of the network: the site and the tab answered everything');
  else fail(`the page reached past the site: ${away.slice(0, 5).join(', ')}`);
} catch (e) {
  fail(String(e?.stack ?? e));
} finally {
  await browser?.close();
  await site.close();
}
console.log(failed ? '\nFAIL the swaps desk in the tab' : '\nok   the swaps desk in the tab');
process.exit(failed ? 1 : 0);
