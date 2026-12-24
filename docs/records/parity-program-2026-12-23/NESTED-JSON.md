# Model-to-model over a JSON record with objects inside it (from 2026-12-24)

The design: `docs/designs/2026-12-23-parity-program.md`, part 4. The generator is `scripts/corpus/nested.py`; its services
are `stress::NJ_*` in `99-nested-services.pure`.

- **A shape** is what a mapping reads of the nested objects: an object, a list of them, two levels of them; a property
  computed in the child's set; a filter in the parent's line, in the child's `~filter` or in the root's, one of them two
  levels down; sizes; values flattened out of the objects, sorted, joined; the first of a list; a filter of the query.
  31 of them, and one more where two mappings of a chain each compute.
- **The records** leave an object out, say `null`, hold an empty list, leave a list out and hold a null. One record is
  there twice, and one list holds the same object twice.
- **Each is a graph fetch by four routes:** the JSON given as the service's test data; the connection's own; over a second
  mapping that copies the objects; beneath one. A chain reads its connection's JSON, and two more give it as test data.
  Where a test gives the data its connection holds another record, so an engine that read the wrong one would answer
  wrongly: legend-engine reads the test's, beneath a chain too.
- **Each is a projection too,** then kept by a value, sorted and cut, and counted by value, where the rows tell those
  apart: 113 services, one of them to a Relation.
- **The answers** are computed in the same file from the records and each line's own Python. A projection's rows are what
  legend-engine answers of the same projection over a relational source: a row for each value, and one where there is
  none.
- **On legend-engine** 123 of the 127 graph fetches answer the same. The other four filter in the query over a chain
  (F179). It refuses every projection over a JSON connection (F178), so no engine judges those 113. The same shapes over
  tables stand in for it: `climb/nested-json-over-tables` holds the generator and each service on both engines.

**What lite does with them** (2026-12-24, DuckDB): answers 199 of 240 and refused every one before. An object a record
holds is a row of its own, and its property a step to it as a join is (step 3 of
`docs/designs/2026-12-23-model-to-model-as-source-queries.md`). Each of the other 41 fails over tables too:

| Tests | Lite | Cause |
|---|---|---|
| 16 | wrong | a list of values keeps a null where an object has none, or where a firm has no staff |
| 4 | wrong | `joinStrings` of no values, fetched, is null and not `''` |
| 2 | wrong | a `~filter` two lists down shares the projection's join, so its rows are fewer; legend-engine does the same over tables |
| 8 | refused | the size of a list two steps down |
| 3 | refused | a child's own size, projected |
| 4 | refused | the first of a list, projected; legend-engine over tables gives every one |
| 4 | refused | a `sortBy` in a line, projected; legend-engine fails on it over tables |

Five projections' expected rows were wrong and are corrected (`Values_Deep`, `Values_Joined`): over tables legend-engine
answers a null row for a firm with no staff, and null for `joinStrings` of nothing. Two services went with them, whose
corrected rows no longer tell a right answer from a wrong one (`NJ_Values_Deep_Cut`, `NJ_Values_Joined_Totals`).

**legend-engine's own model-to-model tests** (`//spec:model_to_model_verdicts`): 10 more answer the same and none is lost.
19 went from refused to a wrong answer: 12 are a checked fetch without its source record, as 24 were already; 4 read a
dated class off an object that keeps no dates, which lite takes for none; 3 raise in the database.

    main, before:                    features in scope 214: right in lite 190; pairs right in lite 1953 of 2080; tests 7035
    with steps 1 and 2, and this:    features in scope 216: right in lite 212; pairs right in lite 2054 of 2093; tests 7047

Of the 343 services that go from refused to right, 199 are this step's.
