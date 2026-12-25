# What the rewriting needed: Pure's own rules, and the planner's (2026-12-25)

Asked by the coordinating session, for the second look at the model-to-model design. From steps 3 and 5: the code, and about
1,400 probe queries.

**In short.** Every rule that turns a query over the target class into one over the source is an equivalence in Pure, and
needs no check. Nearly every check and refusal is for one thing below it: **the planner reads a list as joined rows, not as a
value of its owner.** Where a list is a value (the plain values inside a JSON record), none of those checks was needed. `main`
has the fault with no model-to-model mapping in sight.

## Equivalences, with nothing else needed

| Rule | In Pure |
|---|---|
| the class's objects | the source's, kept by `~filter`, each made into an object |
| a property of an object a set makes | its line, over the object it is made from |
| a filter, sort, cut, column, group, constraint over such objects | the same, over the source, with the line in it |
| a target set's `~filter` | a filter of the objects given to it |
| several lines, or a union whose members keep one object | the lists put together (`concatenate`) |
| `exists`, `forAll`, `isEmpty`, `size`, `contains` of lists put together | asked of each list, the answers joined |
| an explosion | a map from each source object to its list's elements |
| a merge | the first source's objects, each with the one of the other source its condition finds |
| a condition on the owner alone, over a list | the list, or nothing |
| a document's `@type` | a property of the record |

## Checks and refusals the planner made necessary

| What Pure has | What the planner has | What the rewriting had to add |
|---|---|---|
| an object that is not there: whatever is computed of it is nothing | a joined row of nulls, of which `x + '!'` is `'!'` and a count is 1 | a test that it is there, by its key, around every computed value (`there`, `any`, `hasKey`, `ofOneThere`, `Plain.when`) |
| a list | a row for each value | refusals of anything asked of the values together but a few reductions (`aRowForEachValue`, `aManyBehindAOne`, `severalSteps`) |
| two lists | every pair of their rows | a refusal (`refuseSeveralLists`), and of two such columns |
| an answer for no values: `''`, 0, true, false | null | `orOfNone`, `zero`, `sumsWhatMayBeNone` |
| a list by what its objects and their owner say together | a child's query that is given the join's condition alone | a refusal, or the owner's part moved out (`OwnerConditions`) |
| an object in a list twice | one row | numbered rows, one a member (`branched`), beside `concatenate` for records: two mechanisms for one rule |
| a list's order | none | the places that `DataSources` carries |
| a value, wherever it is computed | a value of the row, or a join's: told apart by what the expression starts with | `rowValue`, `inTheRow`, `hop`, and "a child whose value does not start at a navigation" |

Two more are neither. **An object chosen by an `if` between two sets** is refused because the rewriting has no value for "an
object of one of these sets"; Pure's own rule would do (`concatenate` of each side, kept by its condition). **A query's own
column with a row for each object, and `==` asking whether one of many is it,** are legend-engine's rules, not Pure's.

## The same fault on `main`, over tables

`s::F.all()->project(~[n: r|$r.name, a: r|...])`; F has two staff, G has none. `main` at a56b6101, DuckDB:

| `a` | Pure | `main` |
|---|---|---|
| `$r.emps->map(e\|$e.full + '!')->joinStrings(',')` | `x!,y!` and `''` | `x!,y!` and null |
| `$r.emps->map(e\|$e.full + '!')->isEmpty()` | false; true | **false, false; false** |
| `$r.emps->map(e\|$e.full + '!')->contains('x!')` | true; false | **false, true; false** |
| staff's and pets' names, each with `'!'`, put together, `->joinStrings(',')` | `x!,y!,p!,q!`; `''` | **four rows for F, a pair each; `!,!` for G** |
| the same, `->size()` | 4; 0 | **2, four times; 2** |

The first is right but for the value of none, because it is asked in a query of its own; the second is asked of each joined
row:

```sql
LEFT JOIN (SELECT FID, STRING_AGG(concat(FULLN, '!'), ',') AS agg_0 FROM E GROUP BY FID) AS t2 ON t0.ID = t2.FID   -- joinStrings
SELECT t0.NAME, concat(t1.FULLN, '!') IS NULL FROM F AS t0 LEFT JOIN E AS t1 ON t0.ID = t1.FID                       -- isEmpty
```

#604 (0cf6d5bf5b) answers the last two rows the same way for a class mapped in Pure, where `main` refuses. "Pure" is what the
language says; legend-engine was not asked. The probes and their answers are in `what-the-rewriting-needed/`.

## What the record's half shows

`RecordReads` splits a record's reads in two. Plain values are taken off the record as a list in hand, and what is asked of
them needed none of the checks above. The objects are rows, and brought them all back. So the split is a sign, not a cure.

A list that is a value of its owner's row (an array of objects gathered in a query of its own, as `joinStrings` of one list
already is) would make every row of the second table go, for tables and records alike, and a join would be an optimization for
the shapes where it gives the same rows. What I have not measured: its cost on large tables, and what H2 and SQLite can write.
