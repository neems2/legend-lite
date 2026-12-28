import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
O='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/'
def e(path,*rs):
    s=open(O+path,encoding='utf-8').read()
    for a,b in rs:
        assert s.count(a)==1,(path,s.count(a),a[:90]); s=s.replace(a,b)
    open(O+path,'w',encoding='utf-8').write(s)
N='main/java/com/legend/normalizer/'
e(N+'Pipeline.java',('''    /** Of a {@code ~groupBy} set whose rows are grouped, the name each column of the main table that is a key has in
     *  them; null of any other rows. */
    @com.legend.base.Nullable Map<String, String> groupKeys;
''','''    /** Of a {@code ~groupBy} set, the name each column of the main table that is a key has in the grouped rows, which its
     *  links navigate; null of any other set. */
    final @com.legend.base.Nullable Map<String, String> groupKeys;
'''),('''    Pipeline(BodyBuilder b, SetNode expr, MappingLedger ledger, LiftedViews views, SynthesizedNames.Section names,
            StoreRelation main) {
        this(b, expr, ledger, false, views, names, main);
    }
''','''    Pipeline(BodyBuilder b, SetNode expr, MappingLedger ledger, LiftedViews views, SynthesizedNames.Section names,
            StoreRelation main, @com.legend.base.Nullable Map<String, String> groupKeys) {
        this(b, expr, ledger, false, views, names, main, groupKeys);
    }
'''),('''            boolean view, LiftedViews views, SynthesizedNames.Section names, StoreRelation main) {
        this.b = b;
''','''            boolean view, LiftedViews views, SynthesizedNames.Section names, StoreRelation main,
            @com.legend.base.Nullable Map<String, String> groupKeys) {
        this.b = b;
        this.groupKeys = groupKeys;
'''),('return new Pipeline(b, expr, null, true, views, views.names(root.db()), root);','return new Pipeline(b, expr, null, true, views, views.names(root.db()), root, null);'))
e(N+'SetWalk.java',('''        this.p = new Pipeline(b, sourceOverride != null ? sourceOverride : b.table(mainDb, mainTable), ledger,
                md.views(), md.names(), main);
''','''        this.p = new Pipeline(b, sourceOverride != null ? sourceOverride : b.table(mainDb, mainTable), ledger,
                md.views(), md.names(), main,
                rcm.groupBy().isEmpty() ? null : GroupBySynthesis.groupedKeyColumnNames(rcm, mainTable));
'''),('''                        p.names, p.main), inner, through, tree.kept(), md);
''','''                        p.names, p.main, null), inner, through, tree.kept(), md);
'''),('''                p.groupKeys = GroupBySynthesis.groupedKeyColumnNames(rcm, java.util.Objects.requireNonNull(mainTable));
''',''))
e(N+'JoinChainEmission.java',('''        if (pipeline != null && pipeline.groupKeys != null) {
            GroupBySynthesis.requireKeys(''','''        if (pipeline != null && pipeline.groupKeys != null && propName != null) {
            GroupBySynthesis.requireKeys('''))
e('main/java/com/legend/compiler/spec/BodyBuilder.java',('ResolvedNames.form(function, referents).orElse(null) == CoreFn.NAVIGATE','ResolvedNames.form(function, referents).filter(form -> form == CoreFn.NAVIGATE).isPresent()'))
e('test/java/com/legend/FallbackLedgerTest.java',('''            // "a table" (5 -> 4). The package's total goes from 28 to 27
            Map.entry("MappingNormalizer.java", 4),
''','''            // "a table" (5 -> 4). The package's total goes from 28 to 27
            // 2026-12-27, the same design, item 2.1b: whether a call is a navigation is asked where a set's lines are
            // built (compiler.spec.BodyBuilder), as a yes or no, and no longer takes a name that is no form's for an
            // answer (4 -> 3). The package's total goes from 27 to 26
            Map.entry("MappingNormalizer.java", 3),
'''))
