# A list of values gathered through joins

**What was wrong.** A list of plain values may be mapped through a join (`tags: @Person_Tag | TAG.NAME`). The joined
rows stood in the object's own row, so a query that reads the list whole answered once for each value: `$p.tags->size()`
of a person with two tags was two rows of 1, a filter `$p.tags->isEmpty()` kept a person with an empty tag, and
`$p.tags->size() > 1` kept nobody. All with no error. A fetch wrote such a person once for each value where a function
computes it, and `[null]` for a value that is not there. In a union, whatever the query reads, each object came back
once for each value; A list two steps away (`$p.firm.desks.t->joinStrings('+')`, a firm's desks and their texts) gave a
person a row for each desk, over plain tables too, and a filter by it found nobody.

**How found.** The comparison of the change before (`list-of-one.md`) and of the chains of joins (`join-chains.md`), and
the shapes the model-to-model work met: a source object's list, read by a target's property. The list two steps away was
found by the lane that grew the corpus, whose test is here (`AggregateBehindAToOneTest`).

**What changed.** A read of the whole list is said as an aggregate over the list's rows, which stand as a navigation of
the object's (`ValueLists`): a count, a sum, a join of strings, `isEmpty`, `exists`, `forAll`, `contains` and `in`, over
the list itself, filtered or mapped, of the object, of one inside it, or of one a navigation leads to. A fetch writes
the list from its own rows, and a row that holds no value gives none. In a union the joins stand above the stack like
its navigations' own, by the same rule (`StackJoins`): a list is one more navigation of its sets. A list read as a
column of its own is left to the join.

**Refused by name.** What needs the list in one place in SQL: `at`, `distinct`, `sort`, `concatenate` and `==` of the
whole list; a derived property that reads the list, in a fetch (`tagText() { $this.tags->joinStrings(',') }`; in a query
it answers); a list a function computes over the object's own columns, or that two sets gather in ways of their own, of
a dated object; a model-to-model property that reads its source's list whole. `main` failed inside on most of these, and
answered some wrong.

**How it was compared.** 221 queries that no test asks, over 7 small models, on `main` (`3327010c16`), on this change
and on legend-engine 4.145.0:

| | queries |
|---|---|
| refused on `main`, legend-engine's answer now | 22 |
| wrong on `main`, legend-engine's answer now | 38 |
| legend-engine's answer on both | 75 |
| refused on `main`, answered now, where legend-engine fails or is wrong | 16 |
| wrong on `main`, answered otherwise now, where legend-engine fails or is wrong | 11 |
| the same answer on both, where legend-engine fails or answers otherwise | 23 |
| refused on both | 31 |
| answered on `main`, wrong, refused now | 5 |

`UnionSetsApartTest` asks each of its cases for a list too, gathered by the ways its people are reached: 1,655 questions
more. `main` has 25 of them right. This change has 1,355 right and refuses 300, all of dated objects, two of which are
among `main`'s 25: a fetch of objects with one value each.

**The differences from legend-engine.** Its fetch writes equal values once, though its query counts them all: a bug,
with a register row (`equal-values-of-a-fetched-list`). It answers a derived property that reads the list in a fetch,
which lite refuses. A `map` over the list gives it a value for a row that holds none (`null + '!'` is `!`), as
elsewhere.

**Not here.** A column that reads another property of an embedded object with such a list (`$p.box.label`) repeats the
object for each value, as on `main`. A list inside a `map` or a `filter` over a navigation to many
(`$p.friends->map(f|$f.tags->count())->sum()`) is refused, as on `main`. A list of a subclass read whole off the class
(`$x->subType(@Shop).tags->joinStrings(',')`) still has a row for each value, as on `main`; its count is refused on
both. `first()` of such a list gives a row for each value, as on `main` and in legend-engine.

**Tests.** `GatheredListTest`, `AggregateBehindAToOneTest` and `UnionSetsApartTest`, on DuckDB, H2 and SQLite.
