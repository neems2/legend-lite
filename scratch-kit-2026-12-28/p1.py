import pathlib, sys
p = pathlib.Path('/home/user/legend-lite/docs/records/mapping-compile-2026-12-25/PLAN.md'); s = p.read_text()
def r(a, b):
    global s
    if s.count(a) != 1: sys.exit((s.count(a), a[:90]))
    s = s.replace(a, b)
def cut(a, b, new):
    global s
    if s.count(a) != 1 or s.count(b) != 1: sys.exit((a[:60], s.count(a), b[:60], s.count(b)))
    i, j = s.index(a), s.index(b); s = s[:i] + new + s[j:]
cut('**Counts: 15 done', '**Part 1: 14 of its 17', '''**Counts: 16 done, 4 in progress, 9 not started, 1 waiting on the user, 6 parked** (and 4.6, which comes at the end).
Nothing of it is on `main` yet: it is four draft pull requests, each on top of the one before (601, 628, 633, 662).
Their CI is green. The first three were reviewed on 2026-12-26: 633 passed, 601 and 628 each have faults, which are
being fixed.

''')
r('''(step 6: the first half is `69af868b`, the second is being
   written). Then''', '''(step 6: `69af868b`, `8e827216`; two
   parts are left). Then''')
cut('**Timing owed:**', '## How this plan is kept', '''**Timing:** everything built so far is timed against `main` on the JVM, and nothing is slower (the last two rows of the
numbers table). Chromium is owed for what came after item 1.13.

''')
r('''(`69af868b`). Left: the set each routed line goes to, found once at load with its table, which takes the last two; then the places that still work a table out from a set's columns |''',
  '''(`69af868b`); the set each routed line goes to, with its table, is found once at load and kept with the line (`8e827216`), which took the last two, and `inferMainTableQuiet` is deleted. Left: the writing of a set still works a table out from its columns for a few readers (part C), and a cross-store's and a model join's ends are found where their function is written (part D); `HANDOVER.md` has both |''')
r('''| not started; see the findings below |''', '''| not started; how it is to be built is in `HANDOVER.md` |''')
cut('**What step 7 needs (2026-12-26).**', '**A finding for steps 6 and 7', '''**What step 7 needs (2026-12-26, corrected the same day).** The implied sets decide which lines are read, and the sets
are resolved after them, so a set's resolution cannot feed the step. What can is the check of the lines' names, which
already finds each line's property and its class: it moves before the implied step, which then goes over the lines the
check kept as going to a named set. The first writing of this finding split the resolution of a set in two; that was
larger and gained nothing over this. What the implied step costs is measured under the numbers below.

''')
r('''does not have it (146 and one''' if False else '''mapping has) | **your word** (asked, not answered) |''', '''mapping has) | **done** `3100dacf`, on the user's word (2026-12-26: "Yes on scoreboard count") |''')
r('''the independent review, a merge of `main`, landed | waits on 4.1 |''', '''the independent review, a merge of `main`, landed | **in progress**: `main` merged, CI green (`3100dacf`); the review found two faults, being fixed |''')
r('''then after 601 lands a merge of `main` and a review of its whole diff | waits on 4.1. Corrected''', '''then after 601 lands a merge of `main` and a review of its whole diff | **in progress**: CI green (`b78d61d3`); the review of its own commits found one fault and two smaller points, being fixed; then it waits on 601. Corrected''')
at = "\nItem 1.10's reading:"
r(at, '''| `main` (`b9cdb686`) against pull request 633's head (`ec59f02b`: items 1.1 to 1.14, part of 1.15), the two builds in one process, one run of each in turn (`scripts/Paired.java`), 70 pairs, 100 at the second door | 116.8 against 112.4 ms; of a pair -3.6%, the head faster in 62 of 70 | 136.9 against 136.6 ms; -0.6%, 59 of 100 | 255.5 against 206.2 ms; -19.5%, 69 of 70 | 236.5 against 223.0 ms; -5.5%, 62 of 70 | not run | not run |
| The same `main` against item 1.15 as far as the routes' target sets (`8e827216` and the commit after it) | 117.7 against 114.1 ms; -3.2%, 56 of 70 | 137.8 against 137.7 ms; 0.0%, 50 of 100 | 257.2 against 204.1 ms; -20.5%, 70 of 70 | 235.9 against 219.7 ms; -7.1%, 68 of 70 | not run | not run |

The last two rows' control, `main` against itself at legend-engine's door on the projects model: 137.5 against 137.3
ms, 0.0%, the second faster in 50 of 100. Three rounds of separate processes in the same hour, in both orders, agree
with them and are noisier: one build's medians there differ by up to 9% from round to round.
''' + at)
# the table's rows may not be parted by a blank line
i = s.index('| `main` (`b9cdb686`) against pull request 633'); assert s[i-2:i] == '\n\n' or s[i-2:i] != '\n\n'
s = s[:i].rstrip('\n') + '\n' + s[i:]
p.write_text(s); print('plan ok')
