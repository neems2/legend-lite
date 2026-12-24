# A document's to-many is a lateral slot of the set's row (2026-12-24)

Not yet signed off.

**In one line:** a property that is many elements of a JSON document (`body.legs`, read through a `Binding`) is read off
a join slot whose target is the row's own array: one row an element, joined left, and only where a query reads it.

## The problem

`$x.body.legs.venue` is one row a leg, and one row with no venue where there is no leg: legend-engine and the calculator
agree (`SD_Flatten`, `SD_FlattenLegs`). Lite refuses both. A set's pipeline has two slots today, a joined table's row
(`joinSlot`) and a joined class's (`legacyNavigate`). Each has a target that stands on its own; an array's elements
depend on the row.

## The rulings it rests on

The parity program (`2026-12-23-parity-program.md`): semi-structured mappings are in scope. The database does the work.
A gap is refused by name, never answered wrongly. It changes no ruling.

## The approach

1. `joinSlot` gets one overload, its target a function of the row, with no condition:
   `rel->joinSlot(~body_legs: {row | $row.DOC->get('legs')->toMany(@Variant)->flatten(~element)})`.
2. `legs` is `^Leg(hop = get($row.body_legs.element, 'hop')->to(@String), ...)`, an embedded instance over a slot, which
   the resolver reads already. Two keys of a leg read one slot, so they come from one element.
3. A slot no query reads is dropped, as today. One that is read is lowered as `LEFT JOIN LATERAL` over the unnested array,
   which the `Lowerer` already writes for a many-valued column.

The existing slots cannot do it: their target is typed, and lowered, without the row in scope. Not chosen: joining the
table to itself by its key (a set may have none, and the table is read twice); a list column exploded at the projection
(one such column a query, and two keys of a leg would cross).

## Which tests it turns

- **`SD_Flatten` and `SD_FlattenLegs`** (lane 4), and nothing else by itself.
- **Not `SD_Explode` or `SD_ExplodeAny`** (lane 2). There a leg that names no hop drops out (`SD-04`'s `HP-9`), while a
  document with no matching leg keeps one row. That is a left lateral join to the legs already joined, inner, to the hops,
  under the store's condition, and the hops are a mapped class. This slot, then a left join to the hops, would keep `HP-9`
  as an empty row, which is wrong. The two can share the lowering of 3; the explode needs a step of its own, in its own
  design.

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
