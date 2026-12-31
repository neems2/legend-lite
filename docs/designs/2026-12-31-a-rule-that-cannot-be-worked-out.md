# A rule that cannot be worked out is a defect, not a failed fetch (2026-12-31)

**Not signed off yet.** A draft for the user. Piece A is built as a trial, not pushed (see "The trial"); nothing
else of it is built. It is the plan's next row ("a rule that raises is written as a defect, not a failed fetch;
then the source's own rules are worked out").

## The problem

A checked fetch (`graphFetchChecked`) writes, beside each object, the rules of its class that the object breaks. A rule
can also fail to be worked out at all:

    Class E [ ($this.i < 10) || ($this.expected == 'Hello') ] { expected: String[1]; i: Integer[1]; }
    Mapping ( *E: Pure { ~src Num  i: $src.n } )          // no line for `expected`, which the class requires

Legend-engine works the rule out object by object, in Java, and catches what goes wrong
(`legendJavaPlatformBinding/shared/constraints.pure`, the `try` around each rule):

| The object | Legend-engine writes |
|---|---|
| `i = 5` | no defect: `||` stops at its left side, and `expected` is never read |
| `i = 20` | a defect: `"Unable to evaluate constraint [0]: No mapping for property 'expected'"` |
| a rule that raises any other way (a `toOne()` of none, a division by zero) | a defect: `"Unable to evaluate constraint [id]: "` and the error's text |

Lite today: the first two are refused before any SQL is written ("property 'expected' of class 'E' has no binding
in mapping … its class requires it, and its set gives it no line"), and a rule that raises fails the whole fetch,
every object with it. Pure has no body for `graphFetchChecked`, so legend-engine's answer is the only one there is.

Ten of legend-engine's model to model tests wait on this: four expect the defect above, and six expect the rules of
the object a fetched object was made from, which stay switched off until a rule can fail without failing the fetch.

## What was tried, and does not work

**The database's own catch.** DuckDB has `TRY(expression)`, which answers nothing where the expression raises. It
cannot hold a raise that lite writes: DuckDB 2.0.1 refuses the statement, "TRY can not be used in combination with a
volatile function", and the function lite raises by is one. H2, SQLite and Postgres have no such thing at all. So no
database catches a raise for lite; a raise has to be data before it reaches the database.

## Two pieces, and my recommendation

**Piece A, small: a required property with no line is a fact of the model, not a raise.** Which properties a
mapping leaves out is known when the query is compiled. So where a rule reads one, the compiler writes "not
available" in place of the read, and carries it up the rule as it types it:

- an operator that needs the value is itself not available, known at compile time (`$this.expected == 'Hello'`);
- `&&`, `||` and `if` keep their order: `a || <not available>` is "true where `a`, else not available", which is the
  CASE lite already writes for a `||` read as a value, with nothing in its last arm;
- at the rule's head, "not available" is the defect, with legend-engine's words and the property's name.

No raise, no second copy of anything, the same SQL on every database, and legend-engine's answer for both objects
above. It is a fold of a fact fixed by the model, which the folds ruling allows. Four tests.

**Piece B, large: a raise that depends on the row** (a `toOne()` of none, a division by zero, an item past the end).
With no catch in the database, the only way is for the compiler to write, for each rule that can raise, a second
expression that says whether and why it would, and to work the rule out only where it would not. Each condition a
raise depends on is then written twice, which is the doubled SQL the user turned down for `&&` and `||`. It is
also deep: a raise inside a subquery (a rule over a list) doubles the subquery.

**I recommend A now, and B not at all for now.** Since `&&` and `||` stop at the side that decides them (landed
2026-12-30), the guarded rule people write, `$this.age->isNotEmpty() && ($this.age->toOne() > 18)`, no longer
raises. What is left to raise is an unguarded rule over bad data, and failing the fetch there, with the rule and
the cause named, is honest. B can be designed if a user needs it.

**Then the rules of the source object** (six tests) are switched on with piece A under them: a rule of the
source's class that reads what the source's mapping leaves out is a defect of the source, as legend-engine has it,
and one that lite cannot read at all refuses the fetch by name, as any query that reaches something lite cannot run
does.

## The trial of piece A (2026-12-31, local, not pushed)

Built as described, in the resolver, where the mapping is known (`UnlinedReads`): the rule is read once, and each
side that comes to the missing property is settled there.

- **Answers.** Legend-engine's four tests pass, and no other pinned test moves. Thirteen questions are recorded
  (`worked-answers/unlined-rules.txt`), DuckDB and SQLite alike; H2 refuses every checked fetch with a rule, as
  before.
- **What it answers.** A read the rule always comes to (`3 < $this.i`, also through a property that is worked out,
  `$this.number > 1`): the defect, for every object. A read behind a side that decides, to any depth
  (`a || …`, `a && …`, `if(a, |…, |…)` where `a` reads no missing property): the defect only for the objects that get
  there.
- **What it still refuses, as today:** a first side that itself only sometimes comes to the read
  (`(a || $this.missing == 1) && b`), a `!` over one, a function that may not be called (`->exists(x|… $this.missing
  …)`), and a message that reads the property where the rule can also fail. Each would need a condition written
  twice, or legend-engine's answer is not known; none is in a test.
- **The SQL.** The defect's CASE is the rule's own choices, each condition once. For
  `$this.i < 10 || $this.expected == 'Hello'`:

      CASE WHEN n < 10 THEN NULL ELSE json_object('id', '0', …, 'message',
           'Unable to evaluate constraint [0]: No mapping for property ''expected''', …) END

  A rule that reads no missing property is written exactly as it is today.

## What moves

- A checked fetch that is refused today for a rule over a required property with no line answers, with the defect.
  No answer that lite gives today changes.
- Legend-engine's model to model tests: 4 with piece A; up to 6 more with the source's rules.
- Nothing for H2, SQLite or DuckDB alone: the SQL is the same shape everywhere.

## Open, for the user

1. **A now, B left out for now**: a rule that raises on a row's data still fails the fetch.
2. The text of the defect is legend-engine's ("Unable to evaluate constraint [id]: No mapping for property 'p'").
