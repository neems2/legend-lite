// How much does the tab's legend-engine answer cost by going into Java and back? (a spike, 2026-12-15)
import { performance } from 'node:perf_hooks';
import { pathToFileURL } from 'node:url';

const [dir, writerDir] = process.argv.slice(2);
const { load } = await import(pathToFileURL(dir + '/wasm-gc-module-runtime.js').href);
const teavm = await load(dir + '/classes.wasm', {
  stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; },
});
const ask = (exp, ...args) => teavm.exports[exp](...args);
// the writer alone, a module of its own (a second runtime, as the tab loads two modules today)
const { load: loadWriter } = await import(pathToFileURL(writerDir + '/wasm-gc-module-runtime.js').href);
const writer = await loadWriter(writerDir + '/classes.wasm', {
  stackDeobfuscator: { enabled: false },
  installImports(o) { o.teavmConsole = o.teavmConsole || {}; o.teavmConsole.putcharStdout = () => {}; o.teavmConsole.putcharStderr = () => {}; },
});
const write = (exp, ...args) => writer.exports[exp](...args);
const okBody = (folded) => {
  if (!folded.startsWith('OK\n200\n')) throw new Error('not a 200: ' + folded.slice(0, 400));
  return folded.slice(folded.indexOf('\n', 7) + 1);
};

const MODEL = `###Relational
Database trades::DB
(
    Table TRADES
    (
        region VARCHAR(32), desk VARCHAR(32), book VARCHAR(32),
        year INTEGER, qtr VARCHAR(8),
        notional DOUBLE, pnl DOUBLE, qty INTEGER
    )
)

###Connection
RelationalDatabaseConnection trades::Conn
{
    type: DuckDB;
    specification: DuckDB { };
    auth: Test;
}

###Runtime
Runtime trades::RT
{
    mappings: [];
    connections:
    [
        trades::DB: [ c1: trades::Conn ]
    ];
}
`;
const QUERY = '|#>{trades::DB.TRADES}#->select(~[region, desk, year, notional, pnl, qty])';
const PURE_V1 = '/api/pure/v1';
const lambda = okBody(ask('pureV1OrError', `${PURE_V1}/grammar/grammarToJson/lambda`, 'returnSourceInformation=false', QUERY));
const input = JSON.stringify({ clientVersion: 'vX_X_X', context: { _type: 'BaseExecutionContext' }, function: JSON.parse(lambda),
  model: { _type: 'text', code: MODEL }, runtime: { runtime: 'trades::RT' } });
const plan = okBody(ask('executeJsonPlanOrError', input, JSON.stringify([MODEL])));
const planned = JSON.parse(plan);

// what the tab's database would hand back: rows as JavaScript values
const rowsOf = (n) => Array.from({ length: n }, (_, i) => ({
  region: i % 3 === 0 ? 'EMEA' : i % 3 === 1 ? 'APAC' : null, desk: `desk-${i % 97}`, year: 2000 + (i % 25),
  notional: i % 11 === 0 ? i * 1e9 + 0.1 : (i + 1) / 7, pnl: i % 13 === 0 ? null : i % 5 === 0 ? (i + 1) * 1e-5 : 1.5 * (i + 1), qty: i,
}));

// Java's Double.toString layout over JavaScript's shortest digits
function javaDouble(d) {
  if (!Number.isFinite(d)) return 'null';
  if (d === 0) return Object.is(d, -0) ? '-0.0' : '0.0';
  const a = Math.abs(d);
  if (a >= 1e-3 && a < 1e7) { const s = String(d); return s.includes('.') ? s : s + '.0'; }
  const [m, e] = d.toExponential().split('e');
  return (m.includes('.') ? m : m + '.0') + 'E' + (e.startsWith('+') ? e.slice(1) : e);
}

// the answer written directly by the host, from the plan half's frame and the rows
function direct(planned, rows) {
  const names = planned.columns;
  const types = Object.fromEntries(planned.resultColumns.map((c) => [c.name, c.type]));
  const head = '{"builder": ' + JSON.stringify(planned.builder) + ', "activities": ' + JSON.stringify(planned.activities)
    + ', "result" : {"columns" : ' + JSON.stringify(names) + ', "rows" : [';
  const parts = [];
  for (const r of rows) {
    let s = '{"values": [';
    for (let i = 0; i < names.length; i++) {
      const v = r[names[i]];
      if (i) s += ',';
      if (v === null || v === undefined) s += 'null';
      else if (types[names[i]] === 'Float') s += javaDouble(v);
      else if (typeof v === 'string') s += JSON.stringify(v);
      else s += String(v);
    }
    parts.push(s + ']}');
  }
  return head + parts.join(',') + ']}}';
}


const ms = (f) => { const t = performance.now(); const v = f(); return [v, performance.now() - t]; };
const order = planned.resultColumns.map((c) => c.name);
const kinds = order.map((n) => (n === 'region' || n === 'desk' ? 's' : 'n')).join('');
console.log(`result columns: ${order.join(', ')}; kinds ${kinds}`);
for (const n of [1000, 100000, 500000]) {
  const rows = rowsOf(n);
  // what the tab's database really hands back: columns
  const columns = order.map((name) => rows.map((r) => r[name] ?? null));
  const best = {};
  const keep = (k, t) => { best[k] = Math.min(best[k] ?? Infinity, t); };
  let same = true;
  for (let round = 0; round < 3; round++) {
    const [rowsJson, toText] = ms(() => JSON.stringify(rows));
    const [folded, inJava] = ms(() => ask('executeJsonAnswerOrError', plan, rowsJson));
    const today = okBody(folded);
    keep('today', toText + inJava); keep('todayText', toText); keep('todayJava', inJava);
    const [foldedW, inWriter] = ms(() => write('executeJsonAnswerOrError', plan, rowsJson));
    keep('writerText', toText + inWriter);
    const [foldedC, inColumns] = ms(() => write('executeJsonAnswerColumnsOrError', plan, columns, kinds, n));
    keep('writerColumns', inColumns);
    const [own, inHost] = ms(() => direct(planned, rows));
    keep('host', inHost);
    same = same && okBody(foldedW) === today && okBody(foldedC) === today && own === today;
    if (okBody(foldedC) !== today && round === 0) {
      const c = okBody(foldedC); let at = 0; while (at < c.length && c[at] === today[at]) at++;
      console.log(`  columns differ at ${at}: today ...${today.slice(Math.max(0, at - 60), at + 60)}... columns ...${c.slice(Math.max(0, at - 60), at + 60)}...`);
    }
  }
  const f = (x) => x.toFixed(0).padStart(6);
  console.log(`n=${n}: today (rows as JSON text, the planner's module) ${f(best.today)} ms [to text ${f(best.todayText)}, in Java ${f(best.todayJava)}]`
    + ` | writer module, JSON text ${f(best.writerText)} ms | writer module, columns ${f(best.writerColumns)} ms | hand-written JS ${f(best.host)} ms | same bytes ${same}`);
}
