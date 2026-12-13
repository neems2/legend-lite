# Step 8a's spike branch: core's DuckDB sessions through the C library (2026-12-13)

> **A record** of the serving path's plan (`PLAN.md`, step 8a; D16), run on the user's "3 do the work upfront"
> (2026-12-13), by a forked session in a worktree of its own. The branch (`spike/step8a-duckdb-c`, two commits on
> `2b05fbe9e5`: variant A, the product's sessions through C and the tests' fixtures on the JDBC driver; variant B, the
> fixtures through C too, with a facade bug fixed and a side-by-side test) was local and is never merged or pushed: its
> diff is `../../probes/Step8aCDuck.diff`. The runs' summaries are beside this file (`baseline-run.txt`,
> `variant-a-all.txt`, `variant-a-stats.txt`, `variant-b-all.txt`, `variant-b-rerun.txt`, `scorecard-*.txt`); the full
> logs stayed in the session's scratch folder. The recommendation in section 5 is the spike's, put to the user for D16,
> not ruled.

## 1. What was swapped, and the lines added

- **The swap.** `DuckDbConnector.openPrivate` and the `Keeper`'s two file opens now go through `CDuck`, which opens DuckDB through the C API, called over FFM.
  - The library is the C API that `libduckdb_java.so` inside duckdb_jdbc 1.5.6.0 exports. The spike loads its own copy.
  - File opens go through `duckdb_get_or_create_from_cache`.
  - `CDuck` hands back a `java.sql.Connection`, a reflective facade, so `JdbcStatements`, `JdbcDecode`, the Keeper and transactions run unchanged.
- **What is real underneath the facade:**
  - **Binds:** null, Boolean, int64, double, float, varchar, decimal, date, timestamp, blob, and lists (through `duckdb_create_list_value` and `bind_value`).
  - **Reads:** a SELECT is streamed chunk by chunk, and `duckdb_result_error` is asked after the last chunk. Any other statement is materialized and answers its changed rows.
  - **Setup and loads:** a multi-statement text runs every statement but the last, then prepares the last. Autocommit is emulated with BEGIN, COMMIT and ROLLBACK.
  - **Cancel:** `duckdb_interrupt`.
  - **The decode:** every type the JDBC driver decodes is read from the vectors: the integers signed and unsigned, hugeint, uhugeint, decimal, date, time, timestamps (s, ms, us, ns), timetz, timestamptz, interval, varchar, blob, enum, uuid, list, array, struct and map.
  - **Not decoded:** UNION, BIT, TIME_NS and VARINT. They throw "spike: not decoded <type>".
- **Lines:**
  - `CDuck.java`: 1,826 lines, 1,694 of them code.
  - Wiring: `DuckDbConnector` +2/−2 and `Keeper` +2/−3 in the product; `DuckDbBackend` +4/−2 and `InProcessBackend` +1 in the tests.
  - `CDuckSpikeTest`: 187.
  - Total: 6 files, +2,022/−7.
- **What went through C.**
  - In variant A, over `//core:core_tests`: exec 235 opens and 660 statements; server 79 and 358; integration 1 and 1,488; lowering 2 and 22; planner 1 and 12; root 2 and 7.
  - In variant B: integration 1,770 opens and 22,072 statements; exec 762 and 5,092; planner 295 and 2,819; root 132 and 847; server 81 and 360.
  - Overlaps: 0 in every run. Exec never sent a statement on a connection while a streamed result on it was open.

## 2. Failing classes, in buckets

Over the directive's targets (server, exec and the scorecard), both variants had the same failures:

| Bucket | Class (failing tests) | Variant | Cause |
|---|---|---|---|
| **A fixture on the other engine (the trap)** | `KeptDuckDbFilesTest` (2: `aFileReadIsKeptOpenReadOnlyAfterItsSessionCloses_andLetGoWhenReleased`, `overlappingShortReadsEachAnswer`) | A and B | The test's `held()` opens the file through DriverManager, which is the JDBC driver's own engine. That open is **not refused** while the C engine holds the file. Two engines are on one file, and nothing says so. |
| A type not decoded | none in any suite | | The side-by-side alone found UNION, BIT, TIME_NS and VARINT. |
| A bind missing | none | | |
| A behaviour that differs | `arrow_scorecard_test` (1: the allocation rows) | A and B | The facade boxes every cell and dispatches through a proxy (section 3). |
| A behaviour that differs | `OutputMatrixTest` (1, **fixed** in a447e52eb2) | B | This was a facade bug: TIMESTAMP_NS was re-read in microseconds. |
| Something else: the fixture needs the JDBC driver itself | `WritePlansDuckDbTest`, `StoreWritesExecutionTest`, `StoreWritesDuckDbTest`, `StagedRowsTest` (2), `SqlWritesDuckDbTest`, `CypherDomainWritesTest`, `ClassWritesExecutionTest` (2), `ClassWritesDuckDbTest`: 10 in all | B (integration) | `DuckDbBackend.another` casts to `org.duckdb.DuckDBConnection` for `duplicate()`. In C, that is a second `duckdb_connect` on the same database. |
| Something else: the fixture needs the JDBC driver itself | `ResultLabelsTest` (1) | B (planner) | It calls `DatabaseMetaData.getColumns`, which the facade does not answer. Through C, it becomes a query on `information_schema`. |

The totals over `//core:core_tests`:
- Variant A fails 2 tests, both the trap.
- Variant B fails 13 tests:
  - the trap (2);
  - the fixture needing the driver itself (11);
  - before its fix, the facade bug (1).

Every other test answered the same through C: server 135/135, exec 261/263, integration 1,975/1,985, planner 135/136 and root 134/134, along with the other 18 packages.

The behaviours that differ, found by the side-by-side (`CDuckSpikeTest`; no suite test failed on them):
- **A late failure is seen after rows, not before any.** C read 1,435,648 rows before "failed late at 1500000". The JDBC driver read 0 rows and failed at execute. This changes the answer's shape: a cut with step 7's failed status instead of an error. That is a test's answer moving, so it needs the user's word.
- **The error text changes.** C gives the clean "Binder Error: …" and "Catalog Error: …". The driver prefixes "Invalid Input Error: Attempting to execute an unsuccessful or closed pending query result Error: …".
- **Text renderings differ.** Interval fractions ("04:05:06.500000" against "04:05:06.5"), a struct's getString, a timestamp list's text, and JSON (a String against JsonNode). Of the 71 expressions compared, 60 were the same and 11 differed, the 4 not-decoded types included.

## 3. The scorecard's rows, before and after

| Row | Baseline | Variant A | Variant B | Pin and gate |
|---|---|---|---|---|
| alloc_bytes_per_row | 1397 | **1628** | **1628** | 1398, ≤1537: A and B FAIL |
| alloc_x100_per_answer_byte | 2570 | **2995** | **2995** | 2573, ≤2830: A and B FAIL |
| same_answer | 1 | 1 | 1 | must be 1 |
| capped_heap_passes (10M rows, 256 MB) | true | true | true | true |
| first_byte_x100 | 6 | 6 | 6 | ≤12 |
| speed_x100 | 194 | 154 | 249* | reported |
| concurrent_x100 | 35 | 41 | 38 | reported |
| run_ahead_x100 | 10 | 9 | 9 | ≤27 |
| HTTP, 1M rows (54 MB), median of 5 | 785 ms | 616 ms | 581 ms | |

\* In variant B, the reference raw read moved to C as well, so B's ratio does not compare with the other two.

The allocation regression comes from the facade: an object for every cell and a proxy call for every getter. It is not the C path. The Arrow-to-cells decode of 8b and 8d, with no JDBC facade, is what moves these rows down toward P2's "near 0". End to end, C is about 22–26% faster even through the facade.

## 4. Sizes for 8b to 8f

| Step | What | Lines | Days |
|---|---|---|---|
| 8b | The batch seam, vectors or chunks to the writers, with no per-cell object | 400–800 | 2–4 |
| 8c | The binding out of the spike: the library load and the instance cache, binds, streaming, interrupt | 600–900 | 2–3 |
| 8d | The decode from vectors to cells without a JDBC facade, every type (UNION, BIT, TIME_NS, VARINT too), and the text decisions (interval, struct, JSON) | 1,200–1,800 | 5–8 |
| 8e | Connector and sessions without `java.sql`, error records, and the 12 fixtures: `duplicate()` becomes a second connect, `getColumns` becomes `information_schema`, the held-file check goes through C | 800–1,500 | 4–7 |
| 8f | The native library ships for each platform (the Linux/macOS/Windows lanes), and the second copy is retired | 100–300 | 1–3 |
| **Total** | | **3,100–5,300** | **14–25 (3–5 weeks)** |

## 5. D16: GO, staged, with the trap closed first

**Reasons:**
- Through C, every product test in 23 packages answered the same. Over 2,400 tests ran through it, and roughly 31,000 statements in variant B.
- Every failure is a fixture reaching for the JDBC driver itself, or the trap. The one facade bug is fixed.
- No type was undecoded and no bind was missing in any suite.
- C reports a late failure after rows, which the JDBC driver cannot do because it materializes.
- `duckdb_interrupt` works.
- There were 0 stream overlaps, so one connection per session holds.
- It is about 22–26% faster end to end, even through a reflective facade.

**The downsides:**
- **The trap is real and silent.** Two DuckDB engines in one process each opened the same file, and neither refused. 8c and 8e have to put the fixtures and the product on one library and one instance cache before anything lands. The kept-file tests are the guard.
- **It costs 3–5 weeks.** Allocation gets worse until 8b and 8d replace the per-cell path. A facade must not land: it fails the scorecard's pins.
- **A late DuckDB failure changes shape**, from an error to a cut with a failed status. Error texts lose the driver's prefix, and some text renderings differ. Each is a test's answer moving or a presentation decision, so each goes to the user.
- **lite owns a native binding** and its upgrade path, which the JDBC driver did for us until now: a symbol-versioned library, and FFM on every platform lane.
