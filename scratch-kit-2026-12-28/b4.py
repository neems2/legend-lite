import sys
R='/home/user/legend-lite/core/src/main/java/com/legend/normalizer/'
def edit(f, pairs):
    p=R+f; s=open(p).read()
    for i,(old,new) in enumerate(pairs):
        if s.count(old)!=1: sys.exit(f"{f} #{i}: {s.count(old)} matches: {old[:110]!r}")
        s=s.replace(old,new)
    open(p,'w').write(s)
edit('ResolvedMapping.java', [
('''    /** This record with the frames of its relational sets. */
    ResolvedMapping withFrames(Map<ClassMapping, SetFrame> frames) {
        return new ResolvedMapping(this, invalid, invalidAssociations, resolvedAssociations, expansionMapping,
                resolved, declaredSets, frames);
    }
''','''    /** This record while it is written: what is found so far of its relational sets' frames, and of its sets, is
     *  read from {@code frames} and {@code resolved}, which the writer adds to. */
    ResolvedMapping writing(Map<ClassMapping, SetFrame> frames, Map<ClassMapping, Resolved> resolved) {
        return new ResolvedMapping(this, invalid, invalidAssociations, resolvedAssociations, expansionMapping,
                resolved, declaredSets, frames);
    }
'''),
])
edit('MappingValidation.java', [
('''        ResolvedMapping view = MappingReferences.expansionView(r.withFrames(frames), model);
''','''        // each set as it was resolved, by the set
        Map<ClassMapping, Resolved> resolved = new java.util.IdentityHashMap<>();
        ResolvedMapping view = MappingReferences.expansionView(r.writing(frames, resolved), model);
'''),
('''        Set<MappingReferences.AssociationLine> associationLines = MappingReferences.associationLines(view);
        // each set as it was resolved, by the set
        Map<ClassMapping, Resolved> resolved = new java.util.IdentityHashMap<>();
''','''        Set<MappingReferences.AssociationLine> associationLines = MappingReferences.associationLines(view);
        // a route to a class goes to the members of its inheritance set, as this mapping sees them, so they are found
        // before the sets that route: a set the record refuses too, and an included mapping's
        for (ClassMapping cm : view.classMappings()) {
            if (cm instanceof ClassMapping.Inheritance own) {
                resolved.put(own, UnionSynthesis.membersOf(view, own, model));
            }
        }
        for (ClassMapping.Inheritance included : view.closure.inheritances()) {
            resolved.put(included, UnionSynthesis.membersOf(view, included, model));
        }
'''),
('''        // a route to a class goes to the members of its inheritance set, as this mapping sees them: of a set the
        // record refused too, and of an included mapping's
        for (ClassMapping cm : view.classMappings()) {
            if (cm instanceof ClassMapping.Inheritance own && !resolved.containsKey(own)) {
                resolved.put(own, UnionSynthesis.membersOf(view, own, model));
            }
        }
        for (ClassMapping.Inheritance included : view.closure.inheritances()) {
            if (!resolved.containsKey(included)) {
                resolved.put(included, UnionSynthesis.membersOf(view, included, model));
            }
        }
''',''),
])
edit('MappingReferences.java', [
('''     * set as it was resolved. {@code resolvedSets}: the sets resolved so far, each by the set, where the sets
     * {@code cm}'s function is written of beside its own are kept too: its views', and the sole member of an
     * inheritance. {@code columns}''','''     * set as it was resolved. {@code resolvedSets}: what {@code md} holds of the sets resolved so far, where the
     * sets {@code cm}'s function is written of beside its own are kept too: its views', and the sole member of an
     * inheritance. {@code columns}'''),
('''                UnionSynthesis.Members found = UnionSynthesis.membersOf(md, ih, model);
                if (found.sets().size() == 1) {
                    // the member is held here as its own set is; an included mapping's is resolved for this one
                    ClassMapping.Relational member = (ClassMapping.Relational) found.sets().get(0);
''','''                UnionSynthesis.Members found = md.members(ih);
                if (found.sets().size() == 1) {
                    // the member is held here as its own set is; an included mapping's is resolved for this one
                    ClassMapping.Relational member = (ClassMapping.Relational) found.sets().get(0).set();
'''),
])
