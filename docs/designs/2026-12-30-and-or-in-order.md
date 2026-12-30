# `&&` and `||` stop at the side that decides them, wherever they are read (2026-12-30)

**Signed off:** the user, 2026-12-30: "Yes" (asked: "Do you sign off the `&&` / `||` design, including the size
pins rising by the amounts above?").

**Amended 2026-12-30, signed off:** the user, 2026-12-30: "Okay your recommendations for both" (asked: "Which form
should land for `&&` and `||` on pull request #769: the single CASE (my recommendation), accepting that a NULL left
side counts as false and that this is recorded as a difference from legend-engine, or the doubled guard as it stands,
accepting its size pins?"). This page is the amended design; its last section says what changed and why.

## The problem

Pure reads `a && b` from the left and stops at the side that decides it: where `a` is false, `b` is never worked out.
People write guards that way:

    $x.age->isNotEmpty() && ($x.age->toOne() > 18)
    ($x.n != 0) && ((100 / $x.n) > 5)

Lite writes SQL's `a AND b`, and SQL promises no order. A database stops at the deciding side only where the AND is a
**test**: a filter, a join's condition, the test of an `if`. Where it is a **value**, DuckDB and SQLite work out both
sides, and the guarded side raises for the very row the guard refused. On `main`, for the second guard above over a row
with `n = 0`:

| Where it is read | DuckDB | SQLite | H2 |
|---|---|---|---|
| a filter (of a class, of a relation, on a mapped class's property), the test of an `if` | answers | answers | answers |
| a column (`project`, `extend`, a derived property, a mapped class's line) | **Division by zero** | **Division by zero** | answers |
| a value of a graph fetch (a derived property, a line of a class mapped in Pure) | **Division by zero** | answers | answers |
| a rule's verdict in a checked fetch | **Division by zero** | **Division by zero** | refused, for a list |
| under a `!` | **Division by zero** | **Division by zero** | answers |
| a lambda over a list (`map`, `filter`, `exists`) | **Division by zero** | answers | answers, or refused for a list |
| a sort key, a group's value | **Division by zero** | raises or answers | answers |

`||` is the same with the sides' roles turned. It is a fault of today's product, in any query, and it is why the rules of
a checked fetch's source wait (`docs/records/parity-program-2026-12-23/model-to-model/step-3/PLAN.md`): a rule's
verdict and a mapping's line are values.

**Read in the pinned sources:**
- legend-pure: `and` and `or` are handed their sides unevaluated and stop at the first that decides
  (`legend-pure-runtime-java-engine-interpreted/.../natives/grammar/_boolean/operation/And.java` and `Or.java`:
  `deferParameterExecution`, the loop that returns at the first false or true); compiled, they are Java's `&&` and `||`
  (`legend-pure-runtime-java-engine-compiled/.../_boolean/operation/And.java:32`, `Or.java:32`).
- legend-engine's model to model writes them as Java's `&&` and `||` too
  (`core_external_language_java_conventions_essential/grammar/boolean.pure:90-91`, `metamodel_factories.pure:1783-1790`).

**Measured on DuckDB 2.0.1 (lite's), 6 million rows, one in a thousand refused by the guard:** it stops at the deciding
side in a WHERE, a join's ON, a HAVING, a QUALIFY and a CASE's WHEN, with a costly guard first too; it works out both
sides of a column, and of an AND under a NOT even inside a WHERE.

## What stands

- **The laziness rule** (2026-11-12): a value that may raise is never moved ahead of its condition. Its test is
  `LetBinding.canRaise`.
- **Compute once** (`docs/designs/2026-12-21-compute-once-per-row.md`): a filter's conditions that cannot raise go
  first, and a condition of several parts is never made a column, because the databases "stop at the part that decides
  it only where it is a test" (measured there, 2026-12-22). This design is the other half of that sentence.
- **Invariant 3a:** the SQL data is closed. A CASE is in it already, and a CASE's tests are the one place where SQL
  promises an order.

## The approach

One rule: **an AND or an OR that is read as a value, with a side after the first that can raise, is written as the
`if` it is,** a CASE whose test is the sides before it.

    a AND b   is written   CASE WHEN a THEN b ELSE FALSE END
    a OR b    is written   CASE WHEN a THEN TRUE ELSE b END

- **Each side is written once,** at any depth: `(a && b) || (c && d)` is two CASEs inside a third. It costs 26
  characters an operator, and never more.
- **It is Pure's own reading.** `and` and `or` take `Boolean[1]`
  (`platform/pure/grammar/functions/boolean/operation/and.pure:24`, `or.pure:24`): a side is true or false, and
  `a && b` is `if(a, b, false)`. A CASE is where SQL promises to test in order.
- **Two kinds of answer move:** a raise that becomes Pure's answer, and a guard that is NULL.
- **A guard that is NULL counts as FALSE.** Pure has no such side, but a database does: a property the model calls
  `[1]` over a column that holds NULL, or a comparison of a number computed from one (`($x.age + 1) > 5` is written
  `AGE + 1 > 5`). SQL's `NULL AND b` is NULL where `b` is true; the CASE is FALSE, as an `if`'s condition and a
  filter's read a NULL. So where the CASE is written, over a row whose age is NULL:

      filter(x | !((($x.age + 1) > 5) && ((100 / $x.id) > 20)))     keeps the row, which SQL's AND leaves out

  and the same `&&` as a column is `false` on that row, where SQL's is NULL. Legend-engine writes SQL's AND there:
  register `and-or-missing-guard-counts-as-false`. Keeping SQL's NULL as well needs the guard's value twice, which
  SQL can only write twice (the last section).
- **A chain is one list of sides, however its pairs are nested.** `a && b && c` has three sides.
- **"Can raise" is the laziness rule's own test,** `LetBinding.canRaise`. No second list.
- **Where no later side can raise, nothing is written differently.** The text of every such query stays as it is.
- **A test stays an AND:** a filter's, a HAVING's, a QUALIFY's, a join's condition and a CASE's WHEN, and each side of
  an AND or an OR that is one. The rules that read a filter's parts (`KnownConditions`, the conditions that cannot raise
  first, `OncePerRow`) read them as today.
- **A reading of a group's key is written as the key is.** A database knows a reading of a key by how it is written.
  A key that gets the CASE, read again by the HAVING or by an `if`'s test, was left the AND there, and DuckDB and H2
  refused the statement ("must appear in the GROUP BY clause"). So among what a select reads of its groups (its
  columns, its HAVING, its QUALIFY, its sort keys), a test that is one of its keys is written as that key is. Its
  filter and its source are read before it groups and stay tests.
- **Where it runs:** one rule of the lowering's last list (`LeanRules.of`), on the finished statement, before the rule
  that counts a value's copies. Only there is it known whether an AND is a test or a value: the folds move a column
  into a filter and back. A first attempt wrote the CASE where `&&` is lowered (#766's third round, set aside): it
  reached filters too, and three pinned tests of the rules above failed.
- **Not in a dialect.** A dialect writes SQL and rewrites nothing (the layer table). H2 would not need the CASE; every
  other database either needs it or does not say. One lowering keeps a plan the same data everywhere.

## What it will not do

- **Change a filter.** `filter(x | ((100 / $x.n) > 5) && ($x.n != 0))` answers on DuckDB and H2 where Pure raises for
  `n = 0`: the database picks the order, and compute once puts the condition that cannot raise first. As today.
- **Guard the first side.** `((100 / $x.n) > 5) && ($x.n != 0)` as a column raises, as Pure does.
- **Touch `if`.** Its branches are a CASE already.
- **Set anything on a database** (the user, 2026-12-21: "In general I don't want to customize anything in databases").

## What moves

- **Answers:** the trial, asked all 3,952 recorded questions of `core/src/test/resources/worked-answers/`: one answer
  moves, `mapped-checked`'s `ownguardJ`, from "Cannot cast a collection of size 0 to multiplicity [1]" to its objects
  and their defects, recorded again here (the file landed with pull request #766). The table above: every row answers
  on DuckDB, SQLite and H2 alike (22 questions, three databases).
  A test's answer moving to the right one (the user, 2026-12-29: "moving to correctly answered always good").
- **Answers where a guard is NULL** (above): none of the 3,952 recorded questions held one. Six new ones do
  (`sides-in-order`, model `n`), with lite's answers and SQL's own beside them in the register's row.
- **Size: pins rise, which is the user's to agree** (agreed with the form, 2026-12-30). Each AND or OR that gets the
  CASE grows by 26 characters. Measured on the code as built, every pin (2026-12-30):

  | Pin | Grows by |
  |---|---|
  | the size baseline (`lean-sql/baseline.tsv`), a filter's family: the usual guard in a list's filter | 26 to 52 characters, 0.2% to 0.5%, on each database |
  | the size baseline, a select's family, and `size` (objects compared inside a list's lambda) | 52 characters, 0.2%, on DuckDB; `size` 88, 0.2%, on SQLite |
  | the pricing model's four statements (`PricingValuesTest`): date tests whose later side holds a cast | 104 characters each on DuckDB and Postgres (0.07% to 0.2%), 90 on SQLite (0.05% to 0.07%) |
  | the census of casts and cases (`lean-sql/cast-case-census.tsv`), the cases an operator writes | 70 to 72 on each of the 11 databases: the two CASEs of the size baseline's filter |
  | the corpus's size baseline (`rcorpus/lean-sql-baseline.tsv`), one family of 184 statements, `meta::relational::testDataGeneration::tests` | 416 characters, 0.05%, on DuckDB and on H2. No other family of the corpus moves |
  | the PCT relation suite's judge statements (`channelb/ratchets.tsv`) | 52 characters of 1,162,907 |

  One more file moves that is no size pin: the edge corpus's H2 record (`edge/corpus_h2_host_judge-host.tsv`) holds
  two tests that fail before and after, for a statement H2 does not parse; their rows record the statement, whose
  text changes (a condition of seven sides, `(a AND b AND c AND d) OR (e AND f AND g)`: 156 characters more).

  Each rises with a dated note that names this design (2026-12-30, in the commit that moves it: the files hold no
  notes). No statement with no such value changes by a character.

## The proof

- **A focused test per placement** (`SidesInOrderTest`): a column, an argument, under a NOT, a lambda's body, a rule's
  verdict are a CASE; a filter, a join's condition, an `if`'s test and an AND with no raising later side are the AND
  they were; every side is written once; a chain is one list of sides however its pairs are nested; a group's key
  read by its HAVING, its QUALIFY or an `if` is the key's own CASE, and its filter is not.
- **The three pinned tests of the rules that stand** keep their pins (they pass on the trial, with the lowering's
  other 311 tests):
  `ScaleCostsDuckDbTest.aGuardKeptForARootsCheckIsLeftOutWhenTheCheckIs`,
  `KnownConditionsTest.aNotNullTestIsLeftOutOnlyWhereNoOtherConjunctMayRaise`,
  `OncePerRowTest.aConditionsAndIsNeverAColumn`.
- **Recorded answers** (`sides-in-order`, on DuckDB, H2 and SQLite): 20 of the table's 22 questions (the two whose
  first side raises are left out, raising before and after); six of a group's key read again, by a filter, by a filter
  with a second condition, by an `if`, by a sort; six over a table that leaves an age and a flag NULL. Eight are on
  H2's floor: four for a list that lite's H2 dialect does not write yet, four where H2 does
  not know a key's reading beside a second condition or under an `if`, as on `main`.
- **The cloud databases:** `run-cloud` on the final commit.

## Tier and landing

Tier 2 (`core/`). One pull request, with its review. Then the next piece of the model to model plan's order: a rule
that raises is written as a defect, and the source's own rules are switched on.

## Since the first sign-off (2026-12-30)

**A group's key and its readings were written differently** (found by the pull request's review). The key, a value,
got the CASE; its copy in the HAVING or in an `if`'s test, a test, did not. Six queries that answer on `main` failed
on DuckDB, for one:

    ->extend(~k: r|($r.id > 1) && ((100 / $r.id) > 30))->groupBy(~[k], ~n: r|$r.id : c|$c->count())->filter(r|$r.k->toOne())

The rule is "The approach"'s: a reading of a key is written as the key is.

**The form.** The page first signed wrote the guard twice, so that a guard that is NULL kept SQL's answer:

    a AND b   was written   CASE WHEN NOT a THEN FALSE ELSE a AND b END

It was built and passed its review. Its price: the pricing statements grew by 280 to 412 characters where they now
grow by 90 to 104, the corpus's family by 0.6% where it now grows by 0.05%, and a condition inside another's guard
was written four times, doubling at each level. Inside a list's lambda, where no rule shares a value's copies, four
operators measured 2,461 characters (582 on `main`), twelve 643,000, and fourteen took 12 seconds on DuckDB. The one
CASE that reads a guard once and keeps its NULL tests a value against TRUE and FALSE in turn, a kind the SQL data
does not hold.

Between the two, the plain form was put in on the claim that no guard is ever NULL. That claim was wrong (the review
showed the filter above moving), and the change was taken back. The user, shown both forms with what each costs
(2026-12-30), chose each side once, with the register's row for a guard that is NULL.
