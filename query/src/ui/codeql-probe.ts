// TEMPORARY PROBE, reverted in the next commit and never landed: which shapes of an element builder's
// append CodeQL's two XSS queries flag (the alerts at dom.ts's append, PR 335). Each shape has its own
// sink line on an element the page made, fed by the same two sources.

type Child = Node | string | number | false | null | undefined | readonly Child[];

function sources(): Child[] {
  const hash = decodeURIComponent(location.search);
  let caught = '';
  try {
    if (hash.length > 3) throw new Error(hash);
    JSON.parse(hash);
  } catch (e) {
    caught = e instanceof Error ? e.message : String(e);
  }
  return [hash, caught];
}

/** P0, the control: dom.ts's shape as main has it. */
export function p0(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (c === null || c === undefined || c === false || Array.isArray(c)) continue;
    el.appendChild(typeof c === 'string' || typeof c === 'number' ? document.createTextNode(String(c)) : c as Node);
  }
  return el;
}

/** P1: text alone, through createTextNode. */
export function p1(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (typeof c === 'string') el.appendChild(document.createTextNode(c));
  }
  return el;
}

/** P2: nodes alone, in the else of the typeof tests. */
export function p2(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (c === null || c === undefined || c === false || Array.isArray(c)) continue;
    if (typeof c === 'string') continue;
    else if (typeof c === 'number') continue;
    else el.appendChild(c);
  }
  return el;
}

/** P3: nodes alone, under an instanceof test. */
export function p3(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (c instanceof Node) el.appendChild(c);
  }
  return el;
}

/** P4: ParentNode.append, which takes text as text. */
export function p4(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (c === null || c === undefined || c === false || Array.isArray(c)) continue;
    el.append(typeof c === 'number' ? String(c) : c as Node | string);
  }
  return el;
}

/** P5: nodes alone, by insertBefore under the typeof tests. */
export function p5(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (c === null || c === undefined || c === false || Array.isArray(c)) continue;
    if (typeof c !== 'string' && typeof c !== 'number') el.insertBefore(c as Node, null);
  }
  return el;
}

/** P6: text as a span's textContent. */
export function p6(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (typeof c !== 'string') continue;
    const span = document.createElement('span');
    span.textContent = c;
    el.appendChild(span);
  }
  return el;
}

/** P7: nodes alone, by replaceChildren under the typeof tests. */
export function p7(): Node {
  const el = document.createElement('div');
  for (const c of sources()) {
    if (c === null || c === undefined || c === false || Array.isArray(c)) continue;
    if (typeof c !== 'string' && typeof c !== 'number') el.replaceChildren(c as Node);
  }
  return el;
}
