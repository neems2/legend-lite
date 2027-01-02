# `toOne()` of an object a record holds: the homework (2027-01-02)

What Pure, legend-engine and `main` each answer, and where `main`'s code drops the check. The design page it feeds:
`docs/designs/2027-01-02-to-one-of-an-object-a-record-holds.md`.

## What was asked, and of whom

- **Legend-engine 4.145.0, by its runner** (`bazel run //tools/engine-runner:testable -- <file> --testable=demo::S_<name> ...`):
  - `json-source.pure`: the eight lines of `use-cases/reviews-789`'s model `Mapped`, each fetched plainly and checked.
    A record with no `inner`. **Every one raises** ("Error instantiating property 'own' … Cannot cast a collection of
    size 0 to multiplicity [1]"), read or not, plain and checked alike. The fourth (`instanceOf` in a `map`) fails on
    legend-engine's own defect ("Not yet handled: boolean").
  - `json-column.pure`: a table's JSON column, row 1 with an address and row 2 with none, on H2. **None raises:**

    | Written | Row 1 | Row 2 |
    |---|---|---|
    | `address->toOne().name` | `A1` | no value |
    | `address->toOne()->map(a\|'x')` | `x` | `x` |
    | `address->toOne()->typeName()` | no value | no value |
    | `address.name` | `A1` | no value |
    | `address->map(a\|$a.name)->toOne()` | `A1` | no value |

  Both are register row S384 as ruled: Pure raises; legend-engine's SQL writes no check (`processNoOp`), and its
  Java raises.
- **`main` (f7c1b01d), by the ask tool,** DuckDB (`ask.sh <build> <file>`): the `lite-*.q` files.
  - `lite-json-source-lines.q`, a mapping's lines over a JSON source: a value read through `toOne()` raises, one or
    two steps past it, through a cast, and a class question of a class that has one under it; a constant through a
    `map` answers `x`; a `map` before the `toOne()` answers no value; own-class `instanceOf` and `match` are refused.
  - `lite-json-source-counts.q`: `kids->toOne().zip` and `inner->toOne().zip` in a line, of none, `[]`, a JSON null,
    one and two: all raise but one, rightly.
  - `lite-json-source-query.q`, a query's own reads of the source class: nothing raises. A value read through
    `toOne()` is the plain read's SQL; several kids give a row each; an own-class `match` gives its arm.
  - `lite-json-column.q`: nothing raises. A value is the plain read's SQL; a constant is `x`; several give a row each;
    an own-class `match` gives its arm; the class questions are refused (the guard, and the strict-read refusal).
  - `lite-tables.q`, ordinary tables: nothing raises. `$x.firm->toOne().legalName` is the plain read's SQL (a left
    join), `$x.addresses->toOne().street` a row each, a constant through a `map` is `x` with no join.
  - `lite-building-blocks.q`: what the design stands on answers today over a JSON column and a JSON source: the
    presence test of a held object (`isNotEmpty`), a list's `size`, and a branch of an `if` that is not taken, which
    raises nothing.

## Where the code drops it (`core/src/main/java/com/legend/`, read at f7c1b01d)

- **The type-checker keeps it:** `toOne` over a class navigation is a native call typed `[1]`. A `match` that one arm
  always takes is picked in `compiler/spec/MatchChecker` and substituted away in `compiler/spec/UserCallInliner`, so
  where the arm does not read its object the input and its `toOne` are gone before the resolver.
- **A line over a JSON source** (`resolver/SourceQueries.asHeld`): a value behind it becomes a held path whose step
  is marked ONE; `lowering/VariantShapes.readThrough` puts the raise in that value's own `CASE`. Nothing is written
  where no value is read.
- **A JSON column** (`SourceQueries.ofColumn`): returns the read as the program wrote it, and the path view
  (`resolver/Substitution`) looks through `toOne`. On the frame's road a column's to-one gets no ONE frame
  (`resolver/JsonSourceFrame`), its frame keeps only the rows where it is an object, and `readThrough` asks a
  document that is not a source's nothing.
- **A `map`** is inlined (`Substitution`), and a source typed `[1]` is applied as it is
  (`appliedWhereItHoldsAValue`, which writes `if(holds a value, applied)` only for a value that may be missing).
- **A value's own `toOne()`** over a store read is let through unchecked (`lowering/Coercions`).
- **The temporary guard** (`resolver/CorrelatedSubselects`: the last line of `ofANavigation`, `asksItsRowsFirst`,
  `declaredOne`) keeps a class question's answer only where it begins by a read of the object or every step is
  declared `[1]`; otherwise a later refusal fires. A `map`'s variable counts as an object that is there: its hole.

## Not established

H2 and SQLite were not asked. Legend-engine was not asked of several objects (`kids->toOne()`), nor of a `match`.
