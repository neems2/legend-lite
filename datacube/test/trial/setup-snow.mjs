// The trial's tables on Snowflake, in a schema of its own: made by lite's own load of a small file, then filled by rows the database makes.
import { readFileSync, writeFileSync, existsSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { fileURLToPath, pathToFileURL } from 'node:url';
const repo = '/home/user/legend-lite';
process.env.LEGENDLITE_PCT_CLOUD_PROPERTIES ??= '/root/.legendlite/cloud-pct.properties';
const { asked, connection, signedIn } = await import(`${repo}/engine-client/test/snowflake-account.ts`);
const { commandOnSnowflake } = await import(`${repo}/engine-client/src/doors/snowflake.ts`);
const { WasmGrammar } = await import(`${repo}/engine-client/src/legend/wasm-grammar.ts`);
const { answer } = await import(`${repo}/engine-client/src/legend/planner-answer.ts`);
const { model } = await import('./model.mjs');

const dir = pathToFileURL(`${repo}/bazel-bin/wasm/planner/`).href;
const runtime = await import(new URL('wasm-gc-module-runtime.js', dir).href);
const module = await runtime.load(fileURLToPath(new URL('classes.wasm', dir)), { stackDeobfuscator: { enabled: false }, installImports(i) { i.teavmConsole = { putcharStdout() {}, putcharStderr() {} }; } });
const planner = new WasmGrammar({ ask: async (r) => answer(module, r) });

const OWN = `lite_grid_${randomUUID().slice(0, 8)}`;
writeFileSync(new URL('own.txt', import.meta.url), OWN);
const on = signedIn();
const run = (sql) => asked(on, sql);
const MODEL = model(OWN, connection);
writeFileSync(new URL('snow.pure', import.meta.url), MODEL);
await run(`CREATE SCHEMA ${OWN}`);
await run(`CREATE STAGE ${OWN}.LANDING`);
await run(`COPY INTO '@${OWN}.LANDING/trades.csv' FROM (SELECT 'seed' AS ID, 'AAPL' AS SYMBOL, 'Rates' AS DESK, 'EMEA' AS REGION, 'alice' AS TRADER, '2024-01-02' AS TRADE_DATE, '2024-01-02 09:30:00.123456' AS BOOKED_AT, 10 AS QTY, 1.5 AS PRICE, 15.00 AS NOTIONAL, 0.1 AS PNL, 'true' AS HEDGED)`
  + ` FILE_FORMAT = (TYPE = CSV COMPRESSION = NONE FIELD_OPTIONALLY_ENCLOSED_BY = '"') SINGLE = TRUE HEADER = TRUE`);
const landed = await commandOnSnowflake(on, planner, MODEL, `${OWN}::Kept`, { load: { ingest: `${OWN}::Trades`, request: 'seed', files: [{ dataset: 'TRADE', address: '@LANDING/trades.csv' }] } });
console.log('landed', landed.rows);
const columns = (await run(`SELECT COLUMN_NAME, DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = '${OWN.toUpperCase()}' AND TABLE_NAME = 'TRADE' ORDER BY ORDINAL_POSITION`));
console.log(columns.map((c) => c.join(' ')).join(', '));
const N = Number(process.argv[2] ?? 1_000_000);
const of = (list) => `GET(ARRAY_CONSTRUCT(${list.map((x) => `'${x}'`).join(', ')}), MOD(ABS(HASH(SEQ8(), 'x')), ${list.length}))::VARCHAR`;
const pick = (list, salt) => of(list).replace("'x'", `'${salt}'`);
const values = { ID: `'T' || SEQ8()`, SYMBOL: pick(['AAPL', 'MSFT', 'IBM', 'GOOG', 'AMZN', 'TSLA', 'NVDA', 'JPM', 'GS', 'MS', 'BAC', 'C'], 's'), DESK: pick(['Rates', 'Credit', 'FX', 'Equities', 'Commodities', 'Options'], 'd'),
  REGION: pick(['EMEA', 'AMER', 'APAC'], 'r'), TRADER: `'trader' || MOD(ABS(HASH(SEQ8(), 't')), 200)`, TRADE_DATE: `DATEADD(DAY, MOD(ABS(HASH(SEQ8(), 'y')), 700), '2023-01-02'::DATE)`,
  BOOKED_AT: `DATEADD(MICROSECOND, MOD(ABS(HASH(SEQ8(), 'b')), 60000000000000), '2023-01-02'::TIMESTAMP_NTZ)`, QTY: `MOD(ABS(HASH(SEQ8(), 'q')), 100000)`,
  PRICE: `(MOD(ABS(HASH(SEQ8(), 'p')), 500000000) / 1000000)::NUMBER(18,6)`, NOTIONAL: `(MOD(ABS(HASH(SEQ8(), 'n')), 10000000000) / 100)::NUMBER(20,2)`, PNL: `(MOD(HASH(SEQ8(), 'l'), 1000000) / 7)::DOUBLE`, HEDGED: `MOD(ABS(HASH(SEQ8(), 'h')), 2) = 0` };
const names = columns.map((c) => c[0]);
await run(`INSERT INTO ${OWN}.TRADE (${names.map((n) => `"${n}"`).join(', ')}) SELECT ${names.map((n) => values[n] ?? (n === 'LAKE_IN_ID' ? '1' : n === 'LAKE_OUT_ID' ? '999999999' : 'NULL')).join(', ')} FROM TABLE(GENERATOR(ROWCOUNT => ${N}))`);
await run(`CREATE TABLE ${OWN}.TRADE_NOW AS SELECT ID, SYMBOL, DESK, REGION, TRADER, TRADE_DATE, BOOKED_AT, QTY, PRICE, NOTIONAL, PNL, HEDGED FROM ${OWN}.TRADE WHERE LAKE_OUT_ID = 999999999`);
await run(`CREATE TABLE ${OWN}.DESK AS SELECT DISTINCT DESK AS NAME, 'head of ' || DESK AS HEAD FROM ${OWN}.TRADE`);
console.log('rows', await run(`SELECT COUNT(*) FROM ${OWN}.TRADE_NOW`), 'schema', OWN);
