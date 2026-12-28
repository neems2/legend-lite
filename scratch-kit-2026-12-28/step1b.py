def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:90])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('model/SetNode.java',[
('''            case Trusted ignored -> new Trusted(children.get(0));
            case Row ignored -> this;
''','''            case Trusted ignored -> new Trusted(children.get(0));
            case Unsupported ignored -> this;
            case Row ignored -> this;
'''),
])
sub('normalizer/Pipeline.java',[
('''    final Map<PropertyMapping, String> distinctValues = new java.util.IdentityHashMap<>();
''','''    final Map<PropertyMapping, String> distinctValues = new java.util.IdentityHashMap<>();
    /** What lite cannot write of a line's own part of the pipeline: its value is refused with it. */
    final Map<PropertyMapping, com.legend.error.NotImplementedException> unwritten = new java.util.IdentityHashMap<>();
    /** What lite cannot write of a chain an expression takes: what reads the chain is refused with it. */
    private final Map<Written, com.legend.error.NotImplementedException> unreached = new java.util.HashMap<>();
'''),
('''    void navigates(ResolvedSet.Chain chain) {
        navigated.merge(new Written(java.util.Objects.requireNonNull(chain.db(), "a chain over the pipeline's rows"),
                chain.written()), chain, (one, other) -> one.end() != null ? one : other);
    }
''','''    void navigates(ResolvedSet.Chain chain) {
        navigated.merge(written(chain), chain, (one, other) -> one.end() != null ? one : other);
    }

    /** An expression over the rows takes {@code chain}, which lite cannot write. */
    void unreached(ResolvedSet.Chain chain, com.legend.error.NotImplementedException gap) {
        unreached.putIfAbsent(written(chain), gap);
    }

    private static Written written(ResolvedSet.Chain chain) {
        return new Written(java.util.Objects.requireNonNull(chain.db(), "a chain over the pipeline's rows"),
                chain.written());
    }

    /** Takes back what was written since the pipeline was {@code before} and had {@code slots} slots. */
    void withdraw(SetNode before, int slots) {
        expr = before;
        for (String slot : List.copyOf(aliasToTargetTable.keySet()).subList(slots, aliasToTargetTable.size())) {
            aliasToTargetTable.remove(slot);
            classSlots.remove(slot);
            joined.remove(slot);
            slotOfStep.values().remove(slot);
        }
    }
'''),
])
s=open('normalizer/Pipeline.java',encoding='utf-8').read()
i=s.index('            @Override public RelOpTranslator.Hoisted hoisted('); j=s.index('                String slot = slotAfter(resolved, chain.size());')
print(s[i:j])
