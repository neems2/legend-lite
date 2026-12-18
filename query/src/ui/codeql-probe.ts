// TEMPORARY PROBE, reverted in the next commit and never landed: which shapes of an element builder's
// append CodeQL's two XSS queries flag (the alerts at dom.ts's append, PR 335). Each shape has its own
// sink line, fed by the same two sources.

type Child = Node | string | number | false | null | undefined | readonly Child[];
const isChildren = (c: Child): c is readonly Child[] => Array.isArray(c);

/** V0, the control: dom.ts's shape as main has it. */
function v0(el: Node, children: readonly Child[]): void {
  for (const c of children) {
    if (c === null || c === undefined || c === false) continue;
    if (isChildren(c)) v0(el, c);
    else el.appendChild(typeof c === 'string' || typeof c === 'number' ? document.createTextNode(String(c)) : c as Node);
  }
}

/** V1: text alone, through createTextNode. */
function v1(el: Node, children: readonly Child[]): void {
  for (const c of children) {
    if (typeof c === 'string') el.appendChild(document.createTextNode(c));
  }
}

/** V2: nodes alone, in the else of the typeof tests. */
function v2(el: Node, children: readonly Child[]): void {
  for (const c of children) {
    if (c === null || c === undefined || c === false || isChildren(c)) continue;
    if (typeof c === 'string') continue;
    else if (typeof c === 'number') continue;
    else el.appendChild(c);
  }
}

/** V3: nodes alone, under an instanceof test. */
function v3(el: Node, children: readonly Child[]): void {
  for (const c of children) {
    if (c instanceof Node) el.appendChild(c);
  }
}

/** V4: ParentNode.append, which takes text as text. */
function v4(el: ParentNode, children: readonly Child[]): void {
  for (const c of children) {
    if (c === null || c === undefined || c === false || isChildren(c)) continue;
    el.append(typeof c === 'number' ? String(c) : c);
  }
}

/** V5: text alone, set as a Text node's data. */
function v5(el: Node, children: readonly Child[]): void {
  for (const c of children) {
    if (typeof c !== 'string') continue;
    const text = document.createTextNode('');
    text.data = c;
    el.appendChild(text);
  }
}

/** V6: text alone, as textContent of a span. */
function v6(el: Node, children: readonly Child[]): void {
  for (const c of children) {
    if (typeof c !== 'string') continue;
    const span = document.createElement('span');
    span.textContent = c;
    el.appendChild(span);
  }
}

export function probe(el: HTMLElement): void {
  const hash = decodeURIComponent(location.hash);
  let caught = '';
  try {
    if (hash.length > 3) throw new Error('bad ' + hash);
    JSON.parse(hash);
  } catch (e) {
    caught = e instanceof Error ? e.message : String(e);
  }
  const children: Child[] = [hash, caught, [hash, caught]];
  v0(el, children);
  v1(el, children);
  v2(el, children);
  v3(el, children);
  v4(el, children);
  v5(el, children);
  v6(el, children);
}
