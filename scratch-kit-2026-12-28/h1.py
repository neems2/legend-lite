import pathlib, sys
p = pathlib.Path('/home/user/legend-lite/docs/records/mapping-compile-2026-12-25/HANDOVER.md'); s = p.read_text()
def cut(a, b, new):
    global s
    if s.count(a) != 1 or s.count(b) != 1: sys.exit((a, s.count(a), b, s.count(b)))
    i, j = s.index(a), s.index(b); s = s[:i] + new + s[j:]
cut('Counts: done 15,', 'A stack of four draft', 'Counts: `PLAN.md`, its first section.\n\n')
cut('**What blocks landing is one decision', '**Once the user allows it:**', '''**Nothing blocks landing but the merge flow's own conditions.** The one-seam scoreboard's count of calls into the
edition rows rose from 144 to 145 on the user's word (2026-12-26, "Yes on scoreboard count"; `3100dacf85` on 601). That
word covers that count and its three totals, nothing else on a strict ledger.

''')
cut('**Once the user allows it:**', '2. Merge 601 into 628,', '''**The order of landing:**

1. Done: 601 has the count and `main` merged in. Where `native-claims.tsv` conflicts in a merge of `main`, regenerate
   it: `bazel run //core:update_generated`.
''')
cut('## The next work: the rest of item 1.15, on 662', '## How a change is checked', '''## The next work: the rest of item 1.15, on 662

`PLAN.md` has the steps. How each is to be built, as worked out from the code; delete a paragraph when its code is in.

**Kept true throughout.** A set of an included mapping is resolved in the including mapping's record, never read from
its own mapping's (store substitutions change it, and a failing included mapping is walled without walling the one that
includes it). An inferred main table is never written into the set: code asks whether a main table is *written*
(`UnionSynthesis.tableKey`, `ownSharedKeys`, `recordKeyThreads`, `StoreSubstitutionRewrite`, `MappingPrePass`,
`MappingReferences`, `SetWalk.mainTableOf`). `ImplicitInheritance.apply` compares tables before store substitution.
A failure met at load that only the writing raised is kept as data (`Found`) and raised where it is read.

**Step 6, part C: the writing reads the resolved set's table and filter.** Every relational set whose function is
written is in the record's resolved sets (the mapping's own, a sole inheritance member, an aggregate view's), but the
set rewritten over a view's frame (item 1.16). So `MappingNormalizer.relationalSourceOf` takes the mapping and reads
`resolved(set).main()`; `synthRelational` and `extended` require the resolved set; `Built.resolved` is never null;
`resolvedMainTable` goes.

**Step 6, part D: a cross-store's and a model join's ends are found at load.** `XStorePureEnds.xstoreEndOf` splits in
two: the end (the set, its id, a Relation set's rows or a Relational one's class table) found in
`MappingReferences.checkAssociation` and kept on `ResolvedAssociation`, and its rows written from that. A Relational
end's rows are its CLASS's table (`ResolvedMapping.mainOf(className)`), not the found set's. The first failure in
today's order (first end, second end, then a model join's own steps) is kept and raised at the writing. A model join's
nested hops (`ModelJoinNesting.compose`: the association of the property, the mapping's model join of it, that end)
are found the same way. The class a withheld predicate's reason names is kept on `ResolvedAssociation.Predicate`. Then
`mainTableDefOf`, `mainSourceRef`, both `inferMainTable` and `inferMainTableQuiet` go; the two unit tests ask
`mainTableByColumns(set, model).refusal()`, the same words.

**Step 5, the rest: an association mapping's lines are resolved once a mapping.** One list on the record, made at the
start of `MappingValidation.record`, before the view: every line of every Relational association mapping of the closure
in its order, with its association, the classes it goes from and to, the id of the set it is written from, and whether
it goes between the two classes' roots; an own line with its chain, resolved from its source set's table, its refusal
kept. Read by the view (`injectMultiHopAssociationPMs`), `associationLines`, `keysFrom`, `predicateLine`, `ends`, the
withheld reason, `predicate`'s check that every join is there, and legend-pure's rule
(`associationChainsFromTheirTables`), each of which goes over the closure's lines itself today. A line of an
association the model lacks is left out of an including mapping's list: today the tolerant build of such a model
crashes ("F7.8: empty answer at AssociationSynthesis#1"). The rule is asked of refused associations too, so the chain
lives on the line, not on `ResolvedAssociation`. `anchorTableOf` gives a set of an included mapping no parent's lines
before the view and its parent's table after it: keep both answers.

**Step 7: the implied sets are read off what the classes declare.** `Declared`, what a class declares of each of a
set's lines, is made for every relational set before the implied step instead of inside the name rules after it; making
it raises nothing. While it is made it keeps the lines that go to a named set, with the class each is under. The
implied step goes over those alone; `MappingValidation.run` holds its rules to the declarations already made, its
errors in today's order. `collectRoutedJoins`, `recordOwner` and `embeddedOwner` go. The implied step's own errors stay
where they are raised (`MISSING association`; an Inline line that returns to itself; a property routed under two
owners), so it still follows Inline lines into the mapping's sets. This replaces an earlier idea, splitting the
resolution of a set in two around the implied sets, which was larger and gained nothing over it. What it can save: most
of the implied step's 2.0 ms on the trading model and 2.6 ms on the projects model, of about 115, at legend-engine's
door on the JVM.

**Then** 1.16 (a set over a view: the view and the set rewritten through its frame found at load, a gap kept), 1.17
(the guard at zero; also the typing programs, which still look their lines up themselves: `M2mTypings`), the timing on
both hosts. Then part 2, whose ceiling is 22% to 25% of a lite-door check by the JVM profile; how much of it goes is
not known until item 2.2 is measured. Part 2 does nothing at legend-engine's door, which writes no mapping's functions.

''')
p.write_text(s)
