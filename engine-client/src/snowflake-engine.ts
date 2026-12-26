// PROTOTYPE of a trial by hand, never committed: a page's queries on Snowflake over its SQL API.

import { failure } from './raised.ts';
import { sending } from './run-frame.ts';
import type { PlannedSql } from './planned-sql.ts';
import { sentAsText, typedByPlan, type QueryEngine, type RawTable } from './query-engine.ts';
import type { Plan } from './relation-type.ts';
import type { ResultTable, Scalar } from './result.ts';
import { dayText, exactInteger, timestampText, timeText } from './values.ts';

interface Kind { readonly name: string; readonly type: string; readonly scale: number | null }
interface Said {
  readonly message: string; readonly code?: string; readonly statementHandle?: string; readonly statementHandles?: readonly string[];
  readonly data?: readonly (readonly (string | null)[])[];
  readonly resultSetMetaData?: { readonly numRows: number; readonly rowType: readonly Kind[]; readonly partitionInfo: readonly { readonly rowCount: number; readonly uncompressedSize: number }[] };
}
export interface TrialOn { signIn(): Promise<{ readonly token: string; readonly kind: string }>; readonly mode?: 'sync' | 'async' | 'alone' }

/** A count of whole units and a fraction, as Snowflake writes a time or an instant, in microseconds, floored. */
function micros(text: string): bigint {
  const [, sign, whole, fraction = ''] = /^(-?)(\d+)(?:\.(\d+))?$/.exec(text)!;
  const nanos = BigInt(whole! + fraction.slice(0, 9).padEnd(9, '0')) * (sign === '-' ? -1n : 1n);
  const at = nanos / 1000n;
  return nanos < 0n && nanos % 1000n !== 0n ? at - 1n : at;
}

export function readerOf(kind: Kind): (text: string) => Scalar {
  switch (kind.type.toLowerCase()) {
    case 'fixed': return kind.scale === 0 ? (t) => exactInteger(BigInt(t)) : (t) => t;
    case 'real': return (t) => (t === 'inf' ? Infinity : t === '-inf' ? -Infinity : Number(t));
    case 'boolean': return (t) => t === 'true' || t === '1';
    case 'date': return (t) => dayText(Number(t));
    case 'time': return (t) => timeText(micros(t));
    case 'timestamp_ntz': case 'timestamp_ltz': return (t) => timestampText(micros(t));
    case 'timestamp_tz': return (t) => timestampText(micros(t.split(' ')[0]!));
    case 'text': case 'variant': case 'object': case 'array': return (t) => t;
    default: throw new Error(`Snowflake answers a ${kind.type}, which is not read`);
  }
}

/** What each statement cost, for the trial. */
export interface Sent { readonly sql: string; readonly ms: number; readonly rows: number; readonly parts: number; readonly bytes: number; readonly trips: number; readonly handle: string }

export class SnowflakeEngine implements QueryEngine {
  readonly name = 'snowflake';
  readonly databaseType = 'Snowflake';
  readonly sent: Sent[] = [];
  readonly #on: TrialOn;

  constructor(on: TrialOn) {
    this.#on = on;
  }

  async execute(plan: Plan, epoch: number, signal?: AbortSignal): Promise<ResultTable> {
    const parts: RawTable[] = [];
    await this.#answer(plan, epoch, (part) => { parts.push(part); }, signal);
    const [first] = parts;
    const raw: RawTable = parts.length === 1 ? first! : { ...first!, rowCount: parts.reduce((n, p) => n + p.rowCount, 0),
      columns: first!.columns.map((c, i) => ({ name: c.name, values: parts.flatMap((p) => p.columns[i]!.values) })) };
    return typedByPlan(raw, plan);
  }

  async stream(plan: Plan, epoch: number, onChunk: (chunk: ResultTable) => void, signal?: AbortSignal): Promise<void> {
    await this.#answer(plan, epoch, (part) => onChunk(typedByPlan(part, plan)), signal);
  }

  async run(_sql: PlannedSql): Promise<RawTable> {
    throw new Error('a statement of no plan is not sent to Snowflake');
  }

  async close(): Promise<void> {}

  async #answer(plan: Plan, epoch: number, onPart: (part: RawTable) => void, signal?: AbortSignal): Promise<void> {
    sending("Snowflake's SQL API");
    const started = performance.now();
    const { connection, session } = (plan as unknown as { on: { connection: { specification: Record<string, string> }; session: readonly string[] } }).on;
    const a = connection.specification;
    const api = `https://${[a['accountName'], a['region'], a['cloudType']].join('.')}.snowflakecomputing.com/api/v2/statements`;
    let trips = 0;
    let bytes = 0;
    const ask = async (method: 'GET' | 'POST', path: string, body?: object): Promise<{ status: number; said: Said }> => {
      const { token, kind } = await this.#on.signIn();
      trips += 1;
      const answer = await fetch(api + path, { method, redirect: 'error', ...(signal && method === 'GET' ? { signal } : {}),
        headers: { Authorization: `Bearer ${token}`, 'X-Snowflake-Authorization-Token-Type': kind, Accept: 'application/json', 'Content-Type': 'application/json' },
        ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
      const text = await answer.text();
      bytes += text.length;
      return { status: answer.status, said: JSON.parse(text) as Said };
    };
    const refused = (said: Said): Error => failure(said.message, plan.sql, {});
    const mode = this.#on.mode ?? 'sync';
    const text = sentAsText(plan);
    const up = (name: string): string => name.toUpperCase();
    const taken = await ask('POST', mode === 'async' ? '?async=true' : '', { statement: mode === 'alone' ? text : [...session, text].join('\n;\n'),
      database: up(a['databaseName']!), warehouse: up(a['warehouseName']!), ...(a['role'] ? { role: up(a['role']) } : {}),
      parameters: { ...(mode === 'alone' ? { TIMEZONE: 'UTC' } : { MULTI_STATEMENT_COUNT: '0' }) } });
    if (taken.status >= 300) throw refused(taken.said);
    const ended = async (handle: string, first?: { status: number; said: Said }): Promise<Said> => {
      for (let got = first ?? await ask('GET', `/${handle}`), wait = 100; ; got = await ask('GET', `/${handle}`), wait = Math.min(wait * 1.5, 3000)) {
        if (got.status === 200) return got.said;
        if (got.status !== 202 && got.status !== 429) throw refused(got.said);
        await new Promise((r) => setTimeout(r, wait));
        if (signal?.aborted) {
          await ask('POST', `/${handle}/cancel`, {});
          signal.throwIfAborted();
        }
      }
    };
    let said = await ended(taken.said.statementHandle!, taken);
    let handle = said.statementHandle ?? taken.said.statementHandle!;
    if (mode !== 'alone') {
      handle = said.statementHandles!.at(-1)!;
      said = await ended(handle);
    }
    const meta = said.resultSetMetaData!;
    const read = meta.rowType.map(readerOf);
    const part = (data: readonly (readonly (string | null)[])[]): RawTable => ({
      columns: meta.rowType.map((k, i) => ({ name: k.name, values: data.map((row) => (row[i] == null ? null : read[i]!(row[i]!))) })),
      rowCount: data.length, epoch, elapsedMs: performance.now() - started,
    });
    onPart(part(said.data ?? []));
    for (let p = 1; p < meta.partitionInfo.length; p++) onPart(part((await ask('GET', `/${handle}?partition=${p}`)).said.data ?? []));
    this.sent.push({ sql: plan.sql, ms: Math.round(performance.now() - started), rows: meta.numRows, parts: meta.partitionInfo.length, bytes, trips, handle });
  }
}
