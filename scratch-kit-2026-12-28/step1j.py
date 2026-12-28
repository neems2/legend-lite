def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('normalizer/MappingLedger.java',[
('''    private int written;

    /** How many times''','''    /** The classes {@link #withhold} was told of. */
    private final Set<String> withheld = new java.util.HashSet<>();

    /** The set {@code classFqn} is mapped by, its root or its only one, has no binding, for {@code why}. */
    void withhold(String classFqn, Withheld why) {
        poison(new com.legend.model.PoisonKey.ForClass(classFqn), why);
        withheld.add(classFqn);
    }

    private int written;

    /** How many times'''),
('''                poisons, mixedUnions, unionKeyThreads,
''','''                poisons, withheld, mixedUnions, unionKeyThreads,
'''),
])
sub('normalizer/MappingNormalizer.java',[
('''            if (invalid != null) {
                ledger.poison(new PoisonKey.ForClass(cm.className()), invalid);
                continue;
''','''            if (invalid != null) {
                ledger.withhold(cm.className(), new Withheld(invalid, null));
                continue;
'''),
('''                ledger.poison(new PoisonKey.ForClass(cm.className()), Withheld.by(e));
                continue;
''','''                ledger.withhold(cm.className(), Withheld.by(e));
                continue;
'''),
])
sub('model/MappingDefinition.java',[
('''     * the binding is withheld and the reason raises at use), the
     * mixed-kind Operation unions''','''     * the binding is withheld and the reason raises at use), the classes
     * whose own set, the root or the only one, is so withheld (no other set
     * of theirs answers for it), the
     * mixed-kind Operation unions'''),
('''            java.util.Map<PoisonKey, Withheld> poisons,
            java.util.Map<String, List<String>> mixedUnions,
''','''            java.util.Map<PoisonKey, Withheld> poisons,
            java.util.Set<String> withheld,
            java.util.Map<String, List<String>> mixedUnions,
'''),
('''        public static final NormalizationFacts NONE = new NormalizationFacts(
                java.util.Map.of(), java.util.Map.of(), java.util.Map.of(),
                java.util.Map.of(), java.util.Map.of());
''','''        public static final NormalizationFacts NONE = new NormalizationFacts(
                java.util.Map.of(), java.util.Set.of(), java.util.Map.of(), java.util.Map.of(),
                java.util.Map.of(), java.util.Map.of());
'''),
('''            poisons = poisons == null ? java.util.Map.of() :''','''            withheld = java.util.Set.copyOf(withheld);
            poisons = poisons == null ? java.util.Map.of() :'''),
])
sub('resolver/ClassSources.java',[
('''                                                       @com.legend.base.Nullable String setId,
                                                       LinkedHashSet<String> visited) {
        List<MappingDefinition.ClassBinding> local = new ArrayList<>();
''','''                                                       @com.legend.base.Nullable String setId,
                                                       LinkedHashSet<String> visited) {
        if (setId == null && mapping.facts().withheld().contains(classFqn)) {
            return null;    // the rows are of a set that has no binding, and no other set's
        }
        List<MappingDefinition.ClassBinding> local = new ArrayList<>();
'''),
('''            @com.legend.base.Nullable Withheld withheld = ctx.mappingPoison(mappingFqn, classFqn).orElse(null);
            throw Withheld''','''            @com.legend.base.Nullable Withheld withheld = withheld(List.of(mappingFqn), classFqn).values().stream()
                    .findFirst().orElse(null);
            throw Withheld'''),
])
