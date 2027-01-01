# A join through a list that a JSON column holds (2026-12-31)

**Signed off:** the user, 2027-01-01: "Okay I'll take all your recommendations" (asked: "Do you sign off the design page for joins
through a JSON list, rule `typeName()` as lite's answer in every edition, and accept the two `match` answers moving
to Pure's, so that pull request #789 (JSON columns) merges into main once its whole-diff review passes?")

## The problem

A block's document lists what the block is made of:

    Blocks:  1 | a1 | {"relatedEntities": [{"tag": "trade", "tagId": "t1"}, {"tag": "order", "tagId": "o1"}]}
    Orders:  o1 | 100

People join through that list. Legend-engine has a function for it, written in a store's join:

    Join Block_Order(
      extractFromSemiStructured(explodeSemiStructured(Blocks.BLOCKDATA, 'relatedEntities', 'SEMISTRUCTURED'), 'tag', 'VARCHAR') = 'order'
      and extractFromSemiStructured(explodeSemiStructured(Blocks.BLOCKDATA, 'relatedEntities', 'SEMISTRUCTURED'), 'tagId', 'VARCHAR') = Orders.ID)

and a class's mapping takes the join like any other: `orders[Order]: [db]@Block_Order`, `block[Block]: [db]@Block_Order`,
`account: [db]@Block_Order | Blocks.ACCOUNT`, `trades: [db]@Block_Order > [db]@Block_Trade | Trades.ID`.

Lite refuses the function ("unknown function 'explodeSemiStructured'"). It stops 17 of legend-engine's 156 JSON column
tests, and four services of the stress corpus.

## What it means

**The join's rows are a block, one item of its list, and an order, wherever the condition holds of the three.** So:

| | |
|---|---|
| A block is joined to an order **once for each item that names it** | a list that names `o2` twice joins the block to `o2` twice |
| An item that finds no row brings none | the `trade` item above, and an order the table has not |
| A block whose list is empty, or that has none, stays | alone, as any row a left join finds nothing for |
| From the order's side, the same rows read the other way | `o1` is in every block that an item names it in |
| A list that an item of a list holds is exploded in turn | `explodeSemiStructured(explodeSemiStructured(Firms.DETAILS, 'divisions', …), 'teams', …)` |

This is legend-engine's answer, read from its runner (4.145.0, 2026-12-31): a block whose list names `o2` twice answers
`o2, o1, o2`. It is not "the orders that some item names", which would join each pair once.

## How lite writes it

Legend-engine's shape, said with what the mapping normalizer already has. No new kind of step, no new SQL node:

1. **The rows of the table that holds the list, exploded**: `rows->lateral(row | items(row)->flatten(~exploded0))`, one
   `lateral` a nested list. `lateral` and `flatten` are the relation functions a query can write today.
2. **The join's condition is read over those rows**: each `explodeSemiStructured(...)` in it is the column `exploded0`.
3. **A hop to the table that holds the list** (order to block) lands on the exploded rows, by the condition.
4. **A hop from it** (block to order) lands on the other table's rows paired with the exploded rows that the
   condition holds of (an inner join), by the holding table's primary key.
5. **A class read through the join** is that hop, then a step to the class's own set by the key of the table landed
   on. The hop is the same slot that a value read through the join uses, so `account` and `block.id` read in one
   query are of one row, as legend-engine shares the join's node. That holds where the class with the line is the
   one asked, or is reached by an association; behind another class's property (`$x.blocks.one.q` beside
   `$x.blocks.ids`) the two reads multiply, as two reads through any chain of two joins do on `main`.

6. **A read that the query filters takes its own rows of the join**, the filter inside them
   (`$x.orders->filter(o|$o.quantity >= 100).id`): an item whose order the filter drops brings no row, and beside
   another read of the property the two multiply, as legend-engine joins a filtered property by a node of its own.
   The same holds where an association leads to the class (`$x.bs.orders->filter(...)`): its route takes the same
   decision (`AssociationJoins`), so both routes give the same rows.
   It is the resolver's bundling of a chained hop (`OccurrenceBundling`), taken here for the join's own two steps
   and nothing else. The resolver does not work out which steps those are: the normalizer, which writes them,
   says so on the second (`TypedNavigate.sameRowAs`, the slot whose rows the step makes instances of), and it
   writes that step only to a set that makes its instances of those rows as they are (below). A join that goes
   on from there is a join like any other.

Everything after the hop is the chained-join machinery as it is: a second join after it, a filter, `exists`, `size`, an
aggregate, a fetched tree. A table and a view alike (legend-engine's tests read views).

    SELECT t0.ID, t7.ID
    FROM Blocks AS t0
    LEFT OUTER JOIN (
      SELECT t1.ID, t5.ID AS of_ID
      FROM Orders AS t1
      JOIN (SELECT * FROM Blocks AS t2 CROSS JOIN LATERAL (SELECT UNNEST(<the list>) AS exploded0) AS t4) AS t5
        ON (t5.exploded0 ->> 'tag') = 'order' AND (t5.exploded0 ->> 'tagId') = t1.ID
    ) AS t6 ON t0.ID = t6.of_ID
    LEFT OUTER JOIN Orders AS t7 ON t6.ID = t7.ID

**Why not "is there an item that names it"** (`exists` over the list, in the join's condition): it was built first and
measured. It answers each pair once, where legend-engine answers once an item; and a database can only run it as a
loop over every pair of rows: 20,000 blocks against 20,000 orders took 322 seconds. The shape above takes 5.

**The resolver learns two things:** the rows a join slot lands on may be made of whole relations (a pairing, an
explode, some columns), each a table's rows or a view's, where they were one table's or one view's; and a filtered
read of a step that the normalizer marked as its slot's own is bundled with the slot (point 6).

**One join written as two steps, and what that asked for.** Legend-engine has one join here. Lite's two steps are
one join only while the second finds an instance for every row of the first, so the normalizer checks, from the
mapping, the set of the class and writes the step to that set by its id: the one the line names, else the one of
the class's default id, where that is a set of the class or of one below it; else the class's root, as the line's
mapping sees them (how a line through any join finds its set). The id written names a set of the class, so the set
checked is the set read, whatever mapping the query is asked through. It must be a relational set
whose main table is the very table or view the join lands on (the same definition, by whatever store or spelling
each names it), with no `~filter`, `~distinct`, `~groupBy` and no set it extends. Any other is refused by name. The
mark is a component of the step, and every copy of a step carries it. Six independent looks before any pull
request (2026-12-31) each found a fault in an earlier form: three that had the resolver tell the second step, and
the set's rows, from the shapes of typed relations (a table named through an included store, a view, a join of a
table to itself by a column of one name); then a copy of the step that dropped the mark; and three times a check
that read one set where the step went to another (an operation, a set of the default id beside a root, a root of
the mapping the query is asked through, an id that names another class's set). Two rules hold now: a fact the normalizer has is carried, never worked out
again; and what is checked is named on what is written, never looked up twice.

**Whose rows the hop is written into.** The hop is a slot of the rows of the set its line is written in, and it
finds a row once for each item. That is right where the slot is joined only for a read that takes it, which is how
the resolver reads a set whose rows are each one of its objects. So the normalizer writes the hop into three kinds of
rows, and refuses any other by name: a view's own rows; the rows beneath a set's grouping, which the grouping folds;
and the rows of a set that neither groups nor is distinct. A `~distinct` set is distinct by its lines' slots, so it
would hold an object for each item. A stack is the other reader that joins every slot: where a set's rows are
stacked with another's (the members of a union or of an inheritance, the sets a property's routes go to), the
resolver's one stack builder reads each row of an arm as one object, and it refuses an arm whose rows are made
through such a join. The refusal is there because only there is every stacking known: an operation may be written in
a mapping that includes the set's, and a property's routes are another set's lines.

**A `~distinct` set has a second reader of the same kind.** The resolver joins what a query reads of the set beneath the
set's DISTINCT, the joins of a class the set goes to among them, and that DISTINCT tells the set's rows apart by the
rows its lines join. The rows of a table differ by its key; the items of a list have nothing that tells two equal ones
apart, so an item a list names twice would be read once. So where the resolver puts a line's joined rows into the set's
DISTINCT (`Pipelines.walk`), it refuses rows made through a join that explodes a list, whoever brought the join in: the
class the set goes to, or a plain view one of its lines lands on. Rows that a grouping or a DISTINCT beneath has already
made to differ are taken. A line that is an expression over such a view's column (`w: concat('a', @X_W | W.OID)`) is not
refused, and answers as it does over an ordinary join: the set is distinct by the expression's value, not by the rows it
read, so two equal items give one row (`exploded-owners`, VPE). The normalizer's refusal of the set's own hop stays
beside it: a query's filter through the set's own line, and the set's `(INNER)` filter, do not reach that place (the
resolver fails on them earlier, in other words).

**A view's own `~distinct` is another thing, and answers:** it is distinct over the view's columns, as the view says,
so a `~distinct` view over `OID: @Block_Order | Orders.ID` folds the order named twice to one row. The two are told
apart by what the normalizer wrote, not by a shape: a set's DISTINCT names its lines' slots, a view's names its
columns.

**Each exploded row could carry its item's place in the list instead, and was built so once.** It answers the
`~distinct` set (`o2, o1, o2`; a grouped sum 120; a count 3), but every join through a list then asks the database
for the place, which three of lite's dialects do not write inside a join (Trino and ClickHouse refused the whole
feature, MariaDB was sent a statement it cannot run). Taken out: the refusal above costs one rare shape, the place
cost three databases. What needs neither is the set's DISTINCT over its own values with a class's lines joined
above it, which is how legend-engine writes a distinct set and is a piece of its own, for every join: `FOLLOW-UPS.md`
has what legend-engine's runner answers there, and where lite answers otherwise today.

**A chain of joins stays as it is.** A filtered class, or a filtered read, behind `@A > @B` keeps a row for each row
of the chain's first join, in legend-engine (its runner, 2026-12-31) and in lite alike: there the filter is on the
last join alone. That holds where the first join explodes a list too (`prods: @Block_Order > @Order_Product`,
legend-engine's runner again): each item's order keeps its row, with its product or none, and a filter on the
products empties a cell and drops no row. Only the exploded join itself, which is one join in legend-engine and two
steps in lite, needs point 6.

## What is refused, by name

| | |
|---|---|
| The table that holds the list declares no primary key, and the hop starts from it | legend-engine requires the key too |
| The table landed on declares no primary key, and a class is read through the join | the step to the class's set is by that key |
| A condition that explodes two lists of a row, side by side | legend-engine: "only one unique explode allowed in operation in join" |
| The function anywhere but a join's condition | legend-engine has no meaning for it there |
| The join in an association's mapping, to a class of several routes, to a class read through a view that renames its table's columns, between a table and itself | not built; none is in legend-engine's tests |
| The join taken from a `~distinct` set (by a line, an expression or its filter), or to a class from a `~groupBy` set | the hop is a slot of the owner's rows: a distinct set would be distinct by the items, one object for each, and a grouped set's class line is read from the groups. A `~distinct` set is refused whole, a grouped set's property where it is read. A value beneath the grouping answers (`s: sum(@Block_Order \| Orders.QUANTITY)`). Legend-engine was not asked |
| The join read through a `~distinct` set that does not write it. The set goes to a class by an ordinary join, that class's line takes this one, and a query reads through both as rows (`x\|$x.blocks.ids`, `x\|$x.blocks.one.q`, a filter of them, a `groupBy` over them). Or a value's line of the set lands on a plain view with such a column (an expression over that column answers, the set distinct by its value) | the joined rows stand beneath the set's DISTINCT, and the exploded rows carry nothing that tells one item from another, so an item a list names twice would be read once (`o2, o1` for `o2, o1, o2`; a grouped sum 110 for 120; a count 2 for 3). Refused by the resolver where it puts the rows beneath the DISTINCT, at the query that reads so (every query of a set whose value's line lands on such a view: a distinct set joins each value's line whatever is read); one value a row (`->size()`, `->sum()`) and a graph fetch through the class answer, and so does the same query of a set that is not distinct. A `~distinct` view answers. Legend-engine was not asked |
| The join anywhere in the rows of a set that is stacked with another: a member of an operation (a union or an inheritance of several sets), in its mapping or in one that includes it; a set a property goes to by several routes | a stack joins every slot of its arms, so an object would be read once for each item (`Block.all()->size()` answered 10 for 6, the property never read). Refused by the resolver where the stack is built, at the first query that reaches it; the same set read alone answers, and so does an inheritance of one set. Legend-engine was not asked |
| A filter that reads the row the property is read from (`$x.orders->filter(o|$o.id == $x.account)`) | it cannot go inside the join's rows |
| A class whose set is not the plain set over the table or view the join lands on: a `~filter` in its mapping, `~distinct`, `~groupBy`, a set that extends another, a set over another view or table, an operation (a union or an inheritance of sets) | shared, the hop would keep a row for an item whose object the set leaves out. Legend-engine fails on these too (its runner: "SelectSQLQuery cannot be cast to Table" for a filter, a SQL error for `~distinct`). The property's line is refused, so every read of it; the other direction answers |
| A class with no set in the line's mapping or one it includes (its set is in a mapping that includes the line's) | the normalizer writes the line in its own mapping and cannot see which set the step will go to, so it cannot check it. Lite answers the same line through a plain join. Nothing of legend-engine's reads this through an exploded join |
| A class behind another join and then this one (`blocks[Block]: @Order_Product > @Block_Order`) | not built: the resolver reads one hop before a step to a class, not two. A value behind the same joins answers |

## What it costs, and what is left

- **One more keyed join for a class read through the join** (`t7` above): the pairing already has the order's row,
  and the step to the class's set joins it again by its key. A keyed join; the SQL is not the leanest it could be.
  Removing it means a navigation that lands on a set's rows paired with another relation, which every reader of a
  navigation in the resolver would have to learn: a larger piece, for later if it is ever wanted.
- **H2**: lite's H2 dialect places no `UNNEST` in a `FROM` yet; every such query is refused there by name.

## Measured

Legend-engine's JSON column tests: 91 -> **107 of 156**, none lost. Of the 17 that `explodeSemiStructured` stopped,
15 pass; the 2 left: a list declared `[1..*]` that is empty raises in lite as Pure does (the pending question of
legend-engine's SQL answering otherwise than Pure), and `parseJson` in a line through a join. One more test passes
by the way: legend-engine's helper reads an empty cell and the text `null` alike, and lite's harness now does.
20,000 blocks against 20,000 orders: 5 seconds.
Lite's own questions: `worked-answers/exploded-joins.txt` (52), the same on DuckDB and SQLite. The stress corpus's
two explode services over DuckDB documents and legend-engine's engine model test of the function
(`relational-semistructured-explode`) answer their own expected rows.

## Open, for the user

1. **Sign-off of the meaning** (once for each item, as legend-engine) and of the shape above.
2. Nothing else: no register row. The answers are legend-engine's, and Pure has no such function.
