# A join through a list that a JSON column holds (2026-12-31)

**Not signed off yet.** A draft for the user: the work it describes is built on a branch and lands only on their word.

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
   query are of one row, as legend-engine shares the join's node.

6. **Objects that may be fewer than the rows the join lands on take their own rows of the join**, what leaves one
   out inside them: a filter in the query (`$x.orders->filter(o|$o.quantity >= 100).id`), or the class's own set
   not being the whole relation (a `~filter` in its mapping, a view that filters). An item whose order is left out
   brings no row, and beside another read of the property the two multiply, as legend-engine joins a filtered
   property by a node of its own. It is the resolver's bundling of a chained hop (`OccurrenceBundling`), taken here
   whenever objects may be left out. Legend-engine itself fails on a class whose mapping filters, behind such a join
   ("SelectSQLQuery cannot be cast to Table"); lite answers it as it answers the query's filter.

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
explode, some columns), each a table's rows or a view's, where they were one table's or one view's; and objects
that may be fewer than such a slot's rows are bundled with it (point 6).

**A chain of plain joins stays as it is.** A filtered class, or a filtered read, behind `@A > @B` keeps a row for
each row of the chain's first join, in legend-engine (its runner, 2026-12-31) and in lite alike: there the filter
is on the last join alone. Only the exploded join, which is one join in legend-engine and two steps in lite, needs
point 6.

## What is refused, by name

| | |
|---|---|
| The table that holds the list declares no primary key, and the hop starts from it | legend-engine requires the key too |
| The table landed on declares no primary key, and a class is read through the join | the step to the class's set is by that key |
| A condition that explodes two lists of a row, side by side | legend-engine: "only one unique explode allowed in operation in join" |
| The function anywhere but a join's condition | legend-engine has no meaning for it there |
| The join in an association's mapping, to a class of several routes, to a class read through a view that renames its table's columns, from a set that groups, between a table and itself | not built; none is in legend-engine's tests |
| A filter that reads the row the property is read from (`$x.orders->filter(o|$o.id == $x.account)`) | it cannot go inside the join's rows |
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
Lite's own questions: `worked-answers/exploded-joins.txt` (34), the same on DuckDB and SQLite. The stress corpus's
two explode services over DuckDB documents and legend-engine's engine model test of the function
(`relational-semistructured-explode`) answer their own expected rows.

## Open, for the user

1. **Sign-off of the meaning** (once for each item, as legend-engine) and of the shape above.
2. Nothing else: no register row. The answers are legend-engine's, and Pure has no such function.
