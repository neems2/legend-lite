def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='core/src/main/java/com/legend/resolver/'
sub(R+'Substitution.java',[
('''    private static @com.legend.base.Nullable TypedSpec embeddedAt(
''','''    static @com.legend.base.Nullable TypedSpec embeddedAt(
'''),
])
sub(R+'StoreResolver.java',[
('''        final ClassSource cs = Pipelines.narrowFrameSource(cs0, paths);

''','''        final ClassSource cs = Pipelines.narrowFrameSource(cs0, paths);
        paths.forEach(cs::refuseUnreadable);

'''),
('''        // nested EXISTS materials (emptiness consumption)
        Map<String, Substitution.ExistsSub> nested =
''','''        innerPaths.forEach(t::refuseUnreadable);
        // nested EXISTS materials (emptiness consumption)
        Map<String, Substitution.ExistsSub> nested =
'''),
])
sub(R+'AssociationJoins.java',[
('''            Set<List<String>> navTails, Function<ClassSource, List<TypedGraphTree>> tree) {
''','''            Set<List<String>> navTails, Function<ClassSource, List<TypedGraphTree>> tree) {
        cs.refuseUnreadable(List.of(head));
'''),
])
p=R+'ClassSource.java'; s=open(p,encoding='utf-8').read()
i=s.rindex('}')
s=s[:i]+'''
    /** Refuses what reads {@code path} where this set has a line for it that lite cannot read, an embedded object's
     *  among them: nothing else by the property's name answers for the line. */
    void refuseUnreadable(java.util.List<String> path) {
        java.util.List<String> read = path.stream().map(SyntheticHeads::realHead).toList();
        TypedSpec line = Substitution.embeddedAt(bindings.get(read.get(0)), read, 1);
        if (line != null && Pipelines.unwrapToOne(line)
                instanceof com.legend.compiler.spec.typed.TypedRefusal refused) {
            throw refused.atUse();
        }
    }
'''+s[i:]
open(p,'w',encoding='utf-8').write(s)
