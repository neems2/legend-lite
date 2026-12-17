# The typer: less fixed cost per request, and errors that name what was written (2026-12-16)

**Signed off:** the user, 2026-12-17, in part: "Teach me all of the fixes we want to make clearly in plain English
with some detail

Then hopefully we do the two non overlapping". That covers PRs 1 and 2 below: approach 1 (but the mapping frames and
the joins' placement), approach 2 and approach 4. The joins' placement has the user's "Okay" of 2026-12-17, ruled on the
normalizer program's design. Approaches 3 and 5 go to the user before PR 4.

## The problem

The typer is phase G (`compiler/spec`). Measured on `main` at `381bd615`, with PR #322's reader, in a 4-core cloud
container. The model is the benchmark model of `docs/records/normalizer-on-demand-2026-12-16/` (which lands with
#323). The numbers, the method and the scripts are in `docs/records/typer-hotspots-2026-12-16/`; the numbers derived
from them are marked as estimates there.

Today, in wasm, the routes take: compile 1,259 ms, `lambdaReturnType` 488 ms, `lambdaRelationType` 453 ms. These
numbers leave out the class and association mapping functions. The normalizer's step 2 removes them from the compile
route (its step 1, PR #323, still types them all). What the typer keeps:

| Kind | Functions | Nodes | JVM | wasm |
|---|---|---|---|---|
| derived properties (`$prop$`; 146 refused; with the model's tables, built at the first) | 1,211 | 7,524 | 22 ms | 92 ms |
| constraints | 348 | 1,838 | 4.4 ms | 17.5 ms |
| views | 50 | 3,342 | 4.5 ms | 12.5 ms |
| the user's functions | 44 | 247 | 0.5 ms | 3.1 ms |
| a Studio query with a call, after the model's first typed call | 1 | — | 0.3 to 1.3 ms | 0.5 to 1.1 ms |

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
     pairs; faster in 7 of 8). PR 1 itself, against `main` at `6ccc65aa`: 95 to 81 ms (two runs of 8 pairs; faster in 8
     and in 7); `main` had become faster in between.
   - On the JVM a stack costs 0.5% of the typing (JFR's samples, which may miss time spent in the VM).
2. **The function tables, rebuilt for every model: 6.4 ms on the JVM, 15 ms in wasm.**
   - `DeclarationTable` and `ImplementationTable` are built at a model's first typed call. They cover the catalog (1,026
     declarations) and every function in the model (3,416 in the benchmark model today).
   - Most of the cost is mangling each function's signature into its id.
   - The catalog's share, 1.5 ms on the JVM and 4.8 ms in wasm, is the same on every request.
     `PlatformRegistrations.catalogTable()` already builds that share once.
   - **On the lambda routes this is most of the typer's cost.** The first Studio query with a function call pays
     about 8-9 ms on the JVM more than the same query typed after the tables (0.6-1.3 ms). `|1`, the benchmark's lambda, calls no function, so it
     never builds the tables.
3. **A table's facts, read at every `tableReference`.**
   - The checker reads the row type, the quoted columns, the declared store types and the key each time. It is 16% of
     the typing of the class, association and view functions (JFR), about 1,850 references to at most 734 tables.
     Read once per table (PR 2), it is 12%: the measured saving, about 5 ms of about 115 ms on the JVM.
   - The normalizer's step 2 types each of the 1,114 joins over its two tables, and each of the 225 filters over its
     table (counts from #323's record): about 2,450 references for 734 tables. The estimated saving there, scaled from
     PR 2's measurements: 5-7 ms on the JVM and 75-110 ms in wasm, where PR 2 made the compile route 1.07 to 1.10 times
     faster (about 60-85 ms over about 2,000 references). This page first said 18 ms and 70 ms (the whole checker's
     cost on the JVM, scaled by 4), then 20-25 ms in wasm (the JVM's saving scaled by 4): reading a table's facts costs
     far more in wasm than that ratio says.
4. **The rest is spread thin: 1-2 µs a node on the JVM, about four times that in wasm.** It goes to the generic call
   path:
   - ranking overloads (`InferenceKernel.match` allocates a map per candidate);
   - looking up properties;
   - probing the special forms before dispatch;
   - the edition's lookups on each native call (`Typer.doorsOwn`, read: four to five lookups by id).

   The largest shares (JFR, of the typing): `GroupByChecker` 13% (the views), `findProperty` 9% (15% in wasm, two thirds
   of it building classes on demand), `resolveOverload` 7%, `findClass` 7% (building classes on demand); every other method under 3%. Garbage collection is 16% of
   the wasm samples. A class compiled on demand (`ClassCompiler`, 10% in wasm) is phase F's work, paid once per class,
   and out of scope here.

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
     names. It gets a frame for each body the compile route types that is no mapping's: `IN_DERIVED_PROPERTY`
     (property, class), `IN_CONSTRAINT` (constraint, class), `IN_CONSTRAINT_MESSAGE` (constraint, owner), `IN_VIEW`
     (view, store) and `IN_SERVICE_QUERY` (service).
   - Two errors raised while a query is typed still name a lifted function: the inline path (`[inlined via
     a::C$prop$d/1]`) and an argument's error in a qualified property's call (`in call to 'a::C$prop$q', argument
     2`). PR 5 words them from `synthesizedFrom` too.
   - A mapping's functions keep their names until the normalizer's step 2 checks mapping code in place. This program
     adds that code's frames the same way, in PR 5, timed with step 2 (told to the normalizer session, 2026-12-16):
     `IN_PROPERTY_MAPPING` (mapping, set, property), `IN_JOIN` (store, join) and `IN_FILTER` (store, filter).
   - A value in an error is written as Pure text (`PureComposer`), never as a Java record. Where the composer writes no
     text for a node of it (a node upstream's composer writes none for, a literal the code never wrote, or a node it
     has no rule for yet, such as a function type), the value is left out and the user's compile error stands, framed
     by what was written. A gap of the composer is fixed in the composer; it never replaces the user's error (#329's
     second audit: refusing there turned a compile error into an internal one). Put to the user, 2026-12-17. A value in
     a mapping's function is the normalizer's text (`meta::legend::lite::trustOne(...)`) until step 2.
   - A join's shape errors (`JOIN_NO_TABLE`, `JOIN_MANY_TABLES`, `JOIN_UNDIRECTED_SELF`), and a missing table or
     column inside a join, are placed at the join, not at the database's first line. The join keeps its position
     (`PDbJoin`'s source information, which the door drops today). This is the normalizer program's handover of
     2026-12-17 (the user's ruling: it belongs to these frames). It edits `ModelIntegrity`, so it lands after #323.
2. **Compile errors carry no Java stack.**
   - `LegendCompileException` captures no stack trace. A compile error is the user's error, and its record (code,
     values, position, frames) is the whole answer.
   - A bug in the compiler (an `IllegalStateException`, any other exception) keeps its stack, and the chain of causes
     is kept. A refusal of what lite cannot run yet (`NotImplementedException`) is no compile error and keeps its
     stack.
   - `-Dlegend.spec.trace` prints the stack of whoever demanded the failing body, taken where the body's error is
     caught, as the error has none.
3. **The function tables: the catalog's once per process, and a model's own rows from the same rule.** To the user
   before PR 4, with the answers to these:
   - eager or on demand: the tables are Knowledge (`docs/TENETS.md`), so a model's rows are built eagerly over the
     model's own functions alone, unless on demand changes no compile-time guarantee;
   - the model's `DeclarationTable`: its ids, `at(fqn)`, and the merge where a bodied declaration wins over a
     catalog declaration of the same id (today the model's declaration decides that id's row);
   - the model-level `duplicates`, `conflicts` and `memberWalls` (`PickByTableTest` reads `conflicts()`), and what the
     census (`ImplementationTableTest`, over the catalog, upstream's and the platform's own) keeps checking.

   The approach as first written:
   - `ImplementationTable.build`'s decision for one id becomes a method of its own.
   - The catalog table is built once, as it is today.
   - A model's table holds the catalog's rows, and gives each model function its row when a call first asks for it.
     The row comes from the same method, over the catalog's indexes (the forms, walls, catalog names and member
     registrations, by FQN).
   - The whole-table build per model is deleted: there is one rule and no second table.
   - The registrations' dangling and conflict reports are checked over the catalog, where the census already reads
     them.
4. **A table's facts, once per table.** `TableReferenceChecker` reads each table's facts (its row type, quoted columns,
   declared store types, flags and key) once and keeps them in the typer's memo; each reference still gets a node of its
   own. The memo is bound to the model, as `SpecCompiler`'s memo is.
5. **The cost per node: two measured trims, kept only if each pays 3% or more, in pairs.** To the user before PR 4.
   - `match` builds the map of relation rows only for a candidate that has a `Relation<T>` parameter.
   - `doorsOwn` makes one lookup per native call: each edition's rows (called function, comparison function, typed
     function, Pure-only texts, plan handles) in one map keyed by id.

   Anything more waits for the profile taken after 1 to 4.

## What moves

| | Today | After |
|---|---|---|
| A model's function tables | built at its first typed call over the catalog and every model function | the catalog's once per process; the model's own rows over it, eagerly or when a call asks (pending the user's ruling on approach 3) |
| A table's facts | read at every `tableReference` | once per table per typer |
| A compile error's Java stack | captured at every throw | none; compiler bugs keep theirs |
| A body's own error in a derived property, a constraint or its message, a view, a service's query | names the synthesized function | names what was written and its owner (PR 1; a query's inline path and call arguments, PR 5) |
| A value in an error | Java record text | Pure text |

**Answers move only in error text.** The frames and values of the compile errors change. Each test whose expected text
changes comes to you in the PR.

## What it will not do

- Cache anything across requests, or rebuild the typer.
- Change what any body or query types to.
- Touch phase F's work done on demand (`ClassCompiler`) or the files left to PR #323 (`normalizer/`, `ModelBuilder`,
  `PureModelContext`, `ModelIntegrity`, `FunctionCompiler`, `Compiler`, `NormalizedModel`). PR 2 edits `Typer.java`,
  which #323 also edits, in other lines: the two merge cleanly. Approach 3 edits `PureModelContext.declarations()` and
  `implementations()`, so it waits for #323 to land and is rebased on it.

## The proof

- **Answers:**
  - every lane on the draft PR;
  - the five routes' answers, byte for byte, `main` against the branch, on the JVM and in wasm (outside the error texts
    listed in the PR);
  - for approach 3, a one-off run over the corpus models and the benchmark model, recorded: every function's row from
    the layered table equals the whole table's, before the whole-table build is deleted.
- **Guards:**
  - PR 1: no body's compile error contains a synthesized name (`$prop$`, `$constraint$`, `$constraintMsg$`,
    `$view$`, `$query`) or a record dump (`AppliedFunction[`), over a probe model of each kind, and a compile error has
    no stack trace (`ErrorsNameWhatWasWrittenTest`);
  - PR 5 adds `$class$` and `$assoc$`, with their frames, and a query's inline path and call arguments.
- **Timings:** the routes and the typer's kinds, on the JVM (one process each, alternating, with `-Xlog:gc`) and in wasm
  (paired in one Node process). The expected results:
  - on the body typing in wasm, about 148 ms falls to about 100 ms;
  - on the lambda routes, the first typed call's 15 ms of tables in wasm falls by the catalog's share at least, the
    rest pending the user's ruling on approach 3;
  - the step-2 join checks read each table's facts once (measured when step 2 lands).

## Tier and landing

Core: tier 2, its audits at effort up to xhigh. This page lands first (#325): the audit gate reads the design at each
PR's head, so PRs 1 and 2 merge `main` once it has landed. Five PRs:
1. the errors (approach 1 and 2, but the mapping frames and the joins' placement), now;
2. a table's facts (approach 4), now;
3. the joins' placement, after #323 lands;
4. the tables and the trims (approach 3 and 5), after #323 lands and the user rules on them, measured then;
5. the mapping code's frames, with the normalizer's step 2, and a query's inline path and call arguments.
