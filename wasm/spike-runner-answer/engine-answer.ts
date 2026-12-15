// LEGEND-ENGINE'S JSON ANSWER, WRITTEN ON THE RUNNER'S SIDE (a spike, 2026-12-15).
//
// The plan half (HostAnswers.jsonPlan) decides how the answer is written and says so as data (`write`): the frame's
// text around the rows, and for each of the answer's columns the plan's column it reads and the NAME of its cells'
// spelling, one of a closed list (edge.Presenter#engineSpelling). This file spells; it decides nothing. A name it has
// no rule for, a cell a rule does not read, or a column spelled JAVA answers `null`: the host then hands the rows to
// the planner's writer, as before, so nothing is ever guessed.
//
// Each rule is the Java writer's (edge.Presenter#writeEngine), held equal to it byte for byte by one corpus both run.

import type { RawTable } from '../../engine-client/src/engine.ts';
import type { Scalar } from '../../engine-client/src/result.ts';

/** The closed list of spellings a runner implements (edge.Presenter#engineSpelling); JAVA is "not on the runner's side". */
export const SPELLINGS = ['INTEGER', 'FLOAT', 'FLOAT4', 'DECIMAL_AS_FLOAT', 'DECIMAL', 'BOOLEAN', 'TEXT', 'DAY', 'DATETIME'] as const;
export type Spelling = (typeof SPELLINGS)[number];

/** How the answer is written, as the plan half says it. */
export interface AnswerWrite {
  /** The answer's text before its first row and after its last. */
  readonly head: string;
  readonly tail: string;
  /** A row's text around its cells, and what stands between two rows and between two cells. */
  readonly rowOpen: string;
  readonly rowClose: string;
  readonly rowSeparator: string;
  readonly cellSeparator: string;
  /** The answer's columns in its order: the plan's column each reads, and its cells' spelling by name. */
  readonly cells: readonly { readonly column: string; readonly spelling: string }[];
}

/** A cell's text by its spelling, or undefined where the rule does not read the cell. */
type Rule = (v: Exclude<Scalar, null>) => string | undefined;

/** Java's Double.toString over JavaScript's shortest digits: a point and a digit always, computerized scientific
 *  notation below 1e-3 and from 1e7; a NaN or an infinity is the answer's null. Where the shortest text has ONE digit
 *  Java writes the two nearest the value, which is not always that digit and a zero (the least double is 4.9E-324,
 *  where JavaScript's shortest is 5e-324): toExponential(1) is those two, rounded from the exact value. */
function javaDouble(d: number): string {
  if (!Number.isFinite(d)) return 'null';
  if (d === 0) return Object.is(d, -0) ? '-0.0' : '0.0';
  const a = Math.abs(d);
  if (a >= 1e-3 && a < 1e7) {
    const s = String(d);
    return s.includes('.') ? s : `${s}.0`;
  }
  const shortest = d.toExponential();
  const [m, e] = (shortest.includes('.') ? shortest : d.toExponential(1)).split('e') as [string, string];
  return `${m}E${e.startsWith('+') ? e.slice(1) : e}`;
}

/** A four-byte float's own shortest digits, as a double (Java's Float.toString read back). */
function float4(d: number): number {
  if (!Number.isFinite(d)) return d;
  const f = Math.fround(d);
  for (let p = 1; p <= 9; p++) {
    const x = Number(f.toPrecision(p));
    if (Math.fround(x) === f) return x;
  }
  return f;
}

const PLAIN_DECIMAL = /^-?\d+(\.\d+)?$/;
const DATE = /^(-?\d+)-(\d\d)-(\d\d)(?:[T ](\d\d)(?::(\d\d)(?::(\d\d)(?:\.(\d+))?)?)?)?$/;
// a text JSON.stringify would write otherwise than Java's writer: a surrogate with no pair
const LONE_SURROGATE = /[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/;

function day(m: RegExpExecArray): string {
  return `${Number(m[1])}-${m[2]}-${m[3]}`;
}

const RULES: { readonly [K in Spelling]: Rule } = {
  INTEGER: (v) => (typeof v === 'bigint' ? v.toString() : typeof v === 'number' && Number.isSafeInteger(v) ? String(v) : undefined),
  FLOAT: (v) => (typeof v === 'number' ? javaDouble(v) : undefined),
  FLOAT4: (v) => (typeof v === 'number' ? javaDouble(float4(v)) : undefined),
  DECIMAL_AS_FLOAT: (v) => (typeof v === 'string' && PLAIN_DECIMAL.test(v) ? javaDouble(Number(v)) : undefined),
  DECIMAL: (v) => (typeof v === 'string' && PLAIN_DECIMAL.test(v) ? v : undefined),
  BOOLEAN: (v) => (typeof v === 'boolean' ? String(v) : undefined),
  TEXT: (v) => (typeof v === 'string' && !LONE_SURROGATE.test(v) ? JSON.stringify(v) : undefined),
  DAY: (v) => {
    const m = typeof v === 'string' ? DATE.exec(v.trim()) : null;
    return m ? `"${day(m)}"` : undefined;
  },
  DATETIME: (v) => {
    const m = typeof v === 'string' ? DATE.exec(v.trim()) : null;
    if (!m) return undefined;
    if (m[4] === undefined) return `"${day(m)}"`;
    const nine = `${m[7] ?? ''}000000000`.slice(0, 9);
    return `"${day(m)}T${m[4]}:${m[5] ?? '00'}:${m[6] ?? '00'}.${nine}+0000"`;
  },
};

/**
 * The answer's text for `raw`, the rows the host's database answered the plan's statement with, written as `write`
 * says -- or null where some column is not the runner's to spell (a spelling with no rule here, a cell its rule does
 * not read): the caller hands the rows to the planner's writer.
 */
export function engineAnswerText(write: AnswerWrite, raw: RawTable): string | null {
  const columns: (readonly Scalar[])[] = [];
  const rules: Rule[] = [];
  for (const cell of write.cells) {
    const rule = (RULES as { readonly [name: string]: Rule | undefined })[cell.spelling];
    const column = raw.columns.find((c) => c.name === cell.column);
    if (rule === undefined || column === undefined) return null;
    rules.push(rule);
    columns.push(column.values);
  }
  const rows: string[] = new Array<string>(raw.rowCount);
  for (let r = 0; r < raw.rowCount; r++) {
    let row = write.rowOpen;
    for (let i = 0; i < rules.length; i++) {
      const v = columns[i]![r] ?? null;
      const text = v === null ? 'null' : rules[i]!(v);
      if (text === undefined) return null;
      row += i === 0 ? text : write.cellSeparator + text;
    }
    rows[r] = row + write.rowClose;
  }
  return write.head + rows.join(write.rowSeparator) + write.tail;
}
