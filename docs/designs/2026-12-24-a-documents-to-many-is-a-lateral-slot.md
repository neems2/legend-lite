# A document's to-many is a lateral slot of the set's row (2026-12-24)

Not yet signed off.

**In one line:** a join slot's target may be any relation made from the set's own row, joined left and only where a query
reads it. A document's to-many (`body.legs`, read through a `Binding`) is one such target: one row an element.

## The problem

`$x.body.legs.venue` is one row a leg, and one row with no venue where there is no leg: legend-engine and the calculator
agree (`SD_Flatten`, `SD_FlattenLegs`). Lite refuses both. A set's pipeline has two slots today, a joined table's row
(`joinSlot`) and a joined class's (`legacyNavigate`). Each has a target that stands on its own; an array's elements
depend on the row.

## The rulings it rests on

The parity program (`2026-12-23-parity-program.md`): semi-structured mappings are in scope. The database does the work.
A gap is refused by name, never answered wrongly. It changes no ruling.

## The approach

1. `joinSlot` gets one overload, its target a function of the row that answers a relation, with no condition:
   `rel->joinSlot(~body_legs: {row | $row.DOC->get('legs')->toMany(@Variant)->flatten(~element)})`.
2. `legs` is `^Leg(hop = get($row.body_legs.element, 'hop')->to(@String), ...)`, an embedded instance over a slot, which
   the resolver reads already. Two keys of a leg read one slot, so they come from one element.
3. A slot no query reads is dropped, as today. One that is read is lowered as `LEFT JOIN LATERAL` over the relation. The
   `Lowerer` writes both halves today: a left lateral for a many-valued column, and a relation made from the row for the
   relation function `lateral`, which joins it `CROSS`.

The existing slots cannot do it: their target is typed, and lowered, without the row in scope. Not chosen: joining the
table to itself by its key (a set may have none, and the table is read twice); a list column exploded at the projection
(one such column a query, and two keys of a leg would cross).

## Which tests it turns

- **`SD_Flatten` and `SD_FlattenLegs`**, by the pull request this page is for (lane 4).
- **`SD_Explode`** (lane 2), next, by the same slot with a longer target and no second design. The legs are joined inner
  to the hops inside the function, under the store's condition, so a leg that names no hop drops out (`SD-04`'s `HP-9`),
  and the left join outside keeps a document with no match:
  `{row | <the legs>->join(<the hops' rows>, JoinKind.INNER, {l, h | $l.element->get('hop')->to(@String) == $h.HOP_ID})}`.
  Run on DuckDB through today's `lateral`: `HP-9` drops out, `HP-4` and `HP-5` are joined. What the explode adds is where
  it is written, from the store's join, and that the hops are a mapped class.
- **`SD_ExplodeAny`** (lane 2) asks whether there is any hop, not for one row a hop. It needs the same target read under an
  `EXISTS`, one more arm, which this page's pull request does not build.

## What it will not do

- **A graph fetch** of `body { legs { ... } }` is refused by name, today and after this.
- A leg used other than as a projected column's path (`isEmpty`, `exists`, `count`, `sum`, a filter on it), and a leg's
  own to-many: refused by name.
- **H2** has no `LATERAL`, so `SJ_Flatten` and `SJ_FlattenLegs` stay refused there, by name.

## The proof

The two tests, checked against the calculator and legend-engine. On DuckDB: a null document, an absent array, an empty
one, a null element, and two arrays of one document (which multiply, as two joins do). On every other database, the right
answer or a refusal by name. No SQL of a query that reads no such property changes.

## Tier and landing

Tier 2: the checker's overload, the resolver's slot, one lowering arm. One pull request, after the Binding's keys.
