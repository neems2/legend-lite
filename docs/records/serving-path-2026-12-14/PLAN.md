# The serving path, end to end: the plan of work and its status board (2026-12-14)

**Start here.** The design is `docs/designs/2026-12-14-serving-path-end-to-end.md` (a draft for the user's sign-off;
read it first). The first plan, `docs/records/serving-path-2026-12-11/PLAN.md`, stays the record of what the user said
(its section 3), the research and its numbers (its section 6, with `HOMEWORK.md` and `results/` beside it) and the
decisions ruled (its section 9, D1 to D39); its steps and progress table are replaced by this file. This file holds
four things only: how the work is done, the status board, the phases, and the questions open for the user. History
goes to the log at the end, one line a PR.

## 1. How the work is done

1. **A phase starts only when the one it rests on has landed** and the decisions it needs are ruled (the design's
   order). A working recommendation never passes a gate that is the user's.
2. **"Done" is proven, not built.** A piece is done when each proof the design names for it is shown by a named test or
   measurement passing in CI, an audit has passed on it at the effort it needs, and its row below says so with the
   evidence, changed in the same PR.
3. **Each step: its proof list first,** then the code, then the proof run. A test that would not fail without the
   change does not count.
4. **Read each CI round whole,** group its failures by cause, fix the causes together, push once.
5. **No emulator, no guard appeasement:** a test that needs a seam gets the seam designed (the design's T and L4); a
   failing guard is fixed at its cause or brought to the user.
6. **This file stays short.** A row of the board is a line; a finding goes in the log, never in a row's prose.

## 2. The status board

As of `42690b86fc` (#276's head, CI red), read for what each piece would be once phase 0 takes step 8 out (the content
of `7a53fb6c04`, CI green, plus `main`). "Audit" names the last audit that judged the piece and its verdict.

| # | Piece | Layer | Built | Proof shown | Audit | Open | Debts and departures |
|---|---|---|---|---|---|---|---|
| 1 | Step 0: the routes on core's contract | L1 | `main` (#266) | yes: CI | passed (xhigh) | | |
| 2 | Steps 1 and 2: Jetty behind the wall, the limits | L1, L2 | #276 | CI green | passed at `8bd64d007f` (medium) | | |
| 3 | Step 3: deadline and cancel, both doors, MongoDB | L3 | #276 | CI green | passed at `8bd64d007f` | | a MongoDB command in flight is not cancelled (D33, ruled) |
| 4 | Step 4: cursors | L4 | #276: MariaDB, PostgreSQL, H2 | CI green | passed at `8bd64d007f` | | DuckDB reads a whole answer until phase 4 (D28) |
| 5 | Step 6: a kept DuckDB file, the query timeout, idle close, cap, "busy", memory share and spill | L5, L2 | #276 | CI green at `7a53fb6c04` | none passed: the five after `8bd64d007f` failed; their must-fix fixed but the threads' (V5) | V5, V7 | the threads' budget not built (measured instead: V5) |
| 6 | The pool for server databases | L5 | #276 (`42c85cce33`) | CI green at `7a53fb6c04` | none passed | | |
| 7 | The keep-alive | L1 | #276 (`b14381a6b1`) | CI green at `7a53fb6c04` | none passed | V6 | |
| 8 | Step 7: Arrow's answer says whether it is whole | L6 | #276 (`2b05fbe9e5`) | CI green at `7a53fb6c04` | none passed | | |
| 9 | Step 5 and step 7's JSON half | L6 | PR #259 (the contributor's) | | | waits on #259 (ruled) | |
| 10 | Sight: a line a request, counters | L7 | the line (D5); counters not checked | to show in phase 0 | | | |
| 11 | T: the tests' contract | T | not built | | | its design (phase 2) | |
| 12 | The columnar read | L4 | not built | | | | |
| 13 | DuckDB through its C library | L4 | #276's step 8, to leave it (phase 0) | CI red at `42690b86fc` | failed at `34e784bb9d` (xhigh) | D16, D20 | the tests' JDBC emulator and its patches; DuckDB's library on every JVM the build makes |

## 3. The phases

### Phase 0. Reset and ground truth (no new code)

- **0.1 Step 8 leaves #276** by revert commits, history kept, newest first: `42690b86fc`, `d03cb1c812`,
  `da43f8cb6e`, `159b9351e0`, `9a9e722b92`, `54dcf49111`, `f669d83103`, `2a9d0d19fd`, `138ced1184`, `1f0288f05f`; the
  merges of `main` stay, and so does step 8a's record (`c66116f0a9`). `42690b86fc` names step 8 as built, phase 4's starting point. The uncommitted fixes of #276's last CI
  round (they fix the tests' emulator) are dropped. Proof: `git diff 7a53fb6c04` shows only what `main` changed; CI
  green.
- **0.2 The board checked:** every cell above read against its source (the test, the CI run, the audit's record) and
  corrected here.
- **0.3 Each built piece reviewed against its proof,** rows 2 to 8 and 10 in order: for each, the design's proof
  bullets, the test that shows each, run; what is missing becomes phase 1's list, one log line a piece.
- **0.4 The user's answers** to section 4.

### Phase 1. Correct on today's mechanisms, and landed

- **1.1** What 0.3 found missing, each with its test.
- **1.2** The decisions it needs: V5, V6, V7.
- **1.3** The first plan's text corrected where it says something false, and its header pointing here.
- **1.4** One audit of the phase at xhigh (exec, the server and the build are touched), its findings fixed in one pass,
  the fix's diff audited again.
- **1.5** Landed as the user decides (V3).
- **Done:** rows 2 to 8 and 10 done with their evidence; CI green; the audit passed. Stated, not hidden: DuckDB answers
  are read whole and speed does not move until phases 3 and 4.

### Phase 2. T, the tests' contract (on JDBC)

- **2.1** A one-page design for T, for the user's sign-off: the backend's session, the fixture call, exec's record of a
  run handed in by the test, the JDBC layer's named list, the guard.
- **2.2** The root: a test backend gives a product session (`TestBackend.openSession()` exists today as a default over
  JDBC); `TestSessions`, `SessionSource.Fresh` and `Sessions.Opener` take sessions, not connections.
- **2.3** The helpers moved (`Lean`, `Program`, `PlanCases`, `EdgeProgram`, `PctBackend`, `MinimalCorpus`,
  `LaneFloor`, `ChannelB`), then the sites that remain (`STEP8A_INVENTORY.md`'s 328); the 33 or more that seed fixture
  SQL on the product's connection move to the fixture call.
- **2.4** The 21 sites that test JDBC sorted: transactions as statements (the inventory's items 5 to 7 and 9 to 11),
  recorders on exec's record of the run (2 to 4 and 8), the decoder's and the catalog's own tests kept as the JDBC
  layer's (1 and 12).
- **2.5** The guard: no test outside the named list opens a JDBC connection to a platform database.
- **Done:** every test's answer unchanged (CI green; the PCT and corpus rosters unmoved); the guard on; an audit passed.

### Phase 3. The columnar read, for every database (beside phase 2)

- **3.1** A spike: the batch's shape (columns of primitives and of objects, nulls), its cost on the scorecard; its
  program and numbers in `HOMEWORK.md`.
- **3.2** `Statements` hands on batches; JDBC fills primitive columns a column at a time; the writers read columns
  (Arrow; JSON once #259 has landed).
- **3.3** The row-at-a-time path deleted: no second reader kept.
- **Done:** every answer unchanged; the allocation rows fall and their pins move down; speed reported; an audit passed.

### Phase 4. DuckDB through its C library, beneath L4

- **4.0 The user rules D16** (go or no-go) on phases 2 and 3 landed, `HOMEWORK.md` 25's numbers (a read about five
  times faster than JDBC's; a late failure reported) and the spike's list, **and D20** (a timestamp's unit, and the
  reading of a bulk conversion under tenet 2 of the six).
- **4.1** `//duckdb`, the one binding, the warehouse on it, and one DuckDB version for both (today the warehouse's
  1.5.5.1 and core's 1.5.6.0).
- **4.2** DuckDB's sessions on the binding: a streamed read whose last fetch reports a late failure, cancel by
  interrupt, transactions, loads, kept files; filling phase 3's batches. The test backend for DuckDB opens its sessions
  on the binding: by T, no test changes.
- **4.3** The library shipped beside the server's jar (D18), given only to the targets that reach DuckDB.
- **4.4** The Arrow-backed batch, by D20's ruling.
- **4.5** DuckDB's JDBC driver leaves the product, with a guard.
- **Start from** `42690b86fc` (the binding, DuckDB's sessions and decode, the shipping), without the tests' emulator.
- **Done:** the design's phase 4 proofs; an audit passed.

### Beside the phases: the formats and their endings

JSON, legend-engine's TDS JSON and CSV (D11) streamed, and their answers' endings, after PR #259 lands (ruled: wait
for it), on phase 1's L6.

## 4. Questions for the user, each with a recommendation

- **V1. This design as the serving path's design of record,** the first design's goals and rulings kept. *Recommend
  yes.*
- **V2. Step 8 out of #276** by revert commits (0.1), kept at `42690b86fc` as phase 4's start. *Recommend yes.*
- **V3. How the phases land.** (a) #276 becomes phase 1, handed over whole, and each later phase is its own PR;
  (b) #276 split now into a PR a step; (c) everything stays in #276. *Recommend (a):* phase 1 is one coherent piece and
  already one PR, and each later phase can be reviewed alone; (c) is the 315-file PR that no audit has passed.
- **V4. Phase 1 lands with DuckDB answers read whole** (memory grows with a DuckDB answer) and speed unmoved, until
  phases 3 and 4. *Recommend yes:* it is `main`'s behaviour today.
- **V5. Each DuckDB engine keeps the database's own threads** (`results/28-engine-budget`: a heavy query 1.4 to 3.4
  times faster on 4 threads than on 1; 64 idle engines' extra threads cost 33 MB), amending the first design's "a
  budget of threads". *Recommend yes.*
- **V6. The keep-alive at 75 s and the write stall at 20 s** (built as proposed, not ruled). *Recommend as built.*
- **V7. At most 64 kept in-memory databases at once** (D12's cap, built, its number not ruled). *Recommend as built,
  reported by the counters of row 10 so a real log can move it.*

## 5. Log

- 2026-12-12 to 2026-12-14, #276: steps 1 to 4, 6, 7's Arrow half, the pool, the keep-alive and step 8 built; the
  last audit to pass was at `8bd64d007f`; five failed after it; CI red at `42690b86fc` from step 8's tests.
- 2026-12-14: this plan and the design written; phase 0 waits on V1 and V2.
