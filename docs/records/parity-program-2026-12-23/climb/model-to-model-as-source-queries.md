# Model to model as source queries (144 tests)

**What the rows named.** The model-to-model matrix (`model-to-model-matrix.md`): 173 of its 212 tests refused, by three
kinds of refusal. One cause: lite composed a mapped class's properties onto its source's row, a property at a time, so
a transform that navigates, calls a function, makes an object or reads a list had no row to be composed on.

**What changed.** The design's steps 1 and 2 (`docs/designs/2026-12-23-model-to-model-as-source-queries.md`). A query
over a class mapped in Pure is rewritten, before it is resolved, as the query over its source that it means:
`T.all()` is `S.all()` kept by the set's `~filter`, and a read of a property is its transform with `$src` the source's
object (`resolver/SourceQueries`). The rewritten query is resolved as any query over the source is: a navigation in a
transform is the source's navigation, a function is inlined, an object the transform makes is read by its values, and
a graph fetch's children are the source's children. A set over a set is rewritten twice. So what the source's own
query answers, the mapped class answers, and what it is refused for, the mapped class is refused for, in the same
words.

The old composition is deleted with what only it fed: `composeModelToModel`, the substitution of source reads, the
cast navigation (`CastNav`), a composed set's `over`, a dated fetch's child over objects with no dates.

A graph fetch's child through an association between two sets (an XStore association) is matched by the association's
condition with each property of the Pure set written as its transform, over the source's own row: no second read of the
source. A navigation in a transform keeps the dates it is read at, and objects that keep no dates are versions at none
(legend-engine's own test says so). A graph fetch of a union with a member mapped in Pure is each member's own fetch,
the objects put together in the union's order (`resolver/UnionFetch`). Pure sets are still read as rows where a value,
not a graph's child, is read through an association between two of them, and in a union that is projected.

Fixed on the way, in the source's own query: an enumeration value's `name` read through a property
(`$x.colour.name`) was taken for a navigation and refused. A list a document holds was taken for a navigation, so a map
over it computed on the whole list and `toOne()` was dropped; it is a value of its elements.

**Still refused, by name** (49 of the matrix's 212):

| Tests | What | Where it goes |
|---|---|---|
| 30 | a navigation to a class whose set is a union of Pure sets | the design's step 4 |
| 12 | a transform that sums values that may be none: Pure's sum of none is 0, the database's is no value (F82) | the user's ruling |
| 4 | an aggregate or an `exists` over a navigation of a navigation | the source's own query is refused so |
| 1 | a constant read through a to-many navigation | the objects are what says how many values there are |
| 1 | a graph's child that is a filtered list | step 3 |
| 1 | a list of objects projected as a value | refused over the source too |

A graph fetch child read from an object nested in a JSON source is step 3 (27 of legend-engine's own Pure tests).

**How the rows moved,** against `main` at bfdfe953ce. 144 tests go from refused to `same`: 124 of the matrix's and 20
others. No test left `same`, and none is wrong that was not.

    before: features in scope 197: right in lite 190, refused 7, wrong 0; tests 6793: same 6510, refused 240, wrong 43
    after:  features in scope 197: right in lite 194, refused 3, wrong 0; tests 6793: same 6654, refused 96, wrong 43

Legend-engine's own Pure tests: 4 go from refused to `same`, none leaves it. Two go from refused to wrong, by a
DateTime's digits alone (S118), and two from wrong to refused. The refusals are named by their new causes
(`scripts/corpus/pure_tests.py`).

The product's SQL got smaller: the lean SQL baseline's graph fetches lose 2,327 characters on DuckDB. Two groups of the
relational corpus's dated model-to-model fetches grow by 5 to 8 percent on DuckDB and H2: a child's list is now ordered
by its own table's key, which `main` left to the database.

**Tests.** `ModelToModelNavigationTest` (19 queries that were refused now answer as the classes mapped straight to the
tables do), `ModelToModelGraphFetchTest` (dates, associations, unions), `ModelToModelOverJsonTest`, `M2MRefusedTransformTest`, `RefusalFeatureTest`, `MappedPropertiesTest` (the
listing of a class's mapped properties asks what a query reads), `LineSetRowsTest`, `DeclaredChainRuntimeTest`,
`BindingMappingIntegrationTest`, `ResolveM2mTest`.
