# fix.py <core/src/main/java/com/legend>: a mapping's sets grouped by class once, for the check of its model joins
import sys
O=sys.argv[1]+'/'
def ed(p,prs):
    s=open(O+p).read()
    for a,b in prs:
        assert s.count(a)==1,(p,s.count(a),a[:90]); s=s.replace(a,b)
    open(O+p,'w').write(s)
ed('compiler/KnowledgeLayer.java',[('''    private java.util.Set<String> reach(String cls) {
''','''    /** {@code cls} and every class it is a subtype of, by {@link #isSubtype}. */
    public java.util.Set<String> selfAndSupertypes(String cls) {
        return reach(cls);
    }

    private java.util.Set<String> reach(String cls) {
''')])
ed('normalizer/M2mTypings.java',[
('''        List<com.legend.model.MappingExpansion.ModelJoinTyping> out = new ArrayList<>();
        for (com.legend.model.AssociationMapping am : pp.associationMappings()) {
''','''        List<com.legend.model.MappingExpansion.ModelJoinTyping> out = new ArrayList<>();
        java.util.Map<String, List<JoinSet>> sets = null;
        for (com.legend.model.AssociationMapping am : pp.associationMappings()) {
'''),
('''            List<com.legend.model.MappingExpansion.Program> programs = new ArrayList<>();
            for (JoinSet source : joinSets(pp, head(ad.property2().targetClass()), model)) {
                for (JoinSet target : joinSets(pp, head(ad.property1().targetClass()), model)) {
''','''            if (sets == null) {
                sets = joinSets(pp, model);
            }
            List<JoinSet> targets = setsOf(head(ad.property1().targetClass()), sets);
            List<com.legend.model.MappingExpansion.Program> programs = new ArrayList<>();
            for (JoinSet source : setsOf(head(ad.property2().targetClass()), sets)) {
                for (JoinSet target : targets) {
'''),
('''    /** The sets of {@code classFqn} or a subtype of it, the mapping's own then its includes', with their local
     *  properties. */
    private static List<JoinSet> joinSets(ResolvedMapping pp, @com.legend.base.Nullable String classFqn,
            ModelBuilder model) {
        List<JoinSet> out = new ArrayList<>();
        if (classFqn == null) {
            return out;
        }
        List<ClassMapping> sets''','''    /** The sets of {@code classFqn} or a subtype of it, of {@code sets}. */
    private static List<JoinSet> setsOf(@com.legend.base.Nullable String classFqn,
            java.util.Map<String, List<JoinSet>> sets) {
        return classFqn == null ? List.of() : sets.getOrDefault(classFqn, List.of());
    }

    /** The mapping's sets, its own then its includes', with their local properties: each under its class and every
     *  class above it. */
    private static java.util.Map<String, List<JoinSet>> joinSets(ResolvedMapping pp, ModelBuilder model) {
        java.util.Map<String, List<JoinSet>> out = new java.util.HashMap<>();
        List<ClassMapping> sets'''),
('''            if (!cm.className().equals(classFqn) && !model.knowledge().isSubtype(cm.className(), classFqn)) {
                continue;
            }
            java.util.Map<String, ClassMapping.Pure.LocalType> locals''','''            java.util.Map<String, ClassMapping.Pure.LocalType> locals'''),
('''            out.add(new JoinSet(cm.className(), java.util.Collections.unmodifiableMap(locals)));
        }
''','''            JoinSet set = new JoinSet(cm.className(), java.util.Collections.unmodifiableMap(locals));
            for (String each : model.knowledge().selfAndSupertypes(cm.className())) {
                out.computeIfAbsent(each, k -> new ArrayList<>()).add(set);
            }
        }
''')])
