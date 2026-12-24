# `match` on an object read out of a document chooses by the type the document writes (2026-12-24)

Not yet signed off.

## The problem

A JSON column read through a `Binding` can hold objects of several classes, each writing its own in `@type`. Queries
choose between them with `match`:

```
$x.customer.address->match([ b: BillingAddress[1]  | $b.billAddress,
                             s: ShippingAddress[1] | $s.shipAddress ])
```

Lite refuses it: 14 of legend-engine's 156 semi-structured tests, the largest cause left that does not wait for lists in a
document (PR #486). Two things are missing. Nothing tells which class the object is, and lite's instance holds only the keys
of the class the property declares, so `billAddress` is nowhere.

**What legend-engine does**, by its source (`processMatch`) and a run of 2026-12-24 on arms for `Cash` and `Card`:

| the object writes | the arm taken |
|---|---|
| `Card`, or `Gold`, a subclass of `Card` | `Card`'s |
| `Coin`, a class no arm names | the `Any` arm, else an empty value |
| no `@type`; a full path (`nd::Card`); no object at all | the same: the `Any` arm, else an empty value |

An arm of the declared class itself takes an object only where it writes its `@type`. Arms are tried in order.

## The rulings it rests on

- Lite follows Pure; where legend-engine departs from it, the owner rules case by case (the upstream-fidelity tenet).
- The database computes every value; nothing is a new node where an existing one will do.
- It stands on PR #492 (the instance read out of a document) and on `typeName()` of such an object, built on it.

## The approach

1. **The choice** is the one lite already makes for a mapped row (`Substitution.discriminatedMatch`: ordered ifs, one
   test an arm). For a document's object the test is: its `@type` is the arm's class or one of its subclasses, by simple name.
2. **A subclass's properties.** The instance also holds, under a hidden name, the instance of each subclass over the same
   document, as it already holds its `typeName()`. An arm's `$b.billAddress` is a read of that one.

No new node and no new form of SQL. The arms return values, never objects, as in legend-engine.

**What it costs a query with no `match`: nothing in its SQL.** Tried in a throwaway build, with two subclasses added to the
test model: eight queries (a read, a filter, two joins, each over a table and over a union) gave the same SQL to the byte.
A key is written only where it is read. Planning does type the extra keys, a few milliseconds here, in one rough run.

## The question for the owner

**When no arm takes the object and there is no `Any` arm:**

- **A. Raise "match failure", as legend-pure does and as lite does for a mapped row. Recommended.** A type nobody
  expected is reported, not turned into a blank. It is a difference from legend-engine, with a register row, and 6 of the 14
  tests expect the blank: they stay different.
- **B. An empty value, as legend-engine.** All 14 can pass. Lite then has two rules for `match`, by where the object is
  stored.

Everything else in the table is followed as it is.

## What it will not do

- `match` on an element of a list: PR #486 first.
- `subType(@Card)` on a document's object. legend-engine reads the key and checks no type (run: an object with no
  `@type` answers its `card`), a rule of its own to decide.
- Read the type from any key but `@type`, which legend-engine fixes too.

## The proof

- The 14 tests: 8 pass and 6 are the ruled difference under A; all 14 under B.
- Every line of the table as a test on DuckDB, H2 and SQLite, over a table, a relation function, a join and a union.
- The SQL size pins do not move. Planning time is measured on a class of 100 subclasses before the review; if it shows,
  the subclasses' keys are written only for a set whose query has a `match`.

## Tier and landing

Tier 2, one pull request, after #492 and `typeName()` land.
