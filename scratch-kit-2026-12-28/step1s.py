def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
R='core/src/main/java/com/legend/resolver/'
sub(R+'Substitution.java',[
('''    static @com.legend.base.Nullable TypedSpec embeddedAt(
''','''    private static @com.legend.base.Nullable TypedSpec embeddedAt(
'''),
])
sub(R+'StoreResolver.java',[
('''        innerPaths.forEach(t::refuseUnreadable);
''',''),
])
sub(R+'NavExistsMaterial.java',[
('''        TypedSpec hb1 = cs.bindings().get(SyntheticHeads.realHead(head));
        String slot =''','''        TypedSpec hb1 = cs.bindings().get(SyntheticHeads.realHead(head));
        if (hb1 != null && Pipelines.unwrapToOne(hb1) instanceof com.legend.compiler.spec.typed.TypedRefusal) {
            return;   // a step of its name is another line's
        }
        String slot ='''),
])
p=R+'ClassSource.java'; s=open(p,encoding='utf-8').read()
i=s.index('    /** Refuses what reads {@code path} where this set has a line'); j=s.rindex('}')
s=s[:i]+'''    /** Refuses what reads {@code path} where this set's line for it is one lite cannot read, an embedded object's
     *  among them: nothing else by the property's name answers for the line. A block with a join for what it does not
     *  map is left to its reader, which takes the block's lines or the join. */
    void refuseUnreadable(java.util.List<String> path) {
        TypedSpec line = bindings.get(SyntheticHeads.realHead(path.get(0)));
        for (int hop = 1; line != null; hop++) {
            line = Pipelines.unwrapToOne(line);
            if (line instanceof com.legend.compiler.spec.typed.TypedRefusal refused) {
                throw refused.atUse();
            }
            line = hop < path.size() && line instanceof com.legend.compiler.spec.typed.TypedNewInstance block
                    ? block.properties().get(SyntheticHeads.realHead(path.get(hop))) : null;
        }
    }
'''+s[j:]
open(p,'w',encoding='utf-8').write(s)
