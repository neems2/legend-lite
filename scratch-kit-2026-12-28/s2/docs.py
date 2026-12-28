D='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/docs/records/mapping-compile-2026-12-25/'
p=D+'HANDOVER.md'; s=open(p,encoding='utf-8').read()
a=s.index("**What item 2.1b has to cover** (counted 2026-12-27)"); b=s.index("**The order that keeps each step provable.**")
s=s[:a]+'''**What item 2.1b built** (`compiler/spec/BodyBuilder.java`). One operation for each thing a function's body holds: rows (a
table, an extent, a filter, a join's slot, a class's slot by one join or by routes, a grouping, a projection, `distinct`,
`concatenate`, a map), values (a read, a literal, a call, a choice, a conversion, a line a person wrote with the rows its
names stand for), instances and a set's body. The operations hold the nodes; the writing hands on what they answer.

- *Rows first.* A function of a row is given as one (`row -> ...`) and asked once, over the rows as they are then. So a
  joined table's rows are written before the join's condition; where one line has two things lite lacks, the other may be
  the one named.
- *A row's readers.* `Pipeline.over(row)` is the reader of an expression over the pipeline's rows as they are at that
  moment (which table each slot reads, which tables are ambiguous); `RelOpTranslator` is that reader, with
  `with(table, from)` for a join's terminal.
- *What was looked at is said before.* A grouped set's link: its condition over the keys' names (`GroupBySynthesis.overKeys`),
  then checked (`requireKeys`). A column a set's body reads plainly: `BodyBuilder.set` tells it, from the value it holds.
  A Boolean's `'true'` and `'false'`: the relational operation's (`RelOpTranslator.truths`), needed only for a join's
  terminal that is no column, as any other goes through a declared cast. A cross-store association's lines: compared as
  what each variable is and what its properties are read as (`XStorePureEnds.Stated`, `Side`). A property one of whose
  lines lite cannot write: `Field.refused()`.
- *One claim, once.* An operand taken as one value was claimed so twice (`trustOne(trustOne(x))`); it is once.

**What the switch finds there.** Nine places write a function's body, each with a builder made for it: `MappingNormalizer`'s
`synthesizeClassMapping` (five kinds of set), its cross-store association and its model join, `XStorePureEnds`,
`AssociationSynthesis` (a table-backed one), `LiftedViews` (a view); two more write what the type-checker is given of a
property (`M2mTypings`). The builder's operations that look at a node's kind are private to it: a field held to its
property (`asDeclared`), a plain column (`columnOf`), a value taken as it is. `ArchitectureTest
.theWritingOfAMappingNeverLooksInsideWhatItWrote` holds the rest.

'''+s[b:]
s=s.replace('''**The order that keeps each step provable.** Item 2.1b puts the operations in with the nodes of today as what they answer.
That settles the order things are written in (the rows before the variable that is one of them, a pipeline complete before
a line reads it) while every generated function can still be compared as it is.''','''**The order that keeps each step provable.** Item 2.1b put the operations in with the nodes of today as what they answer.
That settled the order things are written in (the rows before the variable that is one of them, a pipeline complete before
a line reads it) while every generated function could still be compared as it is.''')
open(p,'w',encoding='utf-8').write(s)
p=D+'PLAN.md'; s=open(p,encoding='utf-8').read()
r=[("**Counts: 22 done, 1 in progress, 8 not started, 1 waiting on the user, 6 parked**","**Counts: 22 done, 2 in progress, 7 not started, 1 waiting on the user, 6 parked**"),
("| nodes made in place, in 15 files; the eight places that look inside one | none | not started |","| nodes made in place, in 16 files; the eight places that look inside one | none | **in progress** |")]
for a,b in r:
    assert s.count(a)==1,a; s=s.replace(a,b)
open(p,'w',encoding='utf-8').write(s)
