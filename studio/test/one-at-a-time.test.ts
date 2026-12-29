// The editor compiles at each pause in typing, and a compile of a large model outlasts a pause: the compiles must not
// queue behind one another, and the last text typed must be the last one compiled.

import assert from 'node:assert/strict';
import { describe, it } from 'node:test';

import { oneAtATime } from '../src/ui/one-at-a-time.ts';

/** Work that records each run's start and ends only when the test lets it. */
const held = (): { work: () => Promise<void>; starts: number[]; atOnce: () => number; finish: () => Promise<void> } => {
  const starts: number[] = [];
  const open: (() => void)[] = [];
  let now = 0;
  let most = 0;
  return {
    starts,
    atOnce: () => most,
    work: () => new Promise<void>((resolve) => {
      starts.push(starts.length);
      most = Math.max(most, ++now);
      open.push(() => { now--; resolve(); });
    }),
    finish: async () => {
      open.shift()!();
      // the runner's own continuation, then the next run's start
      await new Promise((r) => setImmediate(r));
    },
  };
};

describe('work asked for faster than it finishes', () => {
  it('runs at once when nothing is running', async () => {
    const h = held();
    const ask = oneAtATime(h.work);
    const done = ask();
    assert.deepEqual(h.starts, [0]);
    await h.finish();
    await done;
    assert.deepEqual(h.starts, [0]);
  });

  it('asked many times while it runs, runs once more, after the run ends', async () => {
    const h = held();
    const ask = oneAtATime(h.work);
    const first = ask();
    const later = [ask(), ask(), ask()];
    assert.deepEqual(h.starts, [0], 'nothing starts beside the run under way');
    let caughtUp = false;
    void Promise.all(later).then(() => { caughtUp = true; });
    await h.finish();
    assert.deepEqual(h.starts, [0, 1], 'one more run for the three asks');
    assert.equal(caughtUp, false, 'an ask is not answered by the run it arrived during');
    await h.finish();
    await Promise.all([first, ...later]);
    assert.deepEqual(h.starts, [0, 1]);
    assert.equal(h.atOnce(), 1);
  });

  it('runs again when asked after it has caught up', async () => {
    const h = held();
    const ask = oneAtATime(h.work);
    const first = ask();
    await h.finish();
    await first;
    const second = ask();
    assert.deepEqual(h.starts, [0, 1]);
    await h.finish();
    await second;
  });

  it('a run that fails rejects its asks and leaves the next ask a fresh run', async () => {
    let runs = 0;
    const ask = oneAtATime(async () => {
      runs++;
      if (runs === 1) throw new Error('the first run fails');
    });
    await assert.rejects(ask(), /the first run fails/);
    await ask();
    assert.equal(runs, 2);
  });
});
