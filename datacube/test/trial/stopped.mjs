// As alice through lite's server: a query her page leaves, and the whole table read.
import { readFileSync } from 'node:fs';
const said = await (await fetch('http://127.0.0.1:48123/said')).json();
const model = readFileSync('/tmp/lite-trial/pg.pure', 'utf8').replace('PORT', String(said.postgres));
const api = `http://127.0.0.1:${said.lite}/api/lite/v1`;
const ticket = async () => (await fetch('http://127.0.0.1:48123/ticket')).text();
const sessions = async () => Number((await (await fetch('http://127.0.0.1:48123/log')).text()).split(' ')[1]);
const parsed = async (text) => (await (await fetch(`${api}/query/parse`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ text }) })).json()).query;
const run = async (query, signal) => fetch(`${api}/query/run`, { method: 'POST', signal, headers: { 'Content-Type': 'application/json', Authorization: await ticket() }, body: JSON.stringify({ model, query, runtime: 'lite_grid::RT', params: {}, format: 'arrow' }) });
const slow = await parsed("|#>{lite_grid::DB.lite_grid.TRADE_NOW}#->select(~[QTY])->join(#>{lite_grid::DB.lite_grid.TRADE_NOW}#->select(~[ID, DESK]), meta::pure::functions::relation::JoinKind.INNER, {a, b | $a.QTY > 0})->groupBy(~[DESK], ~[N: x | $x.QTY : y | $y->sum()])->sort(ascending(~N))->limit(1)");
const stop = new AbortController();
const at = performance.now();
const going = run(slow, stop.signal).then(async (r) => `${r.status} ${(await r.text()).slice(0, 300)}`, (e) => e.name);
await new Promise((r) => setTimeout(r, 1200));
console.log('while it runs, her sessions:', await sessions());
stop.abort();
const left = performance.now();
let gone; while (performance.now() - left < 15000) { if (await sessions() === 0) { gone = Math.round(performance.now() - left); break; } await new Promise((r) => setTimeout(r, 25)); }
console.log('stopped after', Math.round(left - at), 'ms:', await going, '; her session gone after', gone, 'ms');
const whole = await parsed("|#I{lite_grid::Trades.TRADE}#->latest()");
const t = performance.now();
const r = await fetch(`${api}/query/run`, { method: 'POST', headers: { 'Content-Type': 'application/json', Authorization: await ticket() }, body: JSON.stringify({ model, query: whole, runtime: 'lite_grid::Kept', params: {}, format: 'arrow' }) });
const bytes = (await r.arrayBuffer()).byteLength;
console.log('every row:', r.status, Math.round(performance.now() - t), 'ms,', Math.round(bytes / 1024 / 1024), 'MB');
