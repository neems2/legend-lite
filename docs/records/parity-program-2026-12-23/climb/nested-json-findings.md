# Nested JSON as rows: what the spike found (2026-12-24)

Step 3 of `docs/designs/2026-12-23-model-to-model-as-source-queries.md`, built on `claude/parity-corpus-growth` over
`claude/parity-model-to-model` (steps 1 and 2). **A spike, not for merging.**

**The result.** One mechanism is enough. On DuckDB 201 of the 242 nested services answer, from none. The other 41 all fail
over ordinary tables too, so nothing left is about JSON.

## The mechanism

A property that holds an object, or a list of them, is an ordinary navigation step (`TypedNavigate`, as a mapping's join
makes) to a frame of its own: one row an object, holding the object's JSON, its record's keys and its place in the list.
The step matches on the record's keys. Whatever reads a join reads it: graph children, projections, filters, `exists`.

| Where | What |
|---|---|
| `JsonSourceFrame` | makes the steps and the frames, inherited properties and unmapped association ends included |
| `ClassSources` | `held`: a step's target, found by an id no mapping can write; made when first asked for, so a class may hold itself |
| `TypedCollectionRelation.place` | a list's elements with their places, lowered to the existing `SqlSource.ListElements` |
| `JsonSourceFrame.places` | the order of a list, read by `first()`, `take`, `joinStrings` and a graph's lists |
| `valuesIn` | how many objects a property holds, by its multiplicity |

How many objects a property holds agrees with legend-engine, checked by running it: one object under a list is a list of
one, a list of one under a single property is the object, two are refused, and none under a required one is refused.
A required plain value that is missing is null in lite and refused by legend-engine; that was so before for a record's own.

20,000 records of 17 nested objects each answer in about 3 seconds, the program's start included.

**What it leans on that is going.** Only the graph fetches lean on it: `StoreResolver.valuedNode`, `lay`, `hold`, `build`
and `child` ask `GraphEmission.hopJoin` for the step, as they do for a table's. Nothing was added to them. The one graph
builder needs the same question answered, and nothing else from JSON.

## The 41 that fail, each over tables too

| Tests | Lite | Cause | One service | legend-engine over tables |
|---|---|---|---|---|
| 12 | wrong | a list of values keeps a null where an object has none | `NJ_Values` | right |
| 4 | wrong | two lists down, a firm with no staff gives a null as well | `NJ_Values_Deep` | right |
| 4 | wrong | `joinStrings` of no values, fetched, is null and not `''` | `NJ_Values_Joined` | right |
| 8 | refused | the size of a list two steps down | `NJ_Size_Deep` | fetch right, projections fail |
| 3 | refused | a child's own size, projected | `NJ_Size_Child_Tds` | fails |
| 4 | refused | the first of a list, projected | `NJ_First_Tds` | gives every one, ignoring `first()` |
| 4 | refused | a `sortBy` in a line, projected | `NJ_Values_Sorted_Tds` | fails |
| 2 | wrong | a `~filter` two lists down shares the projection's join, so rows go missing | `NJ_RootFilter_Deep_Tds` | the same missing rows |

`nested-json-over-tables/` has the generator, and both engines' result for each of the 145 table services. legend-engine
is right on 110 of them and lite on 122.

**On the eight fixes** (`4e4915af8d`). None of the 23 table services that fail here is right there, and 68 that are right
here fail there: that commit has main's model-to-model code, which refuses these shapes sooner. So the run does not say
what the fixes do for them. Read off the source class with no model-to-model mapping, it does: a list of values one join
away and two joins away has no null there. The first two rows, 16 services, should therefore go once a mapped class is
fetched as its source is. That leaves 25. The fixes do not merge into this branch cleanly (18 files), so the two together
were not run. One difference shows: of two firms both named P, legend-engine answers `["P"]` and the fixes `["P","P"]`.

## Compared with main

Both corpora were run on this branch and compared with main's committed rows, and with the base branch's: 7,047 stress
tests (at `380c97c0aa`, before the last change to list order), and 334 of legend-engine's own Pure tests. Nothing that was right is lost.

The model-to-model session's 425 probe queries (`model-to-model-probes/`) were run here as well. Every answer is the same
as on the base branch, so what main answers and this branch refuses is the base branch's loss, never this step's. Over
JSON, 41 of the queries, that is one: a list property mapped to nothing (`J/miss_many`).

## legend-engine's own model-to-model tests

10 more answer the same. 19 went from refused to wrong:

- **12, a checked fetch without its source record,** as 24 already were: `constraintFailureAtNestedPropertyChain`,
  `filterOnBothMappings`, `filterOnBridgeToDestMapping`, `qualifiedPropertyAccessWithConstantParameter`,
  `qualifiedPropertyAccessWithVariableParameter`, `simpleChainSerializeNestedChecked`,
  `simpleChainSerializeNestedCheckedMultiObject`, `testGraphFetchWithPackageConflictingPropertyName`,
  `testTargetConstraintsWhenRequiredPropertiesAreNotSpecifiedOnGraphFetchTree`, `constraintsPassForValidData`,
  `fetchGraphIsExpandedToAccomodateImplicitConstraintPropertiesOnTarget`,
  `returnCheckResultWithDefectForMultiplicityConstructionViolationOnSource` (whose defects differ too).
- **4, a dated class read off an object that keeps no dates:** `testM2MMappingWithNestedMilestonedTargetAndNonMilestonedSource`
  and its three siblings. `SourceQueries` takes such a read for none. legend-engine answers none over tables and the
  object over JSON.
- **3 raise in the database:** `testIsDistinctConstraintWithPrimitiveValues`, `testDefaultIfEmptyFunctionUsageInMapping`,
  `returnCheckResultWithDefectForAParsingErrorWhichCausesMultiplicityConstructionViolationOnSource`.

Not begun: a subtype test over a nested object (7 tests), a property mapped by several lines (4).

## The three guards the base branch fails

Run at the base branch (`b48841723b`), here (`49f5dc2ab2`) and over the union spike. Nested JSON raises none of them. All
three come from one commit of the base branch, `1b1ac30ad0`.

| Guard | main | base branch, and here | What raised it | After `9c14c7a008` |
|---|---|---|---|---|
| `SystemEditionReadsLedgerTest`, and the core's | `OutsideAStoreQuery.all`: 1 in `StoreResolver`, 1 in `ClassSources` | 0 and 2 | `ClassSources.placed`: the read moved, the total is the same | 0 and 1 |
| `OneSeamScoreboardTest` M7, rows | 22 | 26 | `Lowerer` reads an order key's expression back off the `Key` it just made, so the guard takes the only maker outside the edge for a copy; four casts to `Key` then count | 22 |
| `IdentityGuardrailTest`, `NAME_COMPARE` | 207 | 208 | `StoreResolver.rowsRead` compares two class names as text | 207 |

`9c14c7a008` is five lines and applies to the base branch as it is. No answer moves with it: the stress tests, the 334 Pure
tests and the 425 probes. The design can end at main's numbers. The first guard and M2 then ask for pins to go **down**, by
the one read that went; those pins are not changed here.

## The five corrected answers

These expected rows were written wrong. legend-engine refuses them over JSON (F178); over tables it answers the rows under
"now". They are for the owner, with the pull request.

| Service | Before | Now, and legend-engine over tables |
|---|---|---|
| `NJ_Values_Deep_Tds` | no row for group 1's firm with no staff | a row, `leaf` null |
| `NJ_Values_Deep_Totals` | null counted 4 times | 5 times |
| `NJ_Values_Joined_Tds` | `''` for groups 2, 5 and 6 | null |
| `NJ_Values_Joined_Cut` | `''` for group 6 | null |
| `NJ_Values_Joined_Totals` | `''` counted 3 times | null counted 3 times |

## Three statements, on DuckDB

`RECORDS` stands for the document's rows, `(SELECT value AS data, CAST(key AS BIGINT) AS u_frame_ord__ FROM json_each(CAST(? AS JSON)))`,
and `HELD(p)` for what a record holds under `p`: `CASE WHEN json_type(t1.data -> 'p') = 'ARRAY' THEN CAST(t1.data -> 'p' AS
JSON[]) ELSE list_filter([CAST(t1.data ->> 'p' AS JSON)], lambda x: x IS NOT NULL) END`. Aliases and casts are cut.

A list (`NJ_Many`):

```sql
SELECT json_object('id', t0.data ->> 'id', 'firms',
    (SELECT coalesce(to_json(list(json_object('name', t3.u_frame_held__ ->> 'name')
                                  ORDER BY t1.u_frame_ord__, t3.u_frame_at_firms)), '[]')
     FROM RECORDS AS t1
     CROSS JOIN LATERAL (SELECT * FROM UNNEST(HELD(firms)) WITH ORDINALITY AS t2(u_frame_held__, u_frame_at_firms)) AS t3
     WHERE t0.u_frame_ord__ = t1.u_frame_ord__))
FROM RECORDS AS t0 ORDER BY t0.u_frame_ord__
```

One object (`NJ_One`) is the same without the `list`, over `CASE WHEN len(HELD(main)) > 1 THEN error(...) ELSE HELD(main)
END`: `HELD` is written twice, to refuse two objects.

A `~filter` and a list, each through the same rows (`NJ_RootFilter_Many`):

```sql
WITH __let0 AS (SELECT t3.u_frame_held__ AS data, t1.u_frame_ord__, t3.u_frame_at_firms
                FROM RECORDS AS t1 CROSS JOIN LATERAL (... HELD(firms) ...) AS t3)
SELECT json_object('id', t0.data ->> 'id', 'firms',
    (SELECT coalesce(to_json(list(json_object('name', t5.data ->> 'name') ORDER BY ...)), '[]')
     FROM __let0 AS t5 WHERE t0.u_frame_ord__ = t5.u_frame_ord__))
FROM RECORDS AS t0
WHERE EXISTS (SELECT 1 FROM __let0 AS t4 WHERE t0.u_frame_ord__ = t4.u_frame_ord__ AND t4.data ->> 'name' = 'F')
ORDER BY t0.u_frame_ord__
```

H2 refuses the first form by name: it cannot read a JSON list's elements with their places beside another table's row.
SQLite answers all of it.
