// A DESK THAT STOPPED, SAID ABOVE THE APP: its last figures stay on the screen, where nothing else tells them from live
// ones. For every desk live in the tab, and fetched with it (swaps/local-host.ts, market-sim/local-host.ts).

import { UI_LOCALE } from '../../engine-client/src/locale.ts';

/** A desk, as its runs tell whether it goes on. */
export interface RunningDesk {
  /** Whether any grid on the page follows it. */
  readonly live: { readonly followed: boolean };
  readonly counts: {
    /** How many runs ended, every grid on the screen read again. */
    readonly ended: number;
    /** Why the last did not; null since one that did. */
    readonly lastFailure: string | null;
  };
}

/** How long a desk that is looked at goes with no run ended before it is said to have stopped, in seconds: well past the
 *  longest a run takes on a slow machine. A run that fails is tried again meanwhile, and one that gets no answer never ends. */
const STOPPED = 20;

/** Says that `what` has stopped, above the app, for as long as it has: the whole of it, or a grid that cannot be read
 *  while the others go on. */
export function sayWhenStopped(what: string, desk: RunningDesk): void {
  const box = document.createElement('p');
  box.className = 'warn';
  box.style.margin = '6px';
  box.setAttribute('role', 'alert');
  let ended = desk.counts.ended;
  let at = new Date();
  let waited = 0;
  setInterval(() => {
    if (desk.counts.ended !== ended) {
      ended = desk.counts.ended;
      at = new Date();
      waited = 0;
    }
    // looks are counted, not the time between them: a desk no one looks at rests, and a page put away runs nothing
    const looked = document.visibilityState === 'visible' && desk.live.followed;
    if (looked) waited++;
    if (!looked || waited < STOPPED) {
      box.remove();
      return;
    }
    if (box.isConnected) return;
    const said = document.createElement('strong');
    said.textContent = `${what} has stopped on at least part of this page.`;
    const why = desk.counts.lastFailure?.split('\n', 1)[0];
    box.replaceChildren(said, ` The last full update was at ${at.toLocaleTimeString(UI_LOCALE)}. If this message stays, reload the page.`
      + (why ? ` What went wrong: ${why}` : ''));
    document.body.prepend(box);
  }, 1000);
}
