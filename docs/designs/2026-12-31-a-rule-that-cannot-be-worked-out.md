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

- a comparison that needs the value is itself not available, known at compile time (`$this.expected == 'Hello'`);
- `&&`, `||` and `if` keep their order: `a || <not available>` is "true where `a`, else not available", which is the
  CASE lite already writes for a `||` read as a value, with nothing in its last arm;
- at the rule's head, "not available" is the defect, with legend-engine's words and the property's name;
- a rule this cannot be said of exactly is refused, as every such rule is today (the trial lists which).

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

Built in the resolver, where the mapping is known (`UnlinedReads`): the rule is read once, and each side that
comes to the missing property is settled there.

**It answers a closed set of rules, and refuses every other as today.** The first trial answered every rule it
could not name a reason against, and an independent look found rules it answered wrongly (a read inside
`coalesce`, a read through a child that may not be there, a read handed to a function as an argument). The cause
was the default, so the default is turned round.

The review of the pull request found the default still there on one path. Whether a rule reads a missing property
was told by looking for the read in the rule as written; a read that is no longer in it counted as no read, and the
rule was answered as if it read none: `^P(a=$this.j, b=1).b == 1` gives `j` to an object and reads back only `b`,
and was reported as satisfied. So that is turned round too: **the resolver notes each read of a missing property
where it writes one, and a rule is settled from that note**, whatever is left of the read.

- A rule for which none was written is worked out exactly as before.
- A rule for which one was written is answered only where all of the following holds. Any other is refused by the
  sentence every such rule is refused by today: "property 'j' of class 't::E' has no binding in mapping 't::M': its
  class requires it, and its set gives it no line".

  - Every read that was written is still in the rule as written. No way for one to go missing is known to be
    right, so none is allowed. (The two rules that a value as written decides, `false && ($this.j == 1)` and
    `if(true, |true, |$this.j == 1)`, lose no read: the choice is written with the read behind it, and they answer.)
  - The missing property is read of the rule's own object (`$this.j`, also through a property that is worked out
    with no parameters, `$this.number`), and the rule reads one such property only.
  - The read stands under comparisons and `!` only (`==`, `<`, `<=`, `>`, `>=`), which work out both sides whoever
    runs them, and what stands before it in the comparison is a value as written or a plain read, which cannot fail
    first (the comparisons are every edition's: legend-engine's code is typed with functions of its own for them).
  - Around that, `&&`, `||` and `if`, whose first side reads no missing property: the defect is then for the objects
    that get past the first side.
  - The rule's code gives no value a name: a named value is worked out where the name is read, which is not where
    legend-engine works it out. This too is told by what the code is, not by what it is not. It is one expression
    made of values as written, variables, reads of properties, `if`, lists, and calls of a native function (a
    lambda given to one too) or of a function of the model that is given variables only and whose own code is made
    so; and it has no `let`, in a lambda either (the type-checker writes a lambda's `let` into its uses, so the
    code as written is asked). Anything else is refused: a `let`, an argument that is more than a variable, an
    object the rule makes (`^P(...)`, a copy), a `match`, a step over a list (`map`, `filter`).

- A message is settled from the same note: one for which such a read was written is refused where the rule can
  fail too, and is of no row where the rule can never be worked out.

**Legend-engine was asked** the same rules (4.145.0, sixteen questions:
`docs/records/parity-program-2026-12-23/model-to-model/step-3/unlined-rules-answers.txt`). The eight rules of the
closed set answer as legend-engine does, object for object, where the fetch's tree names what the rule reads; the
two rules outside it that lite could have got wrong are refused. A second independent look passed it. Legend-engine's four tests pass, and no other
pinned test moves. Twenty-one questions are recorded (`worked-answers/unlined-rules.txt`), DuckDB and SQLite alike;
H2 refuses every checked fetch with a rule, as before.

**One difference from legend-engine, for the user to rule** (the register row
`checked-rule-over-an-unfetched-property`, pending). Where a rule reads a property with no line, legend-engine
works the rule out over an object that holds only what the fetch's tree names: a number the tree did not name is
read as 0, an optional value as nothing. So `($this.i < 10) || ($this.j == 1)` fetched with a tree that does not
name `i` passes for every object, `0 < 10`. Lite reads the object's own values, whatever the tree names. I
recommend lite's answer: a rule is a fact about the object, and legend-engine itself fetches what a rule reads
where the mapping has a line for all of it.

**The SQL.** The defect's CASE is the rule's own choices, each condition once. For
`$this.i < 10 || $this.expected == 'Hello'`:

    CASE WHEN n < 10 THEN NULL ELSE json_object('id', '0', …, 'message',
         'Unable to evaluate constraint [0]: No mapping for property ''expected''', …) END

A rule that reads no missing property is written exactly as it is today.

**Found on the way, not of this piece** (recorded in the follow-ups):

- A missing property read into a `let` or an argument that nothing reads: lite never works the value out and
  answers as if the read were not there, on `main` today; legend-engine cannot work the rule out for any object.
- A record that breaks its own class (a required value not there): legend-engine writes no object, with the defect
  "No Input Available", and "Invalid multiplicity for n: expected [1] found [0]" on its source. That is the
  source's own rules, the piece after this one.
- `&&` whose first side has no value, for the same kind of record (`{"o":1}`, so `i` is nothing):
  `($this.i < 10) && ($this.j == 1)` is reported as "Constraint :[0] violated in the Class E", where lite's own `&&`
  of the same first side, `($this.i < 10) && ($this.o == 1)`, says "Unable to evaluate constraint [0]: data not
  available - check your mappings". A defect is written either way. Telling the two apart would write the first
  side twice in the SQL, so it is left as it is.

## What moves

- A checked fetch that is refused today for a rule over a required property with no line answers, with the defect.
  No answer that lite gives today changes.
- Legend-engine's model to model tests: 4 with piece A; up to 6 more with the source's rules.
- Nothing for H2, SQLite or DuckDB alone: the SQL is the same shape everywhere.

## Open, for the user

1. **A now, B left out for now**: a rule that raises on a row's data still fails the fetch.
2. The text of the defect is legend-engine's ("Unable to evaluate constraint [id]: No mapping for property 'p'").
   It is the second sentence that starts "Unable to evaluate constraint" in the one catalog
   (`ErrorKind.CONSTRAINT_LACKS_MAPPING`, beside `CONSTRAINT_UNEVALUABLE`, "... data not available - check your
   mappings"), so the frozen row of ruled sentences `error/ErrorKind.java | Unable to evaluate constraint` counts 2
   where it counted 1 (`TerminalRowsFrozenTest`, `CompatSpellingGuardTest`). That row moves on the user's word
   only: the sign-off of this page is that word.
3. **Lite's answer where the fetch's tree leaves out a property the rule reads** (the register row
   `checked-rule-over-an-unfetched-property`): the rule is worked out over the object's own values, where
   legend-engine reads a number the tree did not name as 0.
