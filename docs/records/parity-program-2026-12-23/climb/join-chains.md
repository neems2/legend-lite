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
same columns of it, for the same navigations, share the join, so an `OR` of the sets' keys becomes one equality. Every condition above the stack, a
lifted join's or a navigation's own, meets the rows of all the sets, and must hold for its own sets' alone. A null key
sees to that where the condition compares it; where the key is filled in other sets' rows too, or the condition may hold
without it, the condition asks for the row's set (`StackJoins.ask`). A join that a set's own columns or
filter read stays in the set. An object of a stack is known by one set's columns together, and sets over one table also
by the set's number (`StackBuilder.keysBySet`): two of them may each have the table's row.

**What two reviews and a cross found.** The review of the first version found the last two of these: sets that share a
join and go on to people of their own, and a join that holds without its key. A cross of all the ways, written after it,
found a third, in an ordinary model: where the sets reach the people through link tables
of their own, a fetch and a filtered list joined both tables to a person side by side, and the person came back once for
each row of the other's. The person is there once for each way now, by its number, and a table joins its own way alone;
unless each table has one row at most, when side by side is exact (`CorrelatedSubselects.compositeStep`).

The second review found that a navigation from an inheritance whose sets read one table was refused: a row is every
set's there, so there is no number to ask for, and nothing asks now. Two navigations probed together found the last: a
join was shared, and a condition asked, before the other navigations were known. A set that goes through the shared
table for another navigation had its rows multiplied, and an object got people that are not its own. Every navigation's
joins are told first now (`StackJoins.reads`), and a join is shared by sets that go through it for the same ones.

`UnionSetsApartTest` keeps the cross, with a second navigation in every case, by the other set's way: 2,979 questions,
their answers worked out from the rows. `main` has 2,578 of them wrong.

**How it was compared.** 524 queries that no test asks, over 40 small models, on `main` (`a86bf8bc4c`), on this change
and on legend-engine 4.145.0: chains of two to four joins, both ways, behind another navigation, back to the same table,
through views, typed joins, an `Otherwise`, an `Inline`, included and extended sets, `~filter` and `~distinct` sets,
unions (over two tables, over one, with keys of two columns), inheritances and dated tables, as a column, a count, a
filter, an `exists`, a sort, a group, a graph, and with a condition that reads the object.

| | queries |
|---|---|
| refused on `main`, legend-engine's answer now | 88 |
| wrong on `main`, legend-engine's answer now | 52 |
| legend-engine's answer on both | 120 |
| refused on `main`, answered now, where legend-engine fails or is wrong | 80 |
| wrong on `main`, right now, where legend-engine fails or is wrong | 56 |
| the same answer on both, where legend-engine fails or is wrong | 103 |
| refused on both | 18 |
| legend-engine's answer on `main`, not now | 7 |

Five of the last seven are people of a union's sets that `main` mixed as legend-engine does, and are kept apart now. The
other two are one query: `Division.all(%2021-06-01)`, the count of a division whose unit has left. `main` counted the
unit of another date, 1, and legend-engine answers 1 for a count of nothing; lite answers 0, as everywhere (S22). No
other answer `main` had right is lost.

**The differences from legend-engine** are its bugs, each with a register row: `join-chain-emptiness`,
`join-chain-empty-row`, `inner-join-chain-navigated-on`, `union-navigation-by-set`, and S22 for the count of nothing.

**The SQL got smaller.** The lean SQL baseline's `union::biTemporal` goes from 5,474 to 3,521 characters on DuckDB and
from 10 subselects to 4; `union::multipleChainedJoins` and `inheritance::relational::multiJoins` shrink too, and nothing
grows. No row of the parity files moves.

**Not here.** Two ways a union still mixes, as on `main`, both where two sets lead to two sets of people of their own.
Where the sets, or the people, map the id the joins compare, a column gives an object the other set's person of the same
id, as legend-engine's does; the fetch is right. The people's side can be told apart only with a column more in each of
their sets, and that raised the size pins of five groups of the lean SQL baseline. The objects' side alone would be
neither answer: legend-engine's `testDeepUnionOperationWithNonTemporalAndNonUnionRoot` goes through both, twice, and
expects 8 rows where Pure has 2; one side apart gave 4. So the whole shape is as on `main`. Where the last join has a part that reads neither side's key
(`PERSON.OFFICE = OFFICE.ID or OFFICE.HQ = 1`), an object it holds for gets both sets' people in a column, as
legend-engine's does, and in the fetch too, where legend-engine's is right. That one needs the set's number on the
people's side as well.

A list of plain values that joins gather (`tags: @Person_Tag | TAG.NAME`), in a union, still multiplies its
set's rows: wrong on `main` today, and a cause of its own. A condition that reads the object two navigations down
(`$x.division.people->filter(y|$y.age > $x.age)`) is refused, as on `main`.

**Tests.** `JoinChainTest`, `DatedJoinChainTest`, `UnionOfChainedSetsTest`, `UnionOfPartingSetsTest`
and `UnionSetsApartTest`, on DuckDB, H2 and SQLite.
