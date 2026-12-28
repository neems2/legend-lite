def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b,*n in pairs:
        n=n[0] if n else 1
        assert s.count(a)==n,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('resolver/ClassSources.java',[
('''        SetFound found = findSet(mapping, classFqn, setId, visited);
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
''','''        Answer found = answer(mapping, classFqn, setId, visited);
        return found == null ? null : found.binding();
    }

    /** What {@link #findBinding} finds: the binding of the set it looks for, null where that set is withheld, so that
     *  no other is taken for it. */
    private record Answer(MappingDefinition.@com.legend.base.Nullable ClassBinding binding) {
    }

    private @com.legend.base.Nullable Answer answer(MappingDefinition mapping, String classFqn,
            @com.legend.base.Nullable String setId, LinkedHashSet<String> visited) {
        if (setId == null && mapping.facts().withheld().contains(classFqn)) {
            return new Answer(null);
        }
'''),
('return new SetFound(local.get(0));','return new Answer(local.get(0));'),
('        SetFound last = null;\n','        Answer last = null;\n'),
('            SetFound found = findSet(inner, classFqn, setId, visited);\n','            Answer found = answer(inner, classFqn, setId, visited);\n'),
])
sub('normalizer/MappingLedger.java',[
('''    /** The set {@code classFqn} is mapped by, its root or its only one, has no binding, for {@code why}. */
    void withhold(String classFqn, Withheld why) {
        poison(new com.legend.model.PoisonKey.ForClass(classFqn), why);
        withheld.add(classFqn);
    }
''','''    /** {@code set}, the one its class is read through (its root or its only one), has no binding, for {@code why}. */
    void withhold(com.legend.model.ClassMapping set, Withheld why) {
        poison(new com.legend.model.PoisonKey.ForClass(set.className()), why);
        poison(new com.legend.model.PoisonKey.ForSet(set.className(), ResolvedMapping.idOf(set)), why);
        withheld.add(set.className());
    }
'''),
])
sub('normalizer/MappingNormalizer.java',[
('ledger.withhold(cm.className(), new Withheld(invalid, null));','ledger.withhold(cm, new Withheld(invalid, null));'),
('ledger.withhold(cm.className(), Withheld.by(e));','ledger.withhold(cm, Withheld.by(e));'),
])
