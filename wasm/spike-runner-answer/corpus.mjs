// The runner-side writer against today's Java writer, cell kind by cell kind (a spike, 2026-12-15).
import { performance } from 'node:perf_hooks';
import { pathToFileURL } from 'node:url';

const [dir, repo] = process.argv.slice(2);
const { engineAnswerText } = await import(pathToFileURL(repo + '/wasm/spike-runner-answer/engine-answer.ts').href);
const { load } = await import(pathToFileURL(dir + '/wasm-gc-module-runtime.js').href);
const teavm = await load(dir + '/classes.wasm', {
  stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; },
});
const ask = (exp, ...args) => teavm.exports[exp](...args);
const okBody = (folded) => {
  if (!folded.startsWith('OK\n200\n')) throw new Error('not a 200: ' + folded.slice(0, 600));
  return folded.slice(folded.indexOf('\n', 7) + 1);
};
// edge-engine.ts hostRows, as it is today (the rows the tab hands the planner's writer)
const cellToken = (v) => v === null ? 'null' : typeof v === 'bigint' ? v.toString()
  : typeof v === 'number' ? (Object.is(v, -0) ? '-0.0' : Number.isFinite(v) ? String(v) : JSON.stringify(String(v))) : JSON.stringify(v);
const hostRows = (raw) => '[' + Array.from({ length: raw.rowCount }, (_, r) =>
  '{' + raw.columns.map((c) => `${JSON.stringify(c.name)}:${cellToken(c.values[r] ?? null)}`).join(',') + '}').join(',') + ']';

const MODEL = `###Relational
Database t::DB
(
    Table T
    (
        s VARCHAR(200), i INTEGER, b BIGINT, d DOUBLE, r REAL, m DECIMAL(20,2), day DATE, ts TIMESTAMP, ok BIT
    )
)

###Connection
RelationalDatabaseConnection t::Conn
{
    type: DuckDB;
    specification: DuckDB { };
    auth: Test;
}

###Runtime
Runtime t::RT
{
    mappings: [];
    connections:
    [
        t::DB: [ c1: t::Conn ]
    ];
}
`;
const PURE_V1 = '/api/pure/v1';
const planOf = (query) => {
  const lambda = okBody(ask('pureV1OrError', `${PURE_V1}/grammar/grammarToJson/lambda`, 'returnSourceInformation=false', query));
  const input = JSON.stringify({ clientVersion: 'vX_X_X', context: { _type: 'BaseExecutionContext' }, function: JSON.parse(lambda),
    model: { _type: 'text', code: MODEL }, runtime: { runtime: 't::RT' } });
  const text = okBody(ask('executeJsonPlanOrError', input, JSON.stringify([MODEL])));
  return { text, plan: JSON.parse(text) };
};
const table = (columns) => ({ rowCount: Object.values(columns)[0].length, columns: Object.entries(columns).map(([name, values]) => ({ name, values })) });

const VALUES = {
  s: ['', 'plain', 'a "quote"', 'back\\slash', 'line\nbreak\ttab\r', '\u0001\u001f control', 'é ü ñ', '😀 emoji', '</script>', 'a/b', '  sep', null],
  i: [0, -1, 2147483647, -2147483648, 7, null],
  b: [0, 9007199254740991, 9223372036854775807n, -9223372036854775808n, -5n, null],
  d: [1e-323, 1.5e-323, 5e-323, 2e-323, 9e-323, 1e-322, 3e-320, 2e-308, 4e-320, 0, -0, 1e-3, 9.999e-4, 1e7, 9999999.999, 1e21, 1e-7, 5e-324, 1.7976931348623157e308, 0.1 + 0.2, 123456789.125, NaN, Infinity, -Infinity,
    2 ** 53, 1 / 3, 100, 1.5, -2.5e-10, 1e22, 1.0e23, 4.35, 2e-3, 123456.7, 1234567.8, 12345678.9, null],
  r: [0.10000000149011612, 3.4028234663852886e38, 1.401298464324817e-45, 16777216, 0.5, 1.100000023841858, 33.33333206176758, NaN, null],
  m: ['0.00', '-12.50', '123456789012345678.99', '1.00', '0.10', null],
  day: ['2024-06-03', '1999-12-31', '0099-01-01', '2024-02-29', null],
  ts: ['2024-06-03 09:07:00', '2024-06-03 09:07:00.5', '2024-06-03 09:07:00.123456', '2024-06-03T09:07:00.123456789', '1970-01-01 00:00:00',
    '0099-01-01 00:00:00', '2024-12-31 23:59:59.999999', null],
  ok: [true, false, null],
};

let cases = 0, same = 0, fellBack = 0;
const report = (name, plan, raw) => {
  cases++;
  const java = okBody(ask('executeJsonAnswerOrError', plan.text, hostRows(raw)));
  const own = engineAnswerText(plan.plan.write, raw);
  if (own === null) { fellBack++; console.log(`  ${name}: not the runner's (handed to Java)`); return; }
  if (own === java) { same++; return; }
  let at = 0; while (at < own.length && own[at] === java[at]) at++;
  console.log(`  ${name}: DIFFERS at ${at}\n     java:   ${java.slice(Math.max(0, at - 70), at + 70)}\n     runner: ${own.slice(Math.max(0, at - 70), at + 70)}`);
};

// one column at a time, then all together; one value at a time for the awkward ones
const all = planOf('|#>{t::DB.T}#->select(~[s, i, b, d, r, m, day, ts, ok])');
console.log('spellings: ' + all.plan.write.cells.map((c) => `${c.column}:${c.spelling}`).join(' '));
for (const [name, values] of Object.entries(VALUES)) {
  const one = planOf(`|#>{t::DB.T}#->select(~[${name}])`);
  values.forEach((v, k) => report(`${name}[${k}] ${typeof v === 'bigint' ? v + 'n' : JSON.stringify(v)}`, one, table({ [name]: [v] })));
}
const n = Math.max(...Object.values(VALUES).map((v) => v.length));
report('every column, every value', all, table(Object.fromEntries(Object.entries(VALUES).map(([k, v]) => [k, Array.from({ length: n }, (_, r) => v[r % v.length])]))));
report('no rows', all, table(Object.fromEntries(Object.keys(VALUES).map((k) => [k, []]))));
// a computed column and a renamed one, a filter and a sort: the frame is the plan's whatever the query
const shaped = planOf("|#>{t::DB.T}#->filter(x|$x.i > 0)->extend(~twice: x|$x.d * 2)->select(~[s, twice, m])");
console.log('spellings: ' + shaped.plan.write.cells.map((c) => `${c.column}:${c.spelling}`).join(' '));
report('a computed column', shaped, table({ s: ['a', 'b'], twice: [3, 1e10], m: ['1.50', null] }));
const grouped = planOf("|#>{t::DB.T}#->groupBy(~[s], ~[total: x|$x.d : y|$y->sum(), n: x|$x.i : y|$y->count(), avg: x|$x.m : y|$y->average()])");
console.log('spellings: ' + grouped.plan.write.cells.map((c) => `${c.column}:${c.spelling}`).join(' '));
report('an aggregate', grouped, table({ s: ['a', null], total: [1.5, 2e-5], n: [3, 0n], avg: [0.25, null] }));
console.log(`cases ${cases}: same bytes ${same}, differ ${cases - same - fellBack}, handed to Java ${fellBack}`);

// the cost, on the wide table
const big = 200000;
const wide = table(Object.fromEntries(Object.entries(VALUES).map(([k, v]) => {
  const ok = v.filter((x) => x !== null && !(typeof x === 'number' && !Number.isFinite(x)));
  return [k, Array.from({ length: big }, (_, r) => (r % 17 === 0 ? null : ok[r % ok.length]))];
})));
const ms = (f) => { const t = performance.now(); const v = f(); return [v, performance.now() - t]; };
let bestJava = Infinity, bestOwn = Infinity, equal = true;
for (let round = 0; round < 3; round++) {
  const [java, tj] = ms(() => okBody(ask('executeJsonAnswerOrError', all.text, hostRows(wide))));
  const [own, to] = ms(() => engineAnswerText(all.plan.write, wide));
  bestJava = Math.min(bestJava, tj); bestOwn = Math.min(bestOwn, to); equal = equal && own === java;
}
console.log(`${big} rows x 9 columns: through Java ${bestJava.toFixed(0)} ms; on the runner's side ${bestOwn.toFixed(0)} ms; same bytes ${equal}`);
