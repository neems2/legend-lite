def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='docs/records/mapping-compile-2026-12-25/'
sub(R+'HANDOVER.md',[
('''and 710 (`aa582f1c`) are on `main`. None is open. What each is worth: `PLAN.md`, "The numbers".
''','''and 710 (`aa582f1c`) are on `main`. What each is worth: `PLAN.md`, "The numbers".

Part 2: pull request 729 is item 2.1a. It moves tests' answers, so it lands on the user's word.
'''),
('''4. *What lite cannot write.* A line's gap is its property's (`NewChecker.bind`), a gap of the rows the function's own. Every
   set is bound, so no mapping's table waits on the writing.
''','''4. *What lite cannot write.* A line's gap is its property's (`NewChecker.bind`), a gap of the rows the function's own: it is
   declared with the gap for a body (`MappingNormalizer.unwritten`, `FunctionDefinition.Synthesized.withWall`), as every
   set will be declared at load. Every set is bound then, so no mapping's table waits on the writing.
'''),
('''deleted. *A second walk that types nothing*, to find what lite cannot write before a function is compiled: item 2.1a makes
it needless.''','''deleted. *A second walk that types nothing*, to find what lite cannot write before a function is compiled: item 2.1a makes
it needless.'''),
('''**Not chosen.** *The writing generic''','''**What item 2.1a taught.**

- *Where a refused property is read by its name, not by its binding, something else answers for it.* A refused link was read
  through an embedded block's link of the same name; a withheld set's class through another set, or another mapping of the
  runtime. `ClassSource.refuseUnreadable` asks the binding first. With a step for each link line there is nothing of the
  same name to find.
- *Much is registered before it is known to be read* (what an `exists` needs, a nested scope, a union's lifted columns). A
  registration that meets a refusal returns; the read refuses.
- *In a union a refusal is narrowed to its property only where it is lite's gap* (`TypedRefusal.gap`). A mistake in a
  member's line, and a function nothing defines, refuse the union.
- *What a hop lite cannot write stops is kept by the hop* (`Pipeline.unreached`): a filter that takes the same join gives the
  same reason.
- Refused more widely than need be, each with the right reason: every line that joins to a view one of whose columns lite
  does not support, and a set over such a view, whole; in a union, a property embedded with an Otherwise whose block holds
  such a line.

**Not chosen.** *The writing generic'''),
])
sub(R+'PLAN.md',[
('''| a set left unbound for one of its lines | none | **in progress** |''','''| a set left unbound for one of its lines; a property routed under two classes refusing the model | none | **in progress**, pull request 729 |'''),
])
