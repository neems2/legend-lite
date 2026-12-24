# Model to model, whole: one rewrite and one graph builder (2026-12-24)

**Signed off:** Not yet signed off.

**In one line:** a query over a class mapped in Pure is rewritten, before anything else reads it, into the same query
over the class it is mapped from. From there it is an ordinary query, planned by the code every other query uses.

## The problem

The design of 2026-12-23 (`2026-12-23-model-to-model-as-source-queries.md`) was proved on a build that ran beside the
old composition, and only for half of model to model. The composition was then deleted before associations and unions
were covered, and the holes were filled with a second graph builder and a route that read a mapped class "as rows".
Neither is the design: with them the branch gave 7 wrong answers with no error among 425 probe queries, and refused 39
that `main` answers. This page carries the same rule through every part, measured on a spike **with the old code and
both stopgaps deleted**: what the rewrite cannot say is a refusal by name, so each part below has the rule's own
answer or says "not solved". Nothing lands before it is signed.

## The rulings it rests on

G1, one road: one rewrite and one graph builder, no second evaluator. The execution tenet: the rewrite computes no
value. The upstream-fidelity tenet: lite follows Pure, and legend-engine's own tests are read for its answers. It
changes no ruling. It changes answers `main` gives today; those are listed and wait for your word.

## The approach: a query over a mapped class, from start to end

```
T.all()->filter(t | $t.name == 'x')->graphFetch(#{T{name, firm{id}}}#)->serialize(…)     the query, T mapped in Pure from S
      │  SourceQueries: T.all() is S.all() kept by the set's ~filter; every property of T read is its line
      ▼
S.all()->filter(s | <name's line> == 'x')->graphFetch(<the tree, each node over S>)       the same query over S
      │  S mapped in Pure too: the rule again.  T a union: once a member, the rows put together
      ▼
a query over a class with a store (tables, a JSON record)
      │  the resolver's one funnel and its one graph builder (GraphEmission), as for any class
      ▼
SQL
```

A node of the tree becomes one of two things. Where its line is one property of the source, it is **the source's own
node under the class's key**, and the builder cannot tell it from a hand-written fetch. Otherwise it is **a node that
holds its line's value**: a value of the row; the row's own object under a key; or the objects a navigation reaches,
which are read by a query of their own. Nothing else builds JSON.

**Three parts, and calls go one way.** `SourceQueries` writes the query and the tree over the source; it asks only
what a mapping says. The resolver reads the rows, and resolves each child that needs a query of its own as it resolves
any query, before the builder runs. `GraphEmission` then emits: it is handed the row, the row's values and the built
children, and asks the resolver nothing. The spike first had the builder call the resolver back; that interface is
deleted, and no measure below moved. (Two classes that call each other is how the first build grew a second builder.)

### Part by part

Probes: 425 queries no test asks, run on `main` (ce1cc607) and on the spike, DuckDB. "as `main` / more / lost".

| Part | Its one rule | Measured | State |
|---|---|---|---|
| A query (filter, project, group, sort, cut, count) | the picture's first step | 78 / 34 / 0 | solved |
| A line of any shape (an `if`, a function, a derived property, a `map` or `filter` over a list) | it is ordinary Pure over `$src` | 33 / 17 / 0 | solved, but: a line that builds an object for another set, a `match`, an enumeration read as a value (9 of legend-engine's tests) |
| A graph fetch | the two kinds of node above | every probe with a fetch | solved, but: a computed child below an embedded or composite-key step is refused |
| An association between two mapped classes | it is an association between their two sources, its condition written over them | 44 / 22 / 0 | solved |
| A chain of mappings | the rule again | 10 / 10 / 0 | solved |
| An object passed on to a class no set maps | written as the source's object | in the rows above | solved |
| Shape and absence | a node is written as its own class declares, one value or a list; a property with no line is empty | 3 of legend-engine's tests more | solved; answers change, below |
| A union | each member answers and the rows are put together; a sort or a cut is over those rows; a navigation to members told apart by a literal reads them as one set (`union-findings.md`) | 11 / 13 / 0; legend-engine's 4 union tests | solved for these. Not: members that may both hold an object, a merge, a list after a cut |
| A checked fetch | the class's constraints are rules on its node, each written over the source as a line is | 9 / 4 / 0 | **partly: the source record is not built** (44 of legend-engine's tests; 37 are right but for it) |
| Dates | the query's date is the source's; a line of `p` is its value at the date asked; a line of `pAllVersions` gives versions, picked by their own dates; an object with no dates is the same at every date | 23 / 25 / 0; legend-engine's 13 dated tests: 5 to 9 | solved. Not: dates held inside a JSON record (4 tests) |
| Nested JSON | an object in a record is a row of its own, reached as a join is (`nested-json-findings.md`) | its own page; the stress tests below | solved there; 22 answers differ from the calculator, listed there |
| Subtypes (`@type`, a subtype's tree, `instanceOf`, `match`) | an object is of the class its `@type` names, where that is the connection's class or a subclass of it | measured on legend-engine, not built (`JSON-OBJECT-TYPES.md`, branch `claude/evidence-json-object-types`); 19 of legend-engine's tests | not solved, not tried here |
| JSON held in a table's column (a `Binding`) | the nested-JSON frame, its row the table's row and key in place of a record and its place | not tried; 124 of legend-engine's 156 semi-structured tests do not pass | not solved: see below |
| One source object making many (`p*`), several lines for one property, a merge | step 4 of the first page | 20 tests | not solved; being tried apart |
| Typed objects in place of JSON text | the tree of nodes names no JSON; only the lowering writes text | not tried | stays open: see below |

**Totals on the spike.** Probes: 220 as `main`, 133 more, 61 refused by both, 9 differ, 2 lost; those 11 are the
"answers that change". Stress corpus: 6,902 of 7,049 right (`main`: 6,514 of 7,035); 374 more right, none lost.
Legend-engine's own Pure tests: model to model 28 to 48 of 231, mapping features 253 to 260, none lost. Its relational
tests in this area: 26 of 30 and 5 of 7, the others on the roster as before; the 12 this lane began with pass. The
core's own tests: 2,391 of 2,393 on each of DuckDB, H2 and SQLite; the two expect a refusal and get an answer (below).

### What is deleted, and what is not

Gone from `main`: `ClassSources.composeModelToModel` and what served it (`substituteSourceReads`, `transformOver`,
`wholeSourceStep`, `handedOn`, `castOver`, `navTarget`, `readsUnmapped`), `CastNav`, `GraphEmission.m2mAssocChild`,
`GraphEmission.datedNonTemporalChild`, `UnionFetch`. Gone from this lane's first build: the second graph builder in
`StoreResolver` (`valuedNode`, `lay`, `hold`, `build`, `NodeFrame`, `resolveObject`) and the rows route
(`pureSource`, `pureRows`, `pureSetSource`, `rowsOf`, `mergedRows`). Nothing of either stays: a mapped class read as
rows throws.

**Not deleted, and the first page said they would be:** the builder's own evaluators for a relational class's derived
property (`derivedLeaf`, `derivedChild`, `chainedDerivedChild`, `navLeafSubquery`, `navAggSubquery`). A derived
property is a line over `$this`, so the node that holds a value can replace them. The spike did not try it: it needs
the whole relational corpus as its judge. Until then a computed leaf is still built two ways inside the one builder.

## Answers that change

Each needs your word before it lands (the dev loop's step 6). All move towards Pure or legend-engine's own tests.

1. **A list property given one value is written as a list** (`"words":["a"]`; `main`: `"a"`), and **a list property
   with no line is `[]`** (`main`: `null`). Legend-engine's tests expect both. 3 probes.
2. **A dated key holds the versions of that date** (`"vs(2020-06-01)":[old]`). `main` writes every version under it.
   3 probes.
3. **`toOne()` of a list in a JSON record is one value, and raises where there are several.** `main` ignores the
   `toOne()` and answers the whole list. 3 probes. No mapping is involved: it can land apart.
4. **A union with a relational member:** `main` leaves that member's object and list empty. 2 probes.
5. **Two tests of `main` expect a refusal and get an answer:** a constraint that reads a property with no line
   (`GraphFetchCheckedIntegrationTest.aConstraintOnAnUnmappedPropertyIsRefused`: the defect is reported, as
   legend-engine does) and a union's object projected (`LineSetRowsTest.aUnionsMembersRouteApart`: the same values
   its graph fetch gives).

## What it will not do: not solved, or not this design's

- **The source record of a checked fetch.** Legend-engine's checked object carries its source: the source's own
  checked object, and under it the record's number and text. 44 of its 231 tests expect one, and 37 of them are
  right in everything else. The rule fits: the source's row is at hand in the rewrite, so it is one more node over
  the same row. Not tried.
- A required property with no line, read by a constraint: the defect is right, its words are lite's relational ones
  ("data not available") where legend-engine names the property.
- The rows of the table marked "not": subtypes; step 4; dates in a JSON record; the lines listed in row 2. For
  subtypes, two answers are yours to rule when they are built: a `@type` that names nothing usable (legend-engine
  reads the connection's class and says nothing, Pure raises) and a `null` one (legend-engine fails, Pure reads the
  connection's class). Keeping both answers, by the code's edition, would be a new read of the edition.
- **JSON in a table's column.** Lite reads an object inside a JSON document two ways today: a runtime's record
  through a frame of its own (the nested-JSON page), a table's column as an embedded property (`BoundDocument`), which
  reads plain values and cannot give a list one row an element. Read from the code, the frame is the one way for
  both: what is missing for a column is the frame's source (the column's value) and key (the row's), and
  legend-engine's own words for it (`extractFromSemiStructured`, `explodeSemiStructured`). It would replace drafts
  #486, #521, #565 and #567, each a piece of this. Not tried: one probe a kind (an object, a list, a list two steps
  down, `exists`, a filter on a leaf) is to be run on the nested-JSON lane before it is called solved.
- Out of this design: XML (12 tests), units of measure (6), a model connection of objects (7). 58 more fail on
  something else: 48 outside model to model (a function lite lacks, a serialize option, a mapping held in a
  variable, a test's own form) and 10 small ones inside it, each listed in the record.

### What typed objects need of the builder

`SourceQueries` and `GraphEmission` decide which objects and values a node has, the class it is written as and its
rules. They name no JSON, and must not start to: the lowering alone chooses JSON text today, typed rows later. Two
things in the tree are spellings of the JSON and would move to the lowering then: a dated key's text
(`vs(2020-06-01)`) and the checked object's `defects` and `value`.

## The proof: guards and cost

The measures are the table and the totals above; the evidence is in
`docs/records/parity-program-2026-12-23/climb/model-to-model-probes/` (the probes, both sides' answers, every count
here) with `union-findings.md` and `nested-json-findings.md` beside it.

- **Ledgers: none that rises only on your word rises.** This lane's first build had raised three; a five-line fix
  from the nested-JSON lane is applied. `SystemEditionReadsLedgerTest` and `OneSeamScoreboardTest` now end one read
  below `main`'s pins, which go down at landing. `IdentityGuardrailTest` is 209 against a pin of 207: both extra name
  comparisons are in the union spike's code and go in its build.
- **Guards the spike trips, each fixed in the build and none by moving a pin:** two methods over 250 lines
  (`GraphEmission.buildGraphNode0`, `StoreResolver.resolveRows`); an empty list written as an array literal in the
  lowering, which must be a node of its own; one unordered set; the union spike's debug switch and one more walk of a
  class's subclasses; a test fixture for the new rule record.
- **SQL size.** One corpus family grows 1.6% (27,275 to 27,717 characters): objects read from a JSON payload are
  listed in the record's order, 38 characters a statement, which is the nested-JSON page's rule and not this one's.
  One SQLite pin grows 18 characters; its cause is not found yet. Against a hand-written twin: not measured on the
  spike.
- **Mostly DuckDB.** The core's tests ran on H2 and SQLite too, with the same two results; the probes, the stress
  corpus and legend-engine's tests ran on DuckDB alone.
- The builder sorts a fetch by its primary key as `main` does. Draft #591 would remove that sort; nothing here depends
  on either answer.

## Tier and landing

Tier 2, DuckDB first, H2 and SQLite green. The spike is not for merging: the build for landing is written from it,
with the probes turned into tests, one pull request a step in the order of decision 1.

## For your decision

1. **Sign off the rewrite and the one builder as above**, to be built for landing in this order: the query and the
   graph fetch with associations, chains, passed-on objects, shape and dates; then unions; then nested JSON's page.
   `main` has moved 86 commits since the spike's base and is merged first. Recommended: of what `main` answers, the
   spike changes only what is listed above.
2. **The answers that change, 1 to 5.** Recommended: accept all five; 3 can be its own small change.
3. **The source record**: spike it before the checked part lands, as the next thing on this lane. Recommended: yes.
   It is the largest single gap against legend-engine's own tests.
4. **The relational derived-property evaluators**: replace them by the value node in a step of its own, judged by the
   relational corpus. Recommended: yes, after the above lands, so one change is judged at a time.
5. **JSON in a table's column**: in this design, or a page of its own once probed? Recommended: its own page, after
   the five probes; this one says only that the frame is meant to be the one way.
