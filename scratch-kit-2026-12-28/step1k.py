def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('resolver/ClassSources.java',[
('''    MappingDefinition.@com.legend.base.Nullable ClassBinding findBinding(MappingDefinition mapping,
                                                       String classFqn,
                                                       @com.legend.base.Nullable String setId,
                                                       LinkedHashSet<String> visited) {
        if (setId == null && mapping.facts().withheld().contains(classFqn)) {
            return null;    // the rows are of a set that has no binding, and no other set's
        }
''','''    MappingDefinition.@com.legend.base.Nullable ClassBinding findBinding(MappingDefinition mapping,
                                                       String classFqn,
                                                       @com.legend.base.Nullable String setId,
                                                       LinkedHashSet<String> visited) {
        SetFound found = findSet(mapping, classFqn, setId, visited);
        return found == null ? null : found.binding();
    }

    /** A set as {@link #findBinding} finds it: its binding, null where it has none (what lite cannot write of it is
     *  withheld), so that no other set is taken for it. */
    private record SetFound(MappingDefinition.@com.legend.base.Nullable ClassBinding binding) {
    }

    private @com.legend.base.Nullable SetFound findSet(MappingDefinition mapping, String classFqn,
            @com.legend.base.Nullable String setId, LinkedHashSet<String> visited) {
        if (setId == null && mapping.facts().withheld().contains(classFqn)) {
            return new SetFound(null);
        }
'''),
('''            // ids across a closure are rejected at Phase E (R5), as the
            // engine's compiler rejects them
            return local.get(0);
        }
''','''            // ids across a closure are rejected at Phase E (R5), as the
            // engine's compiler rejects them
            return new SetFound(local.get(0));
        }
'''),
('''        MappingDefinition.ClassBinding last = null;
        for (MappingInclude inc : mapping.includes()) {
            if (visited.contains(inc.mappingPath())) {
                continue;
            }
            MappingDefinition inner = ctx.findMapping(inc.mappingPath()).orElseThrow(() ->
                    new MappingResolutionException("mapping '" + mapping.qualifiedName()
                            + "' includes unknown mapping '" + inc.mappingPath() + "'"));
            MappingDefinition.ClassBinding found = findBinding(inner, classFqn, setId, visited);
''','''        SetFound last = null;
        for (MappingInclude inc : mapping.includes()) {
            if (visited.contains(inc.mappingPath())) {
                continue;
            }
            MappingDefinition inner = ctx.findMapping(inc.mappingPath()).orElseThrow(() ->
                    new MappingResolutionException("mapping '" + mapping.qualifiedName()
                            + "' includes unknown mapping '" + inc.mappingPath() + "'"));
            SetFound found = findSet(inner, classFqn, setId, visited);
'''),
])
