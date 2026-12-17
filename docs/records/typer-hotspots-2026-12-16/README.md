# The typer's hotspots: the measurements (2026-12-16)

The measurements behind `docs/designs/2026-12-16-typer-hotspots.md`. They were taken on `main` at `381bd615`, which
includes PR #322's reader.

## Method

This record leans on the normalizer program's record, `../normalizer-on-demand-2026-12-16/`, for its model, its
`NormBench.java`, `routes.mjs` and its scratch targets. That record lands with PR #323; until then it is on that PR's
branch, `claude/normalizer-on-demand`.

- **The model:** the benchmark model of `../normalizer-on-demand-2026-12-16/` (3,158,582 bytes, SHA-1
  `6bcb0b9a93658cac240c848c3e23b8ff5451b42d`) and its PMCD.
- **The scratch targets:** the normalizer record's README gives them. This record adds one target:

  ```
  legend_java_binary(name = "scratch_typerbench_jvm", main_class = "normbench.TyperBench",
                     jvm_flags = ["-Xmx6g"], runtime_deps = [":scratch_normbench"])
  ```

  - [scripts/TyperBench.java](scripts/TyperBench.java) goes beside `NormBench.java`. Its modes:
    - `kinds`: each kind, with its node count;
    - `worst`: each function's fastest time;
    - `prof`: JFR over the typing alone;
    - `query`: query typing;
    - `tables`;
    - `errors`;
    - `routes`: each of the five routes' answers, written whole to a file.
  - [scripts/WasmBench.java](scripts/WasmBench.java) is the normalizer record's module, with a `typer` export added. It
    times the model's tables, then the remaining bodies, then the queries.
  - The scratch targets are never committed.
- **The queries:** [queries.txt](queries.txt), six Studio shapes over `core_party`. They are each typed on a fresh
  model.
- **JFR, read with:** [JfrIn](scripts/JfrIn.java), [JfrSelf](scripts/JfrSelf.java),
  [JfrCallers](scripts/JfrCallers.java) and [JfrExc](scripts/JfrExc.java). `JfrExc` reads the exceptions thrown;
  it needs `EXC=1` set on `TyperBench prof`.
- **Node's profiler:** [typerprof.mjs](scripts/typerprof.mjs), on a module with TeaVM's names kept
  (`tools/teavm/TeaVmCompile.java`'s `setObfuscated(false)`, never committed). The profile is read with
  [cpuself.mjs](scripts/cpuself.mjs) and [cpucallers.mjs](scripts/cpucallers.mjs).
- **Paired runs:** [tpaired.mjs](scripts/tpaired.mjs) loads two module builds in one Node process and alternates them.
- **Variance:** runs vary by 20 to 40%. Compare medians, ratios and the fastest runs.

## The routes in wasm (`routes.mjs`, median of 8)

| Route | ms |
|---|---|
| compile (PMCD) | 1,259 |
| `lambdaReturnType` (`\|1`) | 488 |
| `lambdaRelationType` | 453 |

## The body checks by kind

Each function is checked alone, over a fresh model each round. The JVM numbers are the median of the warm half of 20
rounds. The wasm numbers are from 10 rounds, in lite's edition. The model's tables are paid inside the first derived
property.

| Kind | Functions | Nodes | JVM | µs a node | wasm |
|---|---|---|---|---|---|
| `$class$` | 893 | 51,046 | 136 ms | 2.7 | 538 ms |
| `$assoc$` | 455 | 8,950 | 15 ms | 1.6 | 53 ms |
| `$prop$` (146 refused) | 1,211 | 7,524 | 22 ms | 2.9 | 92 ms |
| `$constraint$` | 348 | 1,838 | 4.4 ms | 2.4 | 17.5 ms |
| `$view$` | 50 | 3,342 | 4.5 ms | 1.3 | 12.5 ms |
| the user's functions | 44 | 247 | 0.5 ms | 2.1 | 3.1 ms |

**The fastest run of each function** (`worst`) on the JVM, as a line fit against nodes:

| Kind | Fixed cost | Per node | Median |
|---|---|---|---|
| derived properties | 5.7 µs | 1.0 µs | 10 µs at 6 nodes |
| constraints | 2.9 µs | 1.9 µs | — |
| views | 27 µs | 1.5 µs | — |

The one outlier: the first function typed, at 8.8 ms, which builds the model's tables.

**wasm, the `typer` export, median of 10:**
- the model's tables: 15.2 ms (the catalog's alone: 4.8 ms);
- the remaining bodies: 133 ms.

## The tables (`tables`, JVM, median of 40)

| What is built | ms |
|---|---|
| `DeclarationTable.of` over the catalog (1,026) | 0.61 |
| `ImplementationTable.build` over that | 0.88 |
| both, over the catalog and the model, at a model's first typed call | 6.42 |

`SignatureMangle.mangle`, inside `FunctionId.of`, is most of `DeclarationTable.of`.

## Queries (`query`, JVM, median of the warm half of 30)

A query that is the first to make a generic call on a model pays the tables:

| Query | Typed first | Typed after the tables |
|---|---|---|
| `EntityIdentifier` filter, navigation, project, sort, limit | 9.2 ms | 1.3 ms |
| `LegalEntity` filter, derived property, project | 9.9 ms | 0.6 ms |
| project, groupBy, sort | — | 0.7 ms |
| graphFetch with serialize | — | 0.3 ms |

In wasm, the typing after the tables costs 0.1-1.6 ms, and the first query with a call costs 15.1 ms.

## Where the body typing goes

**The JVM:** JFR over the typing alone of the kinds that stay (40 rounds). Shares are of all samples.
- The model's tables (`PureModelContext.implementations`): 21.6%. Of that, `DeclarationTable.of` is 10.6%,
  `FunctionId.of` 7.4% and `ImplementationTable.build` 9.8%.
- `GroupByChecker` (the views): 13.1%.
- `findProperty`: 8.7%.
- `resolveOverload`: 7.2%.
- `findClass`, with `ClassCompiler.compile`: 6.8%.
- The rest is under 3% a method.

**wasm, Node's profiler:** 8 rounds, with `SpecCompiler.compile` as the root (901 ms).
- `TypeInferenceException.<init>`: 268 ms, 33 ms a round. All of it is `Throwable.fillInStackTrace`, through
  `takeStackTrace` in JavaScript.
- `findProperty`: 15%, with `ClassCompiler.compile` 10.6%.
- `compared` / `doorsOwn`: 6.5%.
- `TdsDesugars.tdsSchemaDesugars`: 3.6%.
- `functionCandidates`: 3.5%.
- `TableReferenceChecker`: 3.4%.
- The garbage collector: 16.4% of all samples.

**The exceptions** (`JfrExc`, 10 rounds): 2,920 thrown, 292 a round. Half are thrown at `Overloads.checkGenericTyped`
(the unknown `orElse`), and half at `SpecCompiler.compile`, which wraps each in its frame. No exception is thrown on a
path that succeeds.

**The association functions** (`prof assoc`, the in-place check's nearest shape), JVM:
- `TableReferenceChecker`: 18.4%. Each reference builds its row type: `StoreCompiler.tableSchema` builds a
  `RelationType`, and `TypedTableReference` copies a `LinkedHashMap`.
- The join condition's own typing (`$s.A->equal($t.B)`): about 5%, about 4-5 µs each.

## The scratch experiment

**Compile errors without a stack trace.** `LegendCompileException.fillInStackTrace()` returned `this`; it was reverted
afterwards. Two module builds, paired in one process (`tpaired.mjs`), 8 pairs:

| | `main` | no stack |
|---|---|---|
| the remaining bodies, wasm | 135.0 ms (min 115.9) | 99.3 ms (min 92.9); faster in 7 of 8 |
| the model's tables, wasm | 17.0 ms | 15.3 ms; 4 of 8 (unchanged) |

## The errors (`errors`, engine edition)

All 146 failures are one shape: "in function '…$prop$…': unknown function 'orElse' — no function of this name in the
native or user catalog (unported platform function, or a misspelling)".

The record dump comes from `NewChecker`. Its message "property 'p' of 'C': … (value: " is followed by
`String.valueOf(key.value())`.

## Numbers derived from the measurements (estimates)

The design states these. Each is worked out from the measurements above; none was timed on its own.

| Number | How it is derived |
|---|---|
| a stack costs 0.5% of the typing on the JVM | JFR over the staying kinds: `TypeInferenceException.<init>` 0.5% inclusive (measured) |
| about 7.5 µs a table reference on the JVM | 18.4% of the association functions' typing (JFR; median 37 ms) over their 910 references |
| 1,114 joins, 225 filters, 734 tables | the normalizer record's census of the benchmark model |
| about 2,450 references in the step-2 checks | 2 × 1,114 joins + 225 filters |
| the step-2 saving of PR 2: 5-7 ms on the JVM, 75-110 ms in wasm | the JVM: PR 2's JFR measurement below (about 5 ms over about 1,850 references), scaled to 2,450. wasm: PR 2's compile route below, 1.066-1.096 times faster, about 60-85 ms over the about 2,000 table references it types (#328's second audit counted 1,998), 30-45 µs a reference, scaled to 2,450. (The page first said 18 ms and 70 ms, the whole checker's cost on the JVM scaled by 4, then 20-25 ms in wasm, the JVM's saving scaled by 4: the facts cost far more in wasm than that ratio) |
| four to five lookups by id on each native call | read from `Typer.doorsOwn`: `PureOnlyTexts.admit`, `PlanHandles.admit`, `Comparisons.readByADoor`, then `EditionRules.comparisonFunction` or `calledFunction`, and `typedFunction` |
| about 148 ms falls to about 100 ms | 148 ms less the stacks' 33 ms (measured: 135 to 99 ms) and most of the tables' 15 ms |

## After the design: PRs 1 and 2 measured (2026-12-17, `main` at `6ccc65aa`)

**The model's declaration table** (`tables`, with the id count printed): 4,442 ids, of which the catalog's are 1,026
and the model's 3,416.

**PR 2, a table's facts read once** (#328, `0b50bd03`). JFR over typing the class, association and view functions (40
rounds each, about 1,850 table references):

| | `main` | PR 2 |
|---|---|---|
| typing, median of 40 | 118.5 ms | 115.0 ms |
| `TableReferenceChecker`, share of the typing | 16.3% | 11.8% |
| of which the facts' reads (once per table) | — | 3.4% |

Wall time alone (alternating processes, 3 each) does not separate them: the typing of the association functions alone
ran 26-47 ms on both.

**PR 1, the errors** (#329). wasm, the `typer` export, two module builds paired in one Node process (`tpaired.mjs`,
8 pairs, run twice):

| | `main` | PR 1 |
|---|---|---|
| the bodies the compile route keeps | 93.1 / 97.1 ms | 82.6 / 80.5 ms (faster in 7 and 8 of 8) |
| the model's tables | 11.9 / 13.8 ms | 13.9 / 13.1 ms (unchanged) |

**wasm, the typer export's queries** (median of the warm half of 10; the queries of [queries.txt](queries.txt), the
third the first to make a call on its model): 0.1, 0.5, 15.1, 1.1, 0.5 and 1.0 ms.

**The routes' answers, byte for byte** (`main`, PR 2 and PR 1; the JVM by `TyperBench routes`, wasm by
[dumproutes.mjs](scripts/dumproutes.mjs) over `//wasm:engine_planner_dir`, each answer written whole and compared with
`cmp`): PR 2 answers
all five routes the same on both. PR 1 answers `jsonToGrammar`, `lambdaReturnType` and `lambdaRelationType` the same,
and the two compile routes with the one error's new words:
`in function 'client_portal::CpoDocumentView$prop$wasEngaged': unknown function 'orElse' ...` becomes
`in derived property 'wasEngaged' of client_portal::CpoDocumentView: unknown function 'orElse' ...`.

**The routes' timings.** wasm, `paired.mjs` against `main`, 8 pairs (ratio of `main`'s time to the PR's):

| Route | PR 2 | PR 1 |
|---|---|---|
| compile (PMCD) | 1.096 (7 of 8) | 1.028 (5 of 8) |
| compile text | 1.042 (6 of 8) | 1.030 (5 of 8) |
| `jsonToGrammar` | 1.006 | 0.992 (14 pairs) |
| `lambdaReturnType` | 1.022 | 1.010 (14 pairs) |
| `lambdaRelationType` | 1.014 | 0.990 (14 pairs) |

(PR 1's three lambda and grammar routes first read 0.96, 0.99 and 0.93 over 8 pairs; 14 pairs put them at 0.99-1.01.)
The JVM, `NormBench route`, one process each, alternating A B B A, 40 runs, warm medians: compile `main` 210-253 ms,
PR 2 227-228 ms, PR 1 225-242 ms; `lambdaRelationType` `main` 113-130 ms, PR 2 123-125 ms, PR 1 120-127 ms: no
difference past the noise.
