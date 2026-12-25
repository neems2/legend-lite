# Pure's extras in a mapping: what the spike found (2026-12-24)

The rest of step 4 of `docs/designs/2026-12-23-model-to-model-as-source-queries.md`, on `claude/parity-corpus-growth`
over `claude/parity-model-to-model` (`1a1473489e`). **A spike, not for merging.**

**The result.** All four parts fit the source's query, and none needed a second mechanism. What is left out is listed
under each. A fifth question, JSON held in a table's column, is answered yes: the same navigation reads it.

| Part | The rule | legend-engine's tests now right | Not right yet |
|---|---|---|---|
| 1. Merge | one set over the first member's source; each other source is reached by the merge's condition | 4 of 4 | none |
| 2. Explosion | a set over the elements of the list the lines read; the rest is read of the element's owner | 14 of 29 | 15 |
| 3. Several lines | the lines' values put together, line by line | 5 of 7 | 2 |
| 4. Subtypes | a read of `@type` | 12: 8 of the 12 at the root, 4 of an object inside a record | listed below |
| 5. JSON in a column | the column's value is a record, the row's primary key its place | 10 more of 156, 1 lost: 32 to 41 | 115 |

In parts 1 to 4, 35 tests that legend-engine answers are right that were not. 40 more it refuses (a table over JSON) are answered, with
nothing to judge them. None that was right is lost: the stress tests against main's rows, the Pure tests and the 425
probes against the branch this sits on.

I also asked both engines the same 67 fetches (`pure-extras-probes/`). legend-engine answers 39 of them. Lite gives the
same in 30, refuses 3, and differs in 6: five merges of several records, and a count in a derived property.

**Corrected 2026-12-25** (`step-5-tests-and-rows.md`, with 53 more fetches). What this page calls "Pure's executor"
(`core/store/m2m/inMemory.pure`, read, not run) is legend-engine's own older executor, written in Pure. legend-pure
parses and checks a merge and `p*` and never runs them, so it has no answer of its own for parts 1 and 2. And legend-engine does
not cut the source's objects before it explodes them, as this page said: it passes over the cut.

## 1. A merge

`t.last` of a merge of `[p1, p2]` is `p2`'s line, over the object of `p2`'s source that the condition ties to `p1`'s.
The tie is a link like an association's between two sets, so nothing after it knows of a merge. It works over JSON, over
tables and beneath a chain; in a fetch, projection, filter, sort, cut, group and count; and nested, where a property's
sets are merged too. The SQL is one left join a source.

**For the owner: what a merge of several records is.** The three differ, and no upstream test has more than one record.

| | legend-engine | its older executor | the spike |
|---|---|---|---|
| two records in each source | one object, of the first of each | refused: two map the same property | one object for each record of the first |
| the condition is false, or a source has none | raises | does not look at the condition | the object, without that source's values |

Two members that map one property are refused, as legend-engine refuses them. **Wrong in the spike, found 2026-12-25:** a
nested merge does not look at its condition (it gives `{s, p}` where the two addresses are not one), and an object neither
source holds is written as an object of nulls.

## 2. An explosion

`full*: $src.emps.full` makes one `T` an employee. `$src.name` is then read through a link from the employee to its firm.
A list of plain values (`note*: $src.notes`) is the same, a row a value. Right at a query's root and as a child.

- **Not solved: two lists** (`full*: $src.emps.full, note*: $src.notes`). It needs the two matched by place.
- **Not solved: a list written out** (`side*: [$src.side, $src.side]`, `testExplosionWithEnums`). It has no elements to
  map over; each value would be a set of its own.
- **Not solved: over tables, or over objects written in the query** (the 3 `testCartesianOnAssociation` tests). An
  element finds its owner by the record's keys. A table has only the join, which would have to be read backwards.
- The other 11: 8 cut the set (below), 2 read an enumeration of an absent address, and 1 checked fetch lacks its source
  record, as 24 others do.

| | legend-engine | its older executor | the spike |
|---|---|---|---|
| an empty list | no object | one object, without the value | no object |
| an element without the value | keeps its place, null | dropped, so later values move up | keeps its place, null |
| `first()`, `take`, `slice`, `drop` | passed over: every object, exploded or not | cut the objects made | cut the objects made |

The first two are what legend-engine's own tests expect (`testExplosion.pure:189`; `mft/rowExposion.pure`, whose second
person has no rows and makes no object), so there is one answer for everyone. The third fails those 8 tests.

## 3. Several lines, and an object given to a union

`kids[k1]: $src.emps, kids[k2]: $src` is `[k1's, k2's]`. An object given to a union whose members may each keep it is the
same thing, which the union spike left unsolved. What is asked of the whole is asked of each part and the answers put
together: a list is concatenated, a count added, `exists` is or, `isEmpty` is and.

- **Which lines count.** Where the class has a root, only lines to a set the root is or puts together. Both engines do
  this; I found it by running one.
- **Not solved: as a column.** `project(~[k: r|$r.kids.n])` needs one row a value over both parts, and one row for an
  object with none in either. Also `first()`, a sort, `joinStrings`, a checked fetch, and a query that starts at them.
- **Not solved: a property of one object** given by two lines. legend-engine raises if both give one. The 2 tests of "the
  most specific wins" need this and a rule of their own.
- **The SQL is not lean yet.** Each part's subquery is written four times, because its JSON is taken apart again to be
  joined. The lists must be joined before they become JSON.
- legend-engine counts 0 where a derived property counts such a property (`$this.kids->size()`), and 3 where a filter
  does. Lite and Pure say 3.

## 4. The class of an object

`instanceOf(C)` is a read of `@type`, `cast(@C)` keeps the object and raises where it is not one, `match` is a chain of
ifs. So filters, maps, `exists` and projections need nothing new. A record's frame also holds its subclasses' properties.
It gives every row of lane 4's table (`JSON-OBJECT-TYPES.md`) but the last: `"@type": null` is read as the connection's
class, as `fromJson` reads it (a second reader of legend-engine's), where a mapping's fetch fails.

- Where two subclasses declare one property differently, each has a read of its own.
- **Not solved:** `typeName()`, which lite does not carry (2 tests); a `match` that gives a list of plain values (1
  refused, 1 answers `[null]` for none); a projection through one object a cast or a test keeps. The 4 checked fetches at the root have
  expected answers lite's test runner cannot parse.
- Over tables the resolver's own forms still answer these. I did not touch or try them.

## 5. JSON held in a table's column

**Yes, one mechanism serves both.** `body: Binding b : [db]T.DOC` becomes a step to a frame whose records are the column's
values. Below that nothing is new: the frames of its objects and lists are the ones a JSON document has.

| Asked of a column (DuckDB, `json-column.txt`) | |
|---|---|
| an object, one inside it, and a missing one | right |
| a list, a list of plain values, a list two steps down | right, in order |
| `exists` on a list, `isEmpty` of the object, `size` | right |
| a filter on a leaf, a leaf two steps down, a group | right |
| a model-to-model mapping over it | right but for the defect below, which a document and tables have too |
| `exists` on a list two steps down | refused, by the resolver's own code for hops |

It gives `SD_Flatten` and `SD_FlattenLegs`, which the work on Bindings left out, and takes away its refusals of `isEmpty`
and of a fetch. No stress test is lost. About 90 lines; `BoundDocument`'s embedded instance could then go.

**What stands in the way of the rest of upstream's 156:**

- **A key.** The frame finds its row by the table's primary key, one column of it. A relation function has none (35
  tests fail there), nor do some tables. Reading the column of the row at hand would need no key.
- **A column reached through a join.** The frame takes the set's own table only (the 1 test lost).
- **`extractFromSemiStructured` and `explodeSemiStructured`** are the store's language, not a Binding. I did not try them.
  An explode is a row an element too, so its list could be this frame, joined on.
- `match` and `typeName()` on a value of a column (13): part 4's rule covers a record's object and was not switched on
  here. The other 65 or so I have not sorted; 13 of them have test data lite's runner cannot parse.

## A defect the base branch has

A child two steps away whose line joins a list comes back once a value, with no error. Over tables, `hops: $src.body.legs`
with `ats: $src.stops.at->joinStrings('+')` gives `h1` twice (`a`, then `b`) and not `a+b` once, and one empty object where
there is none. One step away it is right. `1a1473489e` answers the same.

## What it adds

For parts 1 to 4 `SourceQueries` grows by about 700 lines, `JsonSourceFrame` by 100, and the rest is under 200. One new kind of value
(`Several`), one place in the lowering that joins lists under one key, and hidden columns of a JSON frame: its keys, its
class, and a row for each value of a plain list. The merge and the owner are both `SourceLink`s, which associations use.

One object under a property of many is now written as a list of one, as `testMultiLevelUnion` expects.

## Not checked

H2 and SQLite, the guards, and what the SQL costs over large sources. Explosions and subtypes beneath a chain were not
tried. The pinned rows were not regenerated.
