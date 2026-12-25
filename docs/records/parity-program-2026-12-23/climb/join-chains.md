# A class property mapped through a chain of joins

**What was wrong.** Three things, each of which needs the others.

1. **A chain of three joins or more was refused.** `region: @InBook > @OfDesk > @InRegion` made every query of the class
   that reads `region` fail: "deep composite chains are not built here". Below another navigation, inside an `exists`, in
   a fetched list and in a model-to-model property a chain of two failed as well.
2. **The tables on the way had no date.** A table that keeps versions, in the middle of a chain, was joined with all of
   them. `Division.all(%2020-06-01)->project(~[c: v|$v.people->count()])` counted people of units that had left by then.
   A wrong answer on `main`, with no error.
3. **A set of a union came back once for each row on the way.** Where a union, a merge or an inheritance holds a set whose
   property goes through a chain to many (`people: @OfOffice > @InDept`), the chain's first table was joined into the
   set's own rows. An office of three departments was three offices, in every query of the union, also in one that reads
   its name alone, counted three times and fetched three times, each time with part of its people. A wrong answer on
   `main`, with no error.

**What changed.** The tables on the way join in one place that every navigation uses (`CorrelatedSubselects.reached`),
until the condition reads the object's own row. Each is read at the date of the property the chain leads to, else at the
date of the row it leaves from (`TemporalFrame.midTables`), which is what a direct join did already. In a stack of sets
the joins that only navigations read stand above the stack (`StackJoins`), each set giving the key it has for them, so a
stack is read as any set is: they join for the query that navigates, and nowhere else. Sets that join one table by the
same columns of it share the join, so an `OR` of the sets' keys becomes one equality. A join that a set's own columns or
filter read stays in the set.

**How it was compared.** 199 queries that no test asks, over eight small models, on `main`, on this change and on
legend-engine 4.145.0: chains of two to four joins, both ways, behind another navigation, back to the same table, through
views, typed joins, an `Otherwise`, an `Inline`, included and extended sets, `~filter` and `~distinct` sets, unions,
inheritances and dated tables, as a column, a count, a filter, an `exists`, a sort, a group and a graph.

| | queries |
|---|---|
| refused on `main`, legend-engine's answer now | 80 |
| wrong on `main`, legend-engine's answer now | 24 |
| legend-engine's answer on both | 30 |
| refused on `main`, answered now, where legend-engine fails or is wrong | 26 |
| answered on both, where legend-engine fails or is wrong | 28 |
| refused on both | 11 |

No answer `main` had right is lost.

**The differences from legend-engine** are three of its bugs, each with a register row: `join-chain-emptiness`,
`join-chain-empty-row`, `inner-join-chain-navigated-on`. The rest of the 26 and the 28 are counts of nothing (S22) and its
unions over a chain of joins, which mix the sets' rows.

**The SQL got smaller.** The lean SQL baseline's `union::biTemporal` goes from 5,474 to 3,521 characters on DuckDB and
from 10 subselects to 4; `union::multipleChainedJoins` and `inheritance::relational::multiJoins` shrink too, and nothing
grows. No row of the parity files moves.

**Not here.** A list of plain values that joins gather (`tags: @Person_Tag | TAG.NAME`), in a union, still multiplies its
set's rows. A count over a union whose sets have a key of several columns is matched back on any one of them. Both are
wrong on `main` today, and causes of their own.

**Tests.** `JoinChainTest`, `DatedJoinChainTest` and `UnionOfChainedSetsTest`, on DuckDB, H2 and SQLite.
