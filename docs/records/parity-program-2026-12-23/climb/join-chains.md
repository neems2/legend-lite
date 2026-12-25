# A class property mapped through a chain of joins

**What was wrong.** Five things. The first three need each other: each alone loses answers.

1. **A chain of three joins or more was refused.** `region: @InBook > @OfDesk > @InRegion` made every query of the class
   that reads `region` fail: "deep composite chains are not built here". Below another navigation, inside an `exists`, in
   a fetched list and in a model-to-model property a chain of two failed as well.
2. **The tables on the way had no date.** A table that keeps versions, in the middle of a chain, was joined with all of
   them. `Division.all(%2020-06-01)->project(~[c: v|$v.people->count()])` counted people of units that had left by then.
   A wrong answer on `main`, with no error.
3. **A set of a union came back once for each row on the way.** Where a union or an inheritance holds a set whose
   property goes through a chain to many (`people: @OfOffice > @InDept`), the chain's first table was joined into the
   set's own rows. An office of three departments was three offices, in every query of the union, also in one that reads
   its name alone, counted three times and fetched three times, each time with part of its people. A wrong answer on
   `main`, with no error.
4. **A union's object was not known by its set's own key.** A count is grouped by the object and matched back to it. The
   sets' key columns were matched each on its own, so a key of two columns matched any object that shares one of them:
   three stalls, `(1,1)`, `(1,2)` and `(2,1)`, had eight rows of counts. Sets with differently named keys, and in a
   filter two sets over one table, were refused.
5. **A condition on the people that reads the object** (`$x.people->filter(p|$p.name != $x.name)->size()`) gave SQL no
   database takes when `people` goes through a chain, and in a filter (`->filter(x|...->size() > 0)`) it was dropped
   without a word, on any class: a wrong answer on `main`.

**What changed.** The tables on the way join in one place that every navigation uses (`CorrelatedSubselects.reached`),
until the condition reads the object's own row. Each is read at the date of the property the chain leads to, else at the
date of the row it leaves from (`TemporalFrame.midTables`), which is what a direct join did already. In a stack of sets
the joins that only navigations read stand above the stack (`StackJoins`), each set giving the key it has for them, so a
stack is read as any set is: they join for the query that navigates, and nowhere else. Sets that join one table by the
same columns of it, and go on from it in the same way, share the join, so an `OR` of the sets' keys becomes one equality.
A join that may hold without its set's key asks for the set's number too (the review's two findings: without them an
object got another set's people). A join that a set's own columns or
filter read stays in the set. An object of a stack is known by one set's columns together, and sets over one table also
by the set's number (`StackBuilder.keysBySet`): two of them may each have the table's row.

**How it was compared.** 455 queries that no test asks, over 33 small models, on `main` (`a86bf8bc4c`), on this change
and on legend-engine 4.145.0: chains of two to four joins, both ways, behind another navigation, back to the same table,
through views, typed joins, an `Otherwise`, an `Inline`, included and extended sets, `~filter` and `~distinct` sets,
unions (over two tables, over one, with keys of two columns), inheritances and dated tables, as a column, a count, a
filter, an `exists`, a sort, a group, a graph, and with a condition that reads the object.

| | queries |
|---|---|
| refused on `main`, legend-engine's answer now | 88 |
| wrong on `main`, legend-engine's answer now | 39 |
| legend-engine's answer on both | 103 |
| refused on `main`, answered now, where legend-engine fails or is wrong | 78 |
| wrong on `main`, right now, where legend-engine fails or is wrong | 33 |
| the same answer on both, where legend-engine fails or is wrong | 94 |
| refused on both | 18 |
| legend-engine's number on `main`, not now | 2 |

The last two are one query: `Division.all(%2021-06-01)`, the count of a division whose unit has left. `main` counted the
unit of another date, 1, and legend-engine answers 1 for a count of nothing; lite answers 0, as everywhere (S22). No
other answer `main` had is lost.

**The differences from legend-engine** are its bugs, each with a register row: `join-chain-emptiness`,
`join-chain-empty-row`, `inner-join-chain-navigated-on`, `union-navigation-by-set`, and S22 for the count of nothing.

**The SQL got smaller.** The lean SQL baseline's `union::biTemporal` goes from 5,474 to 3,521 characters on DuckDB and
from 10 subselects to 4; `union::multipleChainedJoins` and `inheritance::relational::multiJoins` shrink too, and nothing
grows. No row of the parity files moves.

**Not here.** Two ways a union still mixes its sets, on `main` too, both as legend-engine's columns do: sets that reach
the people by one join and map `id` (the stack's keys follow legend-engine's there), and a last join that holds without
the set's key. A list of plain values that joins gather (`tags: @Person_Tag | TAG.NAME`), in a union, still multiplies its
set's rows: wrong on `main` today, and a cause of its own. A condition that reads the object two navigations down
(`$x.division.people->filter(y|$y.age > $x.age)`) is refused, as on `main`.

**Tests.** `JoinChainTest`, `DatedJoinChainTest`, `UnionOfChainedSetsTest` and `UnionOfPartingSetsTest`, on DuckDB, H2 and SQLite.
