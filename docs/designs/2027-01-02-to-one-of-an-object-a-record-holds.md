# `toOne()` of an object a record holds raises by itself, whether or not the object is read (2027-01-02)

Not yet signed off.

The user put this after the big pieces of model to model (2027-01-01: "Let's land this and add for the next session to
look closely and carefully"; "let's do the other big chunky pieces of work before we revist toOne"). It is a new
mechanism: this page first, then the build.

## The problem

`toOne()` says "exactly one". Pure raises where there is none, or several ("Cannot cast a collection of size 0 to
multiplicity [1]"). Lite raises in one case only: a value read through it, in a mapping's line over a JSON source.
Everywhere else an object that is not there goes through unnoticed.

A record with no `inner` (`inner: Mid[0..1]`), and one whose `kids` are two. Legend-engine 4.145.0 was asked by its
runner and `main` by the ask tool, 2027-01-02; the files and the answers are in
`docs/records/parity-program-2026-12-23/model-to-model/to-one/`. Bold is wrong.

| Written | Pure | legend-engine, JSON source (its Java) | legend-engine, JSON column (its SQL) | `main`, a line over a JSON source | `main`, a query over a JSON source | `main`, a JSON column |
|---|---|---|---|---|---|---|
| `inner->toOne().zip` | raises | raises | no value | raises | **no value** | **no value** |
| `inner->toOne()->map(k\|'x')` | raises | raises | `x` | **`x`** | **`x`** | **`x`** |
| `inner->toOne()->map(i\|$i->typeName())` | raises | raises | not asked | **`Mid`** | not asked | **`Address`** |
| `inner->map(i\|$i.zip)->toOne()` | raises | raises | no value | **no value** | **no value** | **no value** |
| `inner->toOne()->match([a: Mid[1]\|'own'])` | raises | not asked | not asked | refused | **`own`** | **`own`** |
| `kids->toOne().zip`, two kids | raises | not asked | not asked | raises | **a row each** | **a row each** |

Legend-engine raises for the whole query in a checked fetch too: it writes no defect for it.

Because the raise hangs on a read, the JSON column pieces (#789) needed a guard that refuses every class question
whose answer reads nothing of the object (`CorrelatedSubselects`: the last line of `ofANavigation`,
`asksItsRowsFirst`, `declaredOne`). It failed three reviews, it is temporary, and it has a hole: a `map`'s variable
counts as an object that is there, which is the `Mid` and the `Address` above.

Why `main` answers so (read 2027-01-02; the record's README has the places): the type-checker keeps `toOne()` as a
call typed `[1]`, and then each road drops it in its own way. A line over a JSON source marks the step ONE, and only
the read of a value through that step checks. A JSON column returns the read "as the program wrote it" and looks
through `toOne()`. A `map` is inlined, and a source typed `[1]` is applied as it is. A `match` that one arm always
takes is picked before the resolver, and its input goes with it.

## The rulings it rests on

- **Register row S384**, `toOne()` of an empty collection: lite raises Pure's error, in the database; in
  legend-engine's edition a `toOne()` inside a store query is the database's own answer (`toOneAsTheDatabase`), and
  outside one it is Pure's, which raises, as legend-engine's Java does. So this page adds **no new difference**: the
  bold cells are faults against a row already ruled, and legend-engine's two columns above are that row's two halves.
- **The upstream-fidelity tenet:** the database's native answer is never taken for "a NULL where Pure raises".
- **Tenet 1 of the six:** the database computes the raise; nothing is counted in Java.
- **"A function is not applied to no value"** (the user, 2026-11-28: "Yes fix all map family"): the resolver already
  writes `if(the source holds a value, the function applied)` for a value that may be missing. This is the same `if`
  with a raise where that one answers nothing.

## The approach

**One rule: what is worked out of an object that `toOne()` holds is answered only where there is exactly one; where
there is not, the database raises.**

**One place:** the resolver's first pass over a query or a line (`castsAsFilters`, where a class question of a held
object is answered today), before any step that looks through `toOne()`. For the smallest expression that gives a
value and holds a `toOne()` of an object a record holds, it writes

```
if(<there is exactly one>, <the expression, its object now known to be one>, <raise>)
```

- **The expression** is a read or a way of reads through it, a `map` over it, a class question (`typeName`,
  `instanceOf`), a read through a cast, a `match`. For a value's own `toOne()` (`inner->map(i|$i.zip)->toOne()`) it is
  the `toOne()` itself.
- **The test** is one that `main` already plans over both a JSON source and a JSON column: the object is there
  (`isNotEmpty`), and for a list, it has one item (`size`). **The raise** is the existing record
  (`SIZE_NOT_MULTIPLICITY`), typed as the expression.
- **It stands where the expression stands,** so a branch of an `if` that is not taken raises nothing, as in Pure
  (`main` already answers so for the raise it has).
- **One change before the resolver:** where the type-checker picks the one arm a `match` always takes and the arm
  does not read its object, the input is kept (the arm as a `map` over it), so the rule sees its `toOne()`.

**What goes:** the guard and its hole; the raise that a value's read makes today, which the `if` now stands before,
so a value is checked once; the `@@wrong` marks of `use-cases/reviews-789` for `toOne()`. Own-class `typeName`,
`instanceOf` and `match`, which the guard refuses, answer.

**Editions:** lite's and Pure's raise everywhere above. Legend-engine's raises over a JSON source, as its Java does,
and over a JSON column keeps the database's answer, as it does today (S384).

**Cost in SQL:** one `CASE` for each such expression. No join and no second read: the test reads the same JSON value
on the same row.

## What it will not do

- **Ordinary tables.** `$x.firm->toOne().legalName` with no firm answers no value on `main`, and
  `$x.addresses->toOne().street` a row for each address (`DIFFERENCES_FROM_LEGEND_ENGINE.md` section 5: "lite lets a
  row's value through unchecked"; `FOLLOW-UPS.md` lists both as faults). The same rule holds there, but its test is a
  join where nothing of the object is read, and it moves many recorded answers: a piece of its own.
- **An object's own line** (`inner: $src.inner->toOne()`, filling a property of a class): as today, where the fetch
  of that object checks.
- **The form with a message** (`toOne(values, message)`), and `first()` and `at(n)`, which are not `toOne()`.

## The proof

- **A suite file, `use-cases/to-one-of-a-held-object`:** every form of the table, over a line and a query of a JSON
  source, and a query and a line of a JSON column; of none, one, several, a JSON null and `[]`; alone, in a branch
  not taken, in a filter, in a sort and in a checked fetch; on DuckDB, H2 and SQLite. Each JSON source question is
  put to legend-engine's runner too.
- **The recorded answers that move,** each listed in the pull request for the user: the marked wrong answers become
  raises, and the guard's refusals become answers. No other answer of `main` moves (`suite.py changes`).
- **The SQL size pins do not rise.** If one would, it comes to the user before it lands.

## For the user

1. **A JSON column in lite's and Pure's editions: raise, as Pure does (recommended), or leave it as tables are
   today.** Raising is what S384 already rules, and over JSON it costs one `CASE` and no join. Leaving it keeps a
   JSON column and a table alike until tables are done.
2. **Ordinary tables: a piece of its own, later (recommended), or in this one.** It is the larger half: a join where
   none is written today, and many recorded answers.
3. **The answers that move** (wrong answers to raises, refusals to answers) come with the build's pull request, not
   with this page.
