// The trial's own clicks again, their statements sent three ways, each on a copy of the tables that nothing was asked of before:
// S: the settings before each statement; A: alone, waited for (the trial's); N: alone, its settings with the request, and so that it can be stopped.
import { readFileSync, writeFileSync } from 'node:fs';
process.env.LEGENDLITE_PCT_CLOUD_PROPERTIES ??= '/root/.legendlite/cloud-pct.properties';
const repo = '/home/user/legend-lite';
const { asked, ACCOUNT, signedIn } = await import(`${repo}/engine-client/test/snowflake-account.ts`);
const [, account, warehouse, region, cloud, role] = /account: '([^']+)'; warehouse: '([^']+)'; region: '([^']+)'; cloudType: '([^']+)'; role: '([^']+)'/.exec(ACCOUNT);
const database = /name: '([^']+)'/.exec(ACCOUNT)[1];
const own = readFileSync(new URL('own.txt', import.meta.url), 'utf8').trim();
const on = signedIn();
const api = `https://${account}.${region}.${cloud}.snowflakecomputing.com/api/v2/statements`;
const SETUP = JSON.parse(process.env.SETUP);
const FREE = { TIMEZONE: 'UTC', DATE_OUTPUT_FORMAT: 'YYYY-MM-DD', TIME_OUTPUT_FORMAT: 'HH24:MI:SS', TIMESTAMP_NTZ_OUTPUT_FORMAT: 'YYYY-MM-DD HH24:MI:SS.FF3' };
const { token, kind } = await on.signIn();
let trips = 0;
const ask = async (method, path, body) => {
  trips += 1;
  const r = await fetch(api + path, { method, headers: { Authorization: `Bearer ${token}`, 'X-Snowflake-Authorization-Token-Type': kind, Accept: 'application/json', 'Content-Type': 'application/json' }, ...(body && { body: JSON.stringify(body) }) });
  const said = await r.json();
  if (r.status > 202) throw new Error(`${r.status} ${said.message}`);
  return [r.status, said];
};
const ended = async (handle, first) => {
  let got = first ?? await ask('GET', `/${handle}`);
  for (let wait = 100; got[0] === 202; wait = Math.min(wait * 1.25, 5000)) { await new Promise((r) => setTimeout(r, wait)); got = await ask('GET', `/${handle}`); }
  return got[1];
};
const where = { database: database.toUpperCase(), warehouse: warehouse.toUpperCase(), role: role.toUpperCase() };
const send = async (way, sql) => {
  const t = performance.now();
  let handle; let said;
  if (way === 'S') {
    const [, taken] = await ask('POST', '?async=true', { ...where, statement: [...SETUP, sql].join('\n;\n'), parameters: { MULTI_STATEMENT_COUNT: '0' } });
    handle = (await ended(taken.statementHandle)).statementHandles.at(-1);
    said = await ended(handle);
  } else {
    // R: waited for as A is, all its settings with it, and an id of its own by which it can be stopped
    const first = await ask('POST', way === 'N' ? '?async=true' : way === 'R' ? `?requestId=${crypto.randomUUID()}` : '', { ...where, statement: sql, parameters: way === 'A' ? { TIMEZONE: 'UTC' } : FREE });
    handle = first[1].statementHandle;
    said = await ended(handle, way === 'N' ? undefined : first);
  }
  for (let p = 1; p < said.resultSetMetaData.partitionInfo.length; p++) await ask('GET', `/${handle}?partition=${p}`);
  return performance.now() - t;
};
const clicks = JSON.parse(readFileSync(new URL('snow-alone-n1.json', import.meta.url), 'utf8')).filter((c) => c.sql.length > 0);
const middle = (xs) => { const s = [...xs].sort((a, b) => a - b); return s.length % 2 ? s[(s.length - 1) / 2] : (s[s.length / 2 - 1] + s[s.length / 2]) / 2; };
const WAYS = (process.env.WAYS ?? 'S,A,N').split(',');
const out = {};
for (const round of (process.env.ROUNDS ?? '1,2').split(',')) for (const way of WAYS) {
  const schema = `${own}_${way}${round}`.toUpperCase();
  await asked(on, `CREATE OR REPLACE SCHEMA ${schema} CLONE ${own}`);
  for (const c of clicks) {
    trips = 0;
    let ms = 0;
    for (const sql of c.sql) ms += await send(way, sql.replaceAll(/LITE_GRID_[0-9A-F]{8}_[A-Z]\d/gi, (m) => (m === m.toUpperCase() ? schema : schema.toLowerCase())));
    (out[way] ??= []).push({ round, what: c.what, ms: Math.round(ms), statements: c.sql.length, trips });
  }
}
writeFileSync(new URL(`again-${WAYS.join('')}.json`, import.meta.url), JSON.stringify(out, null, 1));
for (const way of WAYS) {
  const opening = out[way].filter((c) => c.what.startsWith('open the'));
  const rest = out[way].filter((c) => !c.what.startsWith('open the'));
  console.log(way, 'opening', Math.round(middle(opening.map((c) => c.ms))), 'a click', Math.round(middle(rest.map((c) => c.ms))), `of ${rest.length}`, 'trips a statement', (rest.reduce((n, c) => n + c.trips, 0) / rest.reduce((n, c) => n + c.statements, 0)).toFixed(1));
}
