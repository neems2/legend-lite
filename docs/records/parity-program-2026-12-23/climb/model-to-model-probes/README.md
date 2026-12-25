# Model to model: the same questions asked of `main` and of this branch (working material)

425 queries over mapped classes that no test in the repository asks, each run on DuckDB on `main` (ce1cc60778) and on
this branch. One file an area: associations between sets (`a2`), dates (`b`), unions (`c`), checked fetches
(`d`), chains of mappings (`e`), JSON sources (`f`), lists (`g`), kinds of property (`h`), the source's own queries
(`j`), passed-on objects, filters and aggregates (`k`). A line that starts `!!` is a refusal.

**Where the files went (pull request #604).** The probes of the first two steps are tests now, each with its answer:
`core/src/test/resources/model-to-model/` (`ModelToModelShapesTest`, on DuckDB, H2 and SQLite), where each file's
head says who confirms its answers. `f_json.txt` and `j_src.txt` stay here for the steps that use them. The probe
files that became tests, what each side answered (`answers/`) and the program that asked (`Probe.java.txt`) are in
this branch's history up to bdbfdf6523; the paragraphs below name them as they were.

## The spike (2026-12-24, 88f5d98e to 17f25035), with the old code and both stopgaps deleted

The design it measures: `docs/designs/2026-12-24-model-to-model-whole.md`. `answers/<file>_spike.txt` holds what it
said; `answers/<file>_main.txt` is `main`'s. Columns: the same answer as `main`; answered here and refused on
`main`; refused on both; answered differently; answered on `main` and refused here.

| file | area | same | more | both refuse | differ | lost |
|---|---|---|---|---|---|---|
| `a2` | associations between two mapped classes | 44 | 22 | 3 | 0 | 0 |
| `b` | dates | 23 | 25 | 8 | 3 | 0 |
| `c` | unions | 11 | 13 | 8 | 2 | 0 |
| `d` | checked fetches | 9 | 4 | 3 | 0 | 0 |
| `e` | chains of mappings | 10 | 10 | 2 | 0 | 0 |
| `f` | JSON sources | 10 | 15 | 15 | 1 | 0 |
| `g` | lists | 23 | 2 | 5 | 1 | 0 |
| `h` | kinds of line | 50 | 16 | 11 | 0 | 0 |
| `j` | the source's own queries | 12 | 8 | 2 | 1 | 2 |
| `k` | passed-on objects, filters, aggregates | 28 | 18 | 4 | 1 | 0 |
| | all 425 | 220 | 133 | 61 | 9 | 2 |

The 11 that differ or are lost, each an answer `main` has and the design changes:

- `D/t_vs_dated_w_passed`, `D/dt_vs_passed`, `D/dv_w_passed`: a dated key holds that date's versions; `main` writes
  every version under it.
- `U/mixed_own`, `U/mixed_parts`: a union with a relational member; `main` leaves that member's object and list
  empty.
- `J/miss_many`, `G/t_miss`: a list property with no line is `[]`; `main` writes `null`.
- `V/words`: a list property given one value is `["a"]`; `main` writes `"a"`.
- `JS/toone`, `JS/toone_many`, `JS/toone_filter`: `toOne()` of a list in a JSON record. `main` answers the whole
  list; here it is the one value, and an error where there are several. No mapping is involved.

`m_unmapped.txt` (4 queries, not among the 425) asks about a property with no line; `answers/m_spike.txt`.

**The builder asks the resolver nothing (17f25035).** At 88f5d98e `GraphEmission` called the resolver back, through
an interface, for a child whose objects need a query of their own. At 17f25035 the resolver resolves those children
first and hands them to the builder, and the interface is gone. Run again on it: the 425 probes (every answer the
same text), the 252 model-to-model Pure tests (48 pass, none moved), the stress rows (none moved), the two corpus
families and `core_tests_integration` (the same two).

**Other measures on the same head, DuckDB.**

- Legend-engine's own Pure tests (`scripts/corpus/parity/pure-rows.tsv`): model to model 48 of 231 (`main` 28),
  mapping features 260 (`main` 253), graph fetch 1 (`main` 0); no row left `same`. The 183 model-to-model tests that
  do not pass, by cause: `pure-tests-not-passing.md`.
- The stress corpus (`stress-rows.tsv`): 6,902 of 7,049 right (`main` 6,514 of 7,035). Against `main`: 374 refused
  rows are now right, 22 nested-JSON rows now answer and differ from the calculator (`nested-json-findings.md`), no
  row left `same`.
- Legend-engine's relational tests: `meta::pure::graphFetch::tests::XStore` 26 of 30 and
  `…::m2m2r::milestoning` 5 of 7, the roster unchanged (the two that fail there pass a mapping in a variable to
  `from()`).
- The core's tests: `core_tests_integration` 2,391 of 2,393, and the same on H2 and SQLite; `core_tests_resolver`,
  `_normalizer`, `_lowering`, `_architecture` pass. The two: `GraphFetchCheckedIntegrationTest
  .aConstraintOnAnUnmappedPropertyIsRefused` and `LineSetRowsTest.aUnionsMembersRouteApart` expect a refusal and get
  an answer (on H2 the first is refused by the dialect, not by name).
- Guards that object: `CodeShapeGuardrailTest` (`GraphEmission.buildGraphNode0` 276 lines, `StoreResolver.resolveRows`
  284, limit 250); `CarrierPurityRatchetTest` (`new SqlExpr.ArrayLit(` 50 sites, pin 48: the empty list of a leaf);
  `NoSaltedIterationOrderTest` (a `Set.copyOf`); `ObservabilityGuardrailTest` (`SPIKE_ALL_UNIONS`);
  `ShadowWalkerCensusTest` (`collectInheritanceMembers` 3, pin 2, in `UnionSynthesis`); `TypedSpecChildrenTest`
  (no dummy for `TypedGraphTree.Rule`). Three more were raised by this lane's first build (1b1ac30a):
  `OneSeamScoreboardTest` M7 (4 rows), `SystemEditionReadsLedgerTest` and `IdentityGuardrailTest`. With the
  nested-JSON lane's fix applied (fdfa4e51): M7 is clean; the edition ledger and the scoreboard's M2 are one read
  below `main`'s pins and ask for them to go down; `IdentityGuardrailTest` is `NAME_COMPARE` 209 against 207, the
  two extra sites in `UnionQueries` and `ClassSources.apart`, the union spike's.
- SQL size: `lean_sql_corpus_duckdb`, family `XStore::milestoning`, 27,275 to 27,717 characters: a list read from a
  JSON payload is `to_json(list(x ORDER BY the record's place))` where `main` writes `json_group_array(x)`.
  `lean_sql_baseline_test`: SQLite `TypedPropertyAccess` 5,510 to 5,528 (`m::P.all()->first()->toOne().id`), cause
  not found; Snowflake `TypedCollectionRelation` shrinks, 10,659 to 10,333.

**Found on the way, on `main` and not about mapped classes.** A relational graph fetch ignores a date written on a
node below a dated node: `Src{vs(%2020-06-01){w(%2021-06-01){lab}}}` answers `w` as of 2020-06-01. Not fixed here.

**A wrong answer, with no error, found by the nested-JSON lane (`n_twostep.txt`, `answers/n_spike.txt`,
`answers/n_main.txt`).** `t::D.all()->graphFetch(#{t::D{id,hops{hop,ats}}}#)`, where `hops: $src.body.legs` and
`ats: $src.stops.at->joinStrings('+')`, gives `h1` twice (`a`, then `b`) where `a+b` once is right, and one empty
object for a body with no legs. One step away (`$src.legs`) it is right. The source's own query has the same fault
on `main`: `s::Body.all().legs->project(~[h: l|$l.hop, a: l|$l.stops.at->joinStrings('+')])` answers
`[[h1, a], [h1, b], [h2, c], [null, null]]`. A projection over a navigation keeps a row for an owner with none and
loses the aggregate of what is one step further; `main` refuses the model-to-model query, so it never showed there.

The same probe on `claude/parity-lists-and-long-chains` (d8b5e882, `answers/n_lists_and_long_chains.txt`), whose
work is a list read through joins: the source's two queries answer as on `main`, so that work does not clear this
shape. The shape: a projection whose rows are a navigation from an extent (`Body.all().legs`), with a column that
aggregates a to-many property of those rows (`$l.stops.at->joinStrings('+')`). The aggregate is dropped, the row is
repeated once a value, and an owner with none keeps a row of nulls. Asked of the rows' own class it is right
(`s::Leg.all()->project(…)`: `[[h1, a+b], [h2, c]]`).

**One object under a property of many (290e0ce0)** is written as a list of one, and `[]` for none
(`N/one_object_in_a_list`). No probe of the 425 and none of the 252 Pure tests moved.

**The stress corpus against `main` today** (9517ca25, the same 7,049 tests): `main` 6,528 right, the spike 6,902.

**A checked object's source (the head after 290e0ce0).** `SourceQueries` adds one node to a checked fetch's tree:
the source's own object over the same row, with what the lines and the rules read of it and what its own
constraints read; a source that is itself made by a set is checked by that set's class, one that has a store as any
object of its class is; under the innermost, the JSON record's number and text, which its frame gives. The lowering
writes it beside `value`, with defects of its own. Legend-engine's model-to-model tests: 48 to 80 of 231, none lost;
the stress rows and the 425 probes: nothing moved. `core_tests_integration`: the same two. `core_tests_resolver`:
`JsonSourceFrameArrayTextTest.theFrameIsThePayloadsDataSource` fails, because the spike holds the record's number
and text among the frame's bindings; in the build they are the frame's own and no binding of the class. Written over
tables too, 9 probes gain `"source":{"defects":[],"value":{…}}` (8 of `d`, 1 of `c`): not kept, legend-engine has
no test of it. The 12 tests that expect a source and still fail: `constraintOnUnmappedRequiredFieldCanFail`,
`unmappedConstraintPropertiesCauseDefects`, `unmappedConstraintPropertiesViaQualifierCauseDefects` (the defect's
words); `testGraphFetchWithPackageConflictingPropertyName`,
`testTargetConstraintsWhenRequiredPropertiesAreNotSpecifiedOnGraphFetchTree` (the source's value lacks
`"employees":[]`, a list read whole); `testIsDistinctConstraint`, `testIsEqualConstraint` (functions);
`testSourceConstraintsWhenRelatedTargetPropertiesAreNotSpecifiedOnGraphFetchTree`, `testSourceConstraintsWithNew`
(a source's constraint lite cannot evaluate over a record);
`returnCheckResultWithDefectForMultiplicityConstructionViolationOnSource` (no input);
`returnCheckResultWithoutDefectForConstraintViolationOnSourceWhenConstraintsSuppressed` and `…OnTarget…` (an
option).

**The two tests that expect a refusal.**

- `LineSetRowsTest.aUnionsMembersRouteApart` (`t::T.all()->project(~[id: x|$x.e.id])` over a union of two Pure sets,
  each sending `e` to a different set). Asked of legend-engine 4.145.0 by the nested-JSON lane, the relational sets
  in a mapping of their own behind a model chain connection, since as the test has it legend-engine refuses for lack
  of a model connection. Its graph fetch `#{t::T{e{id}}}#` answers `one:a, one:c, one:c, two:a, two:c, two:c`, the
  values the spike gives. Its projection refuses: `project(~[…])` with "Non TDS return type not supported for Model
  Connections", which it says of any such projection over a model connection; `project([x|$x.e.id], ['id'])` with a
  cast error in its own code on the union, and an answer over either set alone. So the spike's answer is
  legend-engine's graph fetch's, asked as a projection its planner cannot run.
- `GraphFetchCheckedIntegrationTest.aConstraintOnAnUnmappedPropertyIsRefused` has three cases. `test::Table`, a
  relational set that leaves the property out, is still refused. `test::Over`, a Pure set, answers: it is the case
  the test stops at. `test::Both`, a union of two Pure sets, is not reached by the test as written.

**For the build, from the coordinating session (2026-12-24), not yet on the page.** No stress row goes from refused
to wrong in a step: of the 22 that do today, 16 wait for the fix of a list read through joins and the other 6 are
fixed or refused by name with nested JSON. The two-step child whose line joins a list is fixed with the first step,
with its test. For nested JSON's tests: `isEmpty()` of a nested object that is `null` is true; `main` says false.

## The first pull request (#604): steps 1 and 2 on `main`, 2026-12-25

Measured on the pull request's tree against `main` at a56b6101 (#595 and #596 merged in).

| Measure | Result |
|---|---|
| The 425 probes | 225 the same, 137 answered that `main` refuses, 50 refused by both, 10 that differ (the page's "Told" kinds), 3 that raise where `main` answers a `toOne()` of several values ("Told" 3) |
| The 39 extra union probes (`c2_union_more.txt`), compared with `main` for the first time | 16 the same, 9 more, 11 refused by both, 3 that differ: `mixed_project` ("Told" 4); `nav_filter`, where `main` is wrong (its member's column `k` and its key `K` are one name to DuckDB); `nav_both_project`, the same rows in another order of a query with no sort |
| The stress tests | 6,735 right of 7,049 (`main` 6,542): 193 more, none lost, none from refused to wrong; 40 wrong on both |
| legend-engine's own Pure tests | 325 pass (`main` 314): 9 refused and 2 wrong now pass. 17 go from refused to wrong: 8 union fetches after a cut, which legend-engine passes over (register `order-functions-over-stored-objects`, and the differences page); 7 checked fetches that lack the source record, which step 4 writes; 2 whose only difference is a date-time's digits in a JSON list (`"…21.000000000"` for `"…21.000"`), the dates-in-JSON change's |
| SQL size pins | none rises; one corpus family goes down on both databases (539 to 341 characters on DuckDB) |

**Two probes of the 39 that `main` answers were refused by the spike, and answer again.** `nav_size`: `size()` of the
one object a navigation hands to a union counts it where its member keeps it. `nav_both_project`: a projection
through a navigation to a union whose members may both keep the object reads each member's values, one member's
after another's (`SourceQueries.Several`). Fetching such an object as a graph child stays refused, as on `main`.

**A defect of `main`'s the rewrite would have reached, closed where it would have.** On DuckDB a `toOne()` of what
holds no value, inside another function, answers NULL where Pure raises: `|[]->cast(@String)->toOne()->toUpper()`
gives `[[null]]` on `main`. DuckDB reads an `error()` of no type as a NULL and never runs the function around it.
`main` refuses a property with no line, so it seldom meets this; here such a property is empty, and
`$x.unmapped->toOne()->toUpper()` would have answered a NULL. Where the value under the `toOne()` is written as none
(a property with no line, a property one member of a union does not map), the raise is now written with the type of
the value it stands for (`Coercions`), and DuckDB raises as H2 and SQLite do. **Left as it is on `main`:** the literal
`[]->toOne()` inside a function. Typing that raise too makes four families of the core's SQL size pins longer (the
write statements, which hold such a raise in a branch), and a pin rises only on the user's word: a finding for a
change of its own.

**A `toOne()` over a value a JSON record holds keeps its check.** The old composition wrote
`$src.name->toOne()` over a JSON source as a checked value, and the source's own query let it through unchecked, as
it does a column. With a mapped class now its source's query, that would have answered where `main` raises, and H2
could not write the list it became. The source's query now asks the value, as it asks a list a record holds: the
same SQL the composition wrote.

**The probes as tests.** `ModelToModelShapesTest` holds 395 of them, each with its answer or its refusal's class, in
`core/src/test/resources/model-to-model/`. DuckDB answers all 395. H2 has 20 on its floor (15 checked fetches, which
its dialect does not write; 4 children with a sort or a cut of their own, which H2 cannot correlate; a Decimal
written `1.50`). SQLite has 6, of the same kinds.

**Seven probes are not in the test: they end in neither an answer nor a refusal by name.**

| Probe | Here | `main` |
|---|---|---|
| `K/listed`, a checked fetch whose constraint asks `exists` of a navigation's list | DuckDB rejected the SQL ("Invalid LIST argument during lambda function binding"); refused by name since the second round | refused by name |
| `G/tagged_filter`, `t::S.all()->filter(s\|$s.tagged->exists(n\|$n == 'tx'))`, no mapping in Pure | the same SQL error | the same |
| `V/exists_root`, `t::T.all()->exists(t\|$t.k > 2)` | the same SQL error; SQLite answers `[[true]]` | an internal error |
| `XK/rel_to_pure_join_cond` | an internal error ("undemanded navigation") | the same |
| `V/emp_txt` | an internal error (`UnfoldableRef`) | another internal error |
| `U/mixed_sort`, `U/mixed_cut_own`, a union with a relational member, sorted or cut, then fetched | an internal error (`IsolationWall`) | an internal error (`UnfoldableRef`) |

The first three are one defect of the source's own query: a list function over a navigation's values, written as a
list lambda DuckDB will not bind.

**What the source's own query answers a row a value for is refused by name (second round, bdbfdf6523).** A mapped
class's query is its source's, so it inherits what that query gets wrong over plain tables, on `main` too. Measured
on `main` (a56b6101) and here with the same models; each is a test now (`once-refused.txt`):

| The source's own query, no mapping in Pure | `main` and here |
|---|---|
| `x\|$x.names->joinStrings(',')`, `->size()`, with `names: @J \| N.NAME` (a list read through a join) | a row for each name |
| `x\|$x.body.legs.hop->joinStrings('+')` (a to-many navigation behind a to-one one) | a row for each value |
| `Body.all().legs->project(~[a: l\|$l.stops.at->joinStrings('+')])` (the page's two-step defect) | a row for each stop |
| `x\|$x.ps.name->isNotEmpty()`, `->isEmpty()`, `->contains('Bob')`, `'Bob'->in(..)`, `->first()`, `->at(0)` | the object's row once for each value |
| `x\|$x.ps.name->exists(n\|..)`, `->forAll(n\|..)` | DuckDB rejects the SQL |
| `x\|$x.ps.name->size()`, `->count()`, `->joinStrings(',')`, `->sum()`, `->max()`; `$x.ps->exists(p\|..)`, `->size()`, `->isEmpty()` | right |

`main` refuses the mapped forms of these by name, but for three: a transform that reduces a joined list directly
(`size: $src.names->size()`; wrong on `main`, refused here, as the same call behind a derived property is on `main`:
a transform reaches the rewrite with its derived properties inlined, so the two cannot be told apart), and a FETCH of
`$src.ps.name->forAll(n|..)` or `->exists(n|..)`, which `main` answers right through the old composition's leaf and
which is refused here. That last one is a loss against `main`; the cure is the source's own query's (ask the objects,
not their values), for plain tables as well.

The refusal sits in `SourceQueries.call` and holds only in a query that reads a mapped class: a reducer over a list
its class's mapping reads through a join, or over values behind a to-one then a to-many navigation; a lambda over
each value of a navigation; and, outside a filter's condition, a function of a navigation's values as a whole. Two
more places refuse the two-step shape: a mapped object read through two navigations whose value reduces a
navigation, and a fetched child more than one step from its owner whose value does. `==` over a path, a reducer
behind a to-many head, and `contains` over a joined list in a filter answer as on `main`.

`GraphEmission.inTheRow` asked only the first property a value reads; `$src.name->map(n|$src.names)` then passed for
a value of the row and one object came back for each name. Every property a value reads of the row's object must
now be one the row holds, and such a value is refused as the child it is ("a child through name of f::Src, which is
no join").

`K/listed` is refused by name now; the other six probes of the table above are as they were. One more of the kind
found since: a projection of two columns through the same mapped navigation, one of them a count
(`t::B.all()->project(~[h: x|$x.hops.hop, a: x|$x.hops.n])`), ends in an `IsolationWall`, where `main` refuses the
mapped form by name.

**Third round (28dda838bf): what the other sessions measured, and what answers now.** The coordinating session and
the corpus lane asked several hundred more questions with worked-out answers; each finding is a test in
`model-to-model/` (`sets-linked.txt`, `computed.txt`, `unions-own.txt`) or in `ModelToModelGraphFetchTest`.

| Finding | Before | Now |
|---|---|---|
| A fetched list of what its objects hold (`$src.parts.opt`), an object lacking the value | `[null,"O"]` | `["O"]`, as legend-engine |
| A union's objects sorted by a plain property, then fetched | refused | answered (legend-engine's fetch passes over the sort: the registered difference) |
| `joinStrings`, `and`, `or` of no values, fetched | null | `""`, true, false, as Pure and `main` |
| `exists`/`forAll` of a lambda over the values of a navigation | DuckDB rejected the SQL; `main` answers the fetch | asked of the objects (`exists(o\|P($o.v))`, `!exists(o\|!P($o.v))`), projected and fetched |
| A required property with no line | null in a projection | refused, as `main` and legend-engine |
| A line that passes on a property its source leaves unmapped, in a projection | null | refused, as `main` |
| An end of an association the mapping holds back (direction-specific conditions) | null, `[]` | refused with the recorded reason, as `main` |
| A computed property of several statements, fetched | null, `[]` | fetched as it is projected: each let stands where it is read |
| `T.owner` over a union whose association has a line for each member | refused | `main`'s answer |
| A call over values a transform computes, through a navigation to many (`$o.ts.made->joinStrings(',')`) | a raw database error, or a row a value | answered where the call reduces them; else refused by name |

Left as `main` has it: `Own.ts`, where the association has a line for each member of a union, reaches the first
member's objects alone. Refused by name here and answered on `main`: the objects of a union read through a
navigation to many where two members may keep the same object (`unions-many`, the coordinating session's 80
questions); it comes as a patch of its own through the resolver's concatenated-navigation head.

## The whole on one branch (cb000af4)

`claude/parity-corpus-growth` at 0fd6dc35 (merges, explosions, several lines, subtypes, JSON in a table's column:
`pure-extras-findings.md`) merged into the spike, nine small conflicts, on the builder that asks the resolver
nothing and with the source record. The design page still says "beside it, not merged": it is left as it was put to
the owner, and these are the numbers of the two together.

| Measure, DuckDB | `main` | the spike before | merged |
|---|---|---|---|
| the 425 probes: as `main` / more / both refuse / differ / lost | | 220 / 133 / 61 / 9 / 2 | the same, every answer the same text |
| legend-engine's model-to-model tests, of 231 | 28 | 80 | 107 |
| its mapping-feature tests | 253 | 260 | 268 |
| its semi-structured tests, of 156 | 32 | 32 | 41 |
| the stress corpus, of 7,049 | 6,528 | 6,902 | 6,905 |

One row left `same`: `testEmbeddedMappingSemiStructuredAccess` (a column reached through a join, the column
trial's known loss). No stress row left `same`; the 22 nested-JSON rows that answer and differ are unchanged.

The core's tests: `core_tests_integration` 2,384 of 2,393; `core_tests_lowering` passes. The nine, the first two
as before and the other seven the merged trial's:

- expect a refusal and get an answer: `LineSetRowsTest.aUnionsMembersRouteApart`,
  `GraphFetchCheckedIntegrationTest.aConstraintOnAnUnmappedPropertyIsRefused`, `LegendLiteGapTest.m2mExplosion`,
  `M2MPropertyMappedTwiceTest.anObjectsPropertyIsRefusedWhereAQueryReadsIt`,
  `BindingMappingIntegrationTest.refusesWhetherItIsThere`, `.refusesWhetherItIsThereInAModelToModelMapping` and
  `.readsUnderAUnion`;
- refused in other words: `M2MPropertyMappedTwiceTest.soIsAMilestonedPropertysAllVersions`;
- **an error of lite's own where a refusal by name was**: `BindingMappingIntegrationTest.refusesWhatItDoesNotRead`
  ("resolver bug: association-leaf rewrite hit TypedTypeRef"). To be a refusal by name again in the column's step.

Also `MappingNormalizerTest.m2mExplosion_poisonsAccurately_evenWhenMultiplicityWouldPass` (expects the explosion's
refusal) and `JsonSourceFrameArrayTextTest.theFrameIsThePayloadsDataSource` (the frame's hidden keys and the
record's number and text are among its bindings on the spike).

## With `main` merged (b4551e93), and the first step alone

`main` at a86bf8bc, 90 commits on, merged into the branch: two conflicts, `JsonSourceFrame` and the generated
Pure-test rows. `main` there answers the 425 probes exactly as at ce1cc607, every file the same text, so the
comparison stands: 220 as `main`, 133 more, 61 refused by both, 9 differ, 2 lost. The stress corpus: 6,905 of 7,049
right (`main` 6,528), 377 more right, the same 22 nested-JSON rows answer and differ, none left `same`.
Legend-engine's tests: model to model 107 of 231 (`main` 28), mapping features 268 (253), semi-structured 41 of 156
(32), graph fetch 1 (0); one row left `same`, the column trial's.

The core's tests there: `core_tests_integration` 2,390 of 2,399, the same nine; `core_tests_resolver` and
`core_tests_normalizer` the same one each; `core_tests_compiler` the three of `TypedSpecChildrenTest`, which wants
a dummy for `TypedGraphTree.Rule`; `core_tests_lowering` passes. `//core:guardrails` objects ten ways, all for the
build to clear and none by moving a pin: `ObservabilityGuardrailTest`, `ShadowWalkerCensusTest`,
`NoSaltedIterationOrderTest`, `ErrorShapeGuardrailTest` (refusals without a feature), `CodeShapeGuardrailTest`
(methods over the limit, dead private methods, mutable state, class names as logic), `IdentityGuardrailTest`,
`CarrierPurityRatchetTest`.

**The first step alone.** The spike as it stood before any union code (f2ef698a: the query, the one graph builder,
associations, chains, passed-on objects and dates, with the old composition and the rows route deleted), merged
with the same `main`, in a scratch copy. The stress corpus: 6,667 right, 144 more than `main`, and **5 lost**, each
a union of Pure sets refused: `CM_M2M_Union`, `MXC_Gross_Compute_Union_Root2`, `MXC_Gross_Equals_Union_Root2`,
`MXC_Qty_Groups_Union_Root1`, `MXC_Ref_Distinct_Union_Root2`. On `main` such a union is answered through the old
composition, which the first step deletes. So the first two steps of the build order land in one pull request, or
the first loses answers `main` gives.

## Before the spike (d1bf1eea)

| | queries |
|---|---|
| the same answer | 179 |
| refused on both | 98 |
| answered here, refused on `main` | 96 |
| answered on `main`, refused here | 39 |
| answered differently | 13 |

Of the 13: 7 are wrong here with no error (a checked fetch's defects, 6; a union's row written twice, 1), 2 are
right here and wrong on `main`, 3 are wrong on both, 1 is a list of one written as its value.

These became tests, or went, with pull request #604 (above).

## Checked on the same day

- **The lean SQL pins that rise.** `milestonedSourceToNonMilestonedTargetProperty` (1467 to 1627 characters on
  DuckDB): two of its three statements write a list of values as `to_json(list(v ORDER BY the child's key))`, 80
  characters more each, where `main` writes `json_group_array(v)` and leaves the order to the database. The third is
  the same on both. `nonMilestonedSourceToMilestonedTargetProperty` (539 to 561): the child no version matches is
  written `WHERE t0.name = t1.name AND FALSE`, where `main` writes `WHERE FALSE`. The record gives the first reason
  for both groups; the second group's is the kept correlation.
- **The two Pure tests that differ by a DateTime's digits.** The row that speaks of a graph fetch's dates and their
  digits is S121 (pending), not S118, which is a value's and a TDS cell's.
- **`KeptDuckDbFilesTest`** fails the same way on `main` in this container, which runs as root: not this branch.
- **`ClassSourceTest.composedWithNoRuntime`**, which the branch deleted, fails when put back without its line about
  `over()`: a `NullPointerException` in `ClassSources.build`. A mapped class's rows are now planned by the resolver,
  which a `ClassSources` alone does not have. One caller in the product reads a class's source with no runtime
  (`ObjectReferenceDecode`); whether it can meet a mapped class is not checked.
