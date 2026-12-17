# The typer: less fixed cost per request, and errors that name what was written (2026-12-16)

**Signed off:** the user, 2026-12-17: "Teach me all of the fixes we want to make clearly in plain English with some
detail. Then hopefully we do the two non overlapping" (the two: the errors, approach 1 and 2, and a table's row type,
approach 4; the tables and the trims come after #323, as below).

## The problem

The typer is phase G (`compiler/spec`). Measured on `main` at `381bd615`, with PR #322's reader, in a 4-core cloud
container. The model is the benchmark model of `docs/records/normalizer-on-demand-2026-12-16/`. Every number, the
method and the scripts are in `docs/records/typer-hotspots-2026-12-16/`.

Today, in wasm, the routes take: compile 1,259 ms, `lambdaReturnType` 488 ms, `lambdaRelationType` 453 ms. These
numbers leave out the class and association mapping functions. The normalizer program (PR #323) removes them from the
compile route. What the typer keeps:

| Kind | Functions | Nodes | JVM | wasm |
|---|---|---|---|---|
| derived properties (`$prop$`; 146 refused) | 1,211 | 7,524 | 22 ms | 92 ms |
| constraints | 348 | 1,838 | 4.4 ms | 17.5 ms |
| views | 50 | 3,342 | 4.5 ms | 12.5 ms |
| the user's functions | 44 | 247 | 0.5 ms | 3.1 ms |
| a Studio query, after the model's first typed call | 1 | — | 0.2 to 1.3 ms | 0.1 to 1.6 ms |

In wasm, the compile route spends about 148 ms on these bodies:
- 15 ms building a model's function tables;
- 133 ms typing the bodies.

Where that time goes:

1. **A Java stack trace for every type error: 33 ms in wasm.**
   - Each `TypeInferenceException` captures a stack trace. TeaVM takes one by calling into JavaScript, at about 0.1 ms
     each.
   - The model has 146 failing derived properties, all failing on `orElse`. Each failure throws twice: the error, then
     its frame.
   - A scratch build that captures no stack for compile errors cut the body typing from 135 to 99 ms (the median of 8
     pairs; faster in 7 of 8).
   - On the JVM a stack costs 0.5% of the typing.
2. **The function tables, rebuilt for every model: 6.4 ms on the JVM, 15 ms in wasm.**
   - `DeclarationTable` and `ImplementationTable` are built at a model's first typed call. They cover the catalog (1,026
     declarations) and every function in the model (about 3,500 today).
   - Most of the cost is mangling each function's signature into its id.
   - The catalog's share, 1.5 ms on the JVM and 4.8 ms in wasm, is the same on every request.
     `PlatformRegistrations.catalogTable()` already builds that share once.
   - **On the lambda routes this is most of the typer's cost.** The first Studio query with a function call pays
     7-9 ms on the JVM. The query itself costs 0.3-1.3 ms. `|1`, the benchmark's lambda, calls no function, so it
     never builds the tables.
3. **A table's row type, rebuilt at every `tableReference`: about 7.5 µs each on the JVM.**
   - This is 18% of the cost of typing the association functions.
   - The normalizer's step 2 types each of the 1,114 joins over its two tables, and each of the 225 filters over its
     table: about 2,450 row types for 734 tables.
   - Built at each reference, that is about 18 ms on the JVM and, by the usual ratio, about 70 ms in wasm.
4. **The rest is spread thin: 1-2 µs a node on the JVM, about four times that in wasm.** It goes to the generic call
   path:
   - ranking overloads (`InferenceKernel.match` allocates a map per candidate);
   - looking up properties;
   - probing the special forms before dispatch;
   - the edition's lookups on each native call (`doorsOwn`: four to five lookups by id).

   No piece is over 7%. Garbage collection is 16% of the wasm samples. A class compiled on demand (`ClassCompiler`,
   10% in wasm) is phase F's work, paid once per class, and out of scope here.

**The errors** (what the normalizer program needs, item 1):
- `SpecCompiler.frameOf` names a default, a pre-condition and a post-condition. Every other synthesized body is named
  by its function. Today the compile route answers: "in function 'client_portal::CpoDocumentView$prop$wasEngaged':
  unknown function 'orElse' ...".
- `NewChecker` appends `String.valueOf(value)`, a dump of Java records: "property 'name' of 'p::Person': expected
  String, got Integer (value: AppliedFunction[function=meta::legend::lite::trustOne, ...".

## The rulings it rests on

- `docs/TENETS.md`: the function tables are Knowledge. A model's function's row is that model's fact, and the
  catalog's rows are the process's. Typing a body is Work.
- Invariant 4: no fallbacks. A table row is the one rule's answer, never a default.
- The error record (stage B's BE, 2026-11-21): an error is typed output, its frames are data, and compatibility words
  them.
- The user's words for this program: no second typer and no fallback, and caching only after the parser, the
  normalizer and the typer. Nothing here holds a model between requests.

## The approach

1. **Errors name what the user wrote.**
   - `frameOf` reads the synthesized function's `synthesizedFrom()` (hat, owner, member), which already carries the
     names. It gets new frames: `IN_DERIVED_PROPERTY` (property, class), `IN_CONSTRAINT` (constraint, class) and
     `IN_VIEW` (view, store).
   - The normalizer's in-place check gets its frames the same way, when its step 2 lands: `IN_PROPERTY_MAPPING`
     (mapping, set, property), `IN_JOIN` (store, join) and `IN_FILTER` (store, filter).
   - A value in an error is written as Pure text (`PureComposer`), never as a Java record.
   - A join's shape errors (`JOIN_NO_TABLE`, `JOIN_MANY_TABLES`, `JOIN_UNDIRECTED_SELF`), and a missing table or
     column inside a join, are placed at the join, not at the database's first line. The join keeps its position
     (`PDbJoin`'s source information, which the door drops today). This is the normalizer program's handover of
     2026-12-17 (the user's ruling: it belongs to these frames). It edits `ModelIntegrity`, so it lands after #323.
2. **Compile errors carry no Java stack.**
   - `LegendCompileException` captures no stack trace. A compile error is the user's error, and its record (code,
     values, position, frames) is the whole answer.
   - A bug in the compiler (an `IllegalStateException`, any other exception) keeps its stack, and the chain of causes
     is kept.
3. **The function tables: the catalog's once per process, and a model's own rows from the same rule.**
   - `ImplementationTable.build`'s decision for one id becomes a method of its own.
   - The catalog table is built once, as it is today.
   - A model's table holds the catalog's rows, and gives each model function its row when a call first asks for it.
     The row comes from the same method, over the catalog's indexes (the forms, walls, catalog names and member
     registrations, by FQN).
   - The whole-table build per model is deleted: there is one rule and no second table.
   - The registrations' dangling and conflict reports are checked over the catalog, where the census already reads
     them.
4. **A table's row type, once per table.** `TableReferenceChecker` keeps the row type of each table it has built in the
   typer's memo. The memo is bound to the model, as `SpecCompiler`'s memo is.
5. **The cost per node: two measured trims, kept only if each pays 3% or more, in pairs.**
   - `match` builds the map of relation rows only for a candidate that has a `Relation<T>` parameter.
   - `doorsOwn` makes one lookup per native call: each edition's rows (called function, comparison function, typed
     function, Pure-only texts, plan handles) in one map keyed by id.

   Anything more waits for the profile taken after 1 to 4.

## What moves

| | Today | After |
|---|---|---|
| A model's function tables | built at its first typed call over the catalog and every model function | the catalog's once per process; a model function's row when a call asks for it |
| A table's row type | built at every `tableReference` | once per table per typer |
| A compile error's Java stack | captured at every throw | none; compiler bugs keep theirs |
| An error in a derived property, constraint or view | names the synthesized function | names the property, constraint or view and its owner |
| A value in an error | Java record text | Pure text |

**Answers move only in error text.** The frames and values of the compile errors change. Each test whose expected text
changes comes to you in the PR.

## What it will not do

- Cache anything across requests, or rebuild the typer.
- Change what any body or query types to.
- Touch phase F's work done on demand (`ClassCompiler`) or the files PR #323 owns. Step 3 edits
  `PureModelContext.declarations()` and `implementations()`, so it waits for #323 to land and is rebased on it.

## The proof

- **Answers:**
  - every lane on the draft PR;
  - the five routes' answers, byte for byte, `main` against the branch, on the JVM and in wasm (outside the error texts
    listed in the PR);
  - for step 3, a one-off run over the corpus models and the benchmark model, recorded: every function's row from the
    layered table equals the whole table's, before the whole-table build is deleted.
- **Guards:**
  - no compile error's message contains a synthesized name (`$prop$`, `$constraint$`, `$view$`, `$class$`, `$assoc$`)
    or a record dump (`AppliedFunction[`), over probe models of each kind;
  - a compile error has no stack trace.
- **Timings:** the routes and the typer's kinds, on the JVM (one process each, alternating, with `-Xlog:gc`) and in wasm
  (paired in one Node process). The expected results:
  - on the body typing in wasm, about 148 ms falls to about 95 ms;
  - on the lambda routes, the first typed call's 15 ms of tables in wasm falls to the model's own rows asked for;
  - the step-2 join checks build each table's row type once.

## Tier and landing

Core, so the audit's tier is xhigh. Four PRs:
1. the errors (approach 1 and 2, but the joins' placement), now;
2. a table's row type (approach 4), now;
3. the joins' placement, after #323 lands;
4. the tables and the trims (approach 3 and 5), after #323 lands, measured on its workload.
