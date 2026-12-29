// Work asked for faster than it finishes -- a compile of the model, asked for at each pause in typing: one run at a
// time, and whatever was asked while it ran is one more run when it ends, of what stands then.

/**
 * `work`, never two runs of it at once. Asked while a run is under way, it runs once more when that run ends, however
 * often it was asked. Every ask's promise settles when the work has caught up with it.
 */
export function oneAtATime(work: () => Promise<void>): () => Promise<void> {
  let running: Promise<void> | undefined;
  let again = false;
  return () => {
    if (running) {
      again = true;
      return running;
    }
    running = (async () => {
      try {
        do {
          again = false;
          await work();
        } while (again);
      } finally {
        running = undefined;
      }
    })();
    return running;
  };
}
