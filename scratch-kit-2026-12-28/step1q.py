def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
M='core/src/main/java/com/legend/'
sub(M+'resolver/ClassSources.java',[
('''     * candidate that binds the fetched class. Never throws (a multi-set-ID
     * binding still counts as "binds"; the loud path is {@link #get}).
''','''     * candidate that binds the fetched class. Never throws (a multi-set-ID
     * binding still counts as "binds", and so does a set lite cannot write;
     * the loud path is {@link #get}).
'''),
('''        if (!mapping.bindings().ofClass(classFqn).isEmpty()) {
            return true;
        }
''','''        if (!mapping.bindings().ofClass(classFqn).isEmpty() || mapping.facts().withheld().contains(classFqn)) {
            return true;
        }
'''),
])
sub(M+'normalizer/MappingNormalizer.java',[
('''     * another between. Step 4 keeps a property's refusal on the pipeline for every reader to raise.
''','''     * another between.
'''),
])
sub(M+'normalizer/Pipeline.java',[
('''    /** What lite cannot write of a line's own part of the pipeline: its value is refused with it. */
    final Map<PropertyMapping, com.legend.error.NotImplementedException> unwritten = new java.util.IdentityHashMap<>();
    /** What lite cannot write of a chain an expression takes: what reads the chain is refused with it. */
    private final Map<Written, com.legend.error.NotImplementedException> unreached = new java.util.HashMap<>();
''','''    /** What lite cannot write of a line's own part of the pipeline: its value is refused with it. Read-only and empty
     *  until {@link #unwritten} records one. */
    Map<PropertyMapping, com.legend.error.NotImplementedException> unwritten = Map.of();
    /** What lite cannot write of a chain an expression takes: what reads the chain is refused with it. Read-only and
     *  empty until {@link #unreached} records one. */
    private Map<Written, com.legend.error.NotImplementedException> unreached = Map.of();
'''),
('''    /** An expression over the rows takes {@code chain}, which lite cannot write. */
    void unreached(ResolvedSet.Chain chain, com.legend.error.NotImplementedException gap) {
        unreached.putIfAbsent(written(chain), gap);
    }
''','''    /** Line {@code pm}'s own part of the pipeline is one lite cannot write. */
    void unwritten(PropertyMapping pm, com.legend.error.NotImplementedException gap) {
        if (unwritten.isEmpty()) {
            unwritten = new java.util.IdentityHashMap<>();
        }
        unwritten.put(pm, gap);
    }

    /** An expression over the rows takes {@code chain}, which lite cannot write. */
    void unreached(ResolvedSet.Chain chain, com.legend.error.NotImplementedException gap) {
        if (unreached.isEmpty()) {
            unreached = new java.util.HashMap<>();
        }
        unreached.putIfAbsent(written(chain), gap);
    }
'''),
])
