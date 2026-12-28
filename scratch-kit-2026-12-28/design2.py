def rd(p): return open(p,encoding='utf-8').read()
def wr(p,s): open(p,'w',encoding='utf-8').write(s)
# the signed design
p='docs/designs/2026-12-23-mapping-compile.md'; s=rd(p)
a='''user, 2026-12-23: "It might change calculus on 3 too since copying bigger models takes more time").
'''
assert s.count(a)==1
s=s.replace(a,a+'''Step 2 is amended at the end (2026-12-27): one answer changes, and it is built in three steps.
''')
s=s.rstrip('\n')+'''

## Amended (2026-12-27): an unsupported line refuses its own property, and how step 2 is built

**Signed off:** the user, 2026-12-27: "Yes", answering "when a line is correct but lite doesn't support it yet, refuse only
the queries that read that property, instead of every query on the class?"

**The one answer that changes.** Until now a set with a line lite cannot write (a dynafunction it does not support yet) was
not bound, so every query on its class was refused with that line's reason. The set is bound now, and the line is its
property's refusal, as a line's type error already is (`TypedRefusal`): a query that reads the property is refused for the
same reason, and one that does not is answered. What lite cannot write of a set's rows, its filter, its grouping or its main
table, still refuses every query on the class, for the same reason as before. A compile is as it was: a mistake fails lite's
edition, and lite's own gap fails none (`docs/decisions/check-what-is-asked.md`). What is a gap and what a mistake is decided
as before, by the list of the functions legend-engine has (`DynaFn`). For everything else "What it will not do" stands.

**Why.** It is that ruling's own measure: the query that reaches a gap is refused. And it is what lets a function be written
once. To leave a set unbound for one of its lines, every set of a mapping a query reads would have to be written a second
time, only to look for such lines.

**What step 2 comes to.** The body of a generated function is what writes it. The type-checker runs that where it compiles
the function and gives it its own rules to write with, each over operands typed already, so the function is written and typed
in one walk, and a function nothing compiles is not written. The writing never looks inside what it is given back: what it
must know of a table, a column or a property the load step found. A set that extends another takes its parent's typed parts
where it makes the same steps.

**It is built in three steps,** each proved before the next:

1. *The answer that changes,* alone, on the code as it is.
2. *Preparation.* What writes a mapping goes through one set of building operations, still answering the nodes of today, and
   looks inside none of them. Every generated function stays the same.
3. *The switch.* The operations answer typed nodes and a function is written where it is compiled; the nodes in between,
   what typed them and what compared a set with its parent are deleted. This is the step that takes time off a check.
'''
wr(p,s)
# the plan
p='docs/records/mapping-compile-2026-12-25/PLAN.md'; s=rd(p)
a=s.index('**Next: part 2.** How it is to be built'); b=s.index('## How this plan is kept')
s=s[:a]+'''**Now: part 2,** as the design's amendment of 2026-12-27 orders it: item 2.1a first, then 2.1b, then the switch (2.2 to 2.7
together).

'''+s[b:]
s=s.replace('**Counts: 22 done, none in progress, 7 not started, 1 waiting on the user, 6 parked**','**Counts: 22 done, 1 in progress, 8 not started, 1 waiting on the user, 6 parked**',1)
row='| 2.2 | A set\'s rows built typed: table reference, join hop, filter |'
assert s.count(row)==1
s=s.replace(row,'''| 2.1a | A line lite does not support refuses its own property, not its class (the design's amendment of 2026-12-27: the one answer that changes) | a set left unbound for one of its lines | none | **in progress** |
| 2.1b | What writes a mapping goes through one set of building operations and looks inside nothing it built; every generated function stays the same | nodes made in place, in 15 files; the eight places that look inside one | none | not started |
'''+row)
a='''What is not known: how much of those shares goes.'''
assert s.count(a)==1
s=s.replace(a,'''Items 2.2 to 2.7 are one switch, in one pull request: a relational expression is a line's, a filter's, a view's or an
association's alike, so what it is built as changes everywhere at once; and what a set shares with its parent is found by
comparing the nodes that go.

'''+a)
wr(p,s)
# the hand-over
p='docs/records/mapping-compile-2026-12-25/HANDOVER.md'; s=rd(p)
a='**The next work is part 2**, once the user has settled its design. By samples'
assert s.count(a)==1
s=s.replace(a,'**The next work is part 2** (below). By samples')
a='## How a change is checked'
assert s.count(a)==1
s=s.replace(a,'''## Part 2, as designed

The signed design's step 2 with its amendment of 2026-12-27 (`docs/designs/2026-12-23-mapping-compile.md`), which says what
and why. How, worked out on part 1's code:

**A function is written when it is compiled, in one walk, and typed as it is written.** Today a mapping's functions are all
written, as set nodes, when the first of them is needed; each is typed later from its nodes; and a set that extends another
is compared with its parent, node by node, to find what the two share.

1. *The operations.* One class in `compiler.spec`: the type-checker's rules on operands typed already, what `SetTyper`'s
   cases call now. A row's variable is made from the rows it is one of, so it has their type; a value is written over it; the
   two together are a function, closed against the type the call's parameter declares (`Overloads.closeLambda`), which must
   give the variable the same type. A call whose function is known names it; one that turns on its operands' types (`plus`)
   goes through the type-checker's rule.
2. *A generated function's body is what writes it*, given the operations. It holds what the load found and nothing else.
3. *The writing never looks inside what it is given back.* A guard holds it. The places that look today:
   `GroupBySynthesis` (its grouped columns, a grouped row's navigation renamed), `MappingNormalizer`'s `line`, `decode` and
   `declaredValue`, `RelOpTranslator.toOneAll`, `JoinChainEmission.filterThroughJoins`. Each has its fact at load: a column's
   name and whether it holds one value, a literal written on the relational operation, the row a table is read by.
4. *What lite cannot write.* A line's gap is its property's (`NewChecker.bind`), a gap of the rows the function's own. Every
   set is bound, so no mapping's table waits on the writing.
5. *A set that extends another* takes its parent's typed parts where its walk makes the same step: its hops while they are
   its parent's in the same order, by the join each takes; a line whose resolution is its parent's own, where their rows are
   of one type. Nothing is compared as written.

**The order that keeps each step provable.** Item 2.1b puts the operations in with the nodes of today as what they answer.
That settles the order things are written in (the rows before the variable that is one of them, a pipeline complete before
a line reads it) while every generated function can still be compared as it is. The switch then changes what the operations
answer and when a function is written, and little of the code that calls them.

**To watch.** Fresh names are numbered in the order things are typed. A construction and a call of a function of the model
have an identity of their own (`Evaluation`, `TypedUserCall.origin`), a set's own even where its parent's typed part is
taken. A property two lines write keeps the last, and a data type's is refused (`MappingNormalizer.putField`). An expression
a person wrote names a row by its own names: what each stands for is handed to the type-checker, which asks it for a
property (`SetNode.View` today).

**Not chosen.** *The writing generic in what it builds, nodes or types*: two ways to build at once, one of them only to be
deleted. *A second walk that types nothing*, to find what lite cannot write before a function is compiled: item 2.1a makes
it needless. *Typing where the mapping is expanded*: a query would type every set of a mapping it reads one of.

'''+a)
wr(p,s)
