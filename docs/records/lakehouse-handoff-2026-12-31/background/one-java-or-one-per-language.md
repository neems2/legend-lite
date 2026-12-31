# One Java code for running plans, or one for each language: facts for the decision

The owner, 29 December 2026: "Finish up everything then we can decide what makes sense to have single vs multiple". So: no design and no change
until the work in `HANDOFF.md` is done. Then bring them the choice. These facts were gathered on 29 December.

**The compiler is one Java code already,** built three ways: for the JVM, for the browser (WebAssembly), and for Python (a native library).

**Running a plan is mostly written three times:**

| What | Java | Python | Browser |
|---|---|---|---|
| Checking a query's parameters | `core/.../exec/PlanParameters.java` | `python/legend_lite/_params.py` | `engine-client/src/plan-runner.ts` |
| The order of a run, its transactions, what is tried again | `core/.../exec/ProgramRunner.java` | `_runs.py` | `plan-runner.ts` |
| Signing in to a catalog, sessions | `duckdb/.../DuckDatabase.java`, `core/.../exec/PlanSessions.java` | `_runs.py`, `_sessions.py` | only on the branch `handoff/iceberg-page`: `engine-client/src/doors/catalogs.ts` |
| The words of an error | `core/.../exec/RaisedErrors.java` | `_raised.py` | `raised.ts` (the list of words is generated once) |

**Shared today:** the check of a CSV file's lines (`Boundary.fileLines`), and the format in which a warehouse answers.

**What is written about it:** `docs/ONE_PLATFORM_PROGRAM_2026_10_12.md`, section 1 item 2, says that logic a server needs too is Java, built three
ways. It was never made a ruling, and says nothing of running plans. `docs/designs/2026-12-25-load-and-refresh-from-anywhere.md` chose a
runner for each language. The owner's own rule for signing in: Java, JavaScript and Python must all do the same.

**A proposal, not put to them as a design:** what decides something is Java; what touches a language's driver, files or values is that
language's. Measure first: what it adds to the browser's download, and how long one step takes. Try it on signing in and on the order of
the steps.
