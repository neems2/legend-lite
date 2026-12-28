import re
R='/tmp/claude-0/s/042001204567/scratchpad/wt/p633/core/src/main/java/com/legend/normalizer/'
def edit(name, pairs):
    p=R+name; s=open(p).read()
    for old,new in pairs:
        assert s.count(old)==1,(name,s.count(old),old[:90])
        s=s.replace(old,new)
    open(p,'w').write(s)

edit('ResolvedSet.java',[
('''    /** The condition of {@code filter}, of the database {@code db}, over the rows the chain {@code through} finds from
     *  {@code main}, each column on the table it is of; null where lite lands the chain nowhere. {@code set}: the
     *  mapping whose class the filter is of, null where it is a view's. */
    static @Nullable Found<RelationalOperation> kept(DatabaseDefinition.FilterDefinition filter, String db,
            Chain through, StoreRelation main, @Nullable ResolvedMapping set, ModelBuilder model) {
        String end = through.endFrom(main.table());
        return end == null ? null : Found.of(() -> ViewRelation.onItsTables(
                JoinChainEmission.nullSafe(filter.condition(), db, model), end, main.db(), main.table(), set, model));
    }
''','''    /** The chains {@code op}, an expression over the rows of {@code from}, takes, in order, put in {@code into}:
     *  {@code property} is the one a refusal of theirs names, if any. */
    static void navigations(RelationalOperation op, @Nullable String property, @Nullable StoreRelation from,
            @Nullable ResolvedMapping md, ModelBuilder model, LiftedViews views, List<Chain> into) {
        JoinChainEmission.eachNavigation(op, nav -> into.add(chain(nav, property, from, md, model, views)));
    }

    /** The condition of {@code filter}, of the database {@code db}, over the rows the chain {@code through} finds from
     *  {@code main}, each column on the table it is of; null where lite lands the chain nowhere. {@code set}: the
     *  mapping whose class the filter is of, null where it is a view's. */
    static @Nullable Condition kept(DatabaseDefinition.FilterDefinition filter, String db, Chain through,
            StoreRelation main, @Nullable ResolvedMapping set, ModelBuilder model, LiftedViews views) {
        String end = through.endFrom(main.table());
        if (end == null) {
            return null;
        }
        Found<RelationalOperation> read = Found.of(() -> ViewRelation.onItsTables(
                JoinChainEmission.nullSafe(filter.condition(), db, model), end, main.db(), main.table(), set, model));
        List<Chain> joins = new ArrayList<>(0);
        if (read.value() != null) {
            navigations(read.value(), null, main, set, model, views, joins);
        }
        return new Condition(read, joins);
    }
'''),
('''    /** A direct {@code ~filter}'s condition as the set reads it ({@link MappingNormalizer#directCondition}), and the
     *  joins it takes. {@code read} has no value where the condition cannot be read, and where the set has no main
     *  table: the joins are then those of the condition as it is written. */
''','''    /** A {@code ~filter}'s condition as its rows are read ({@link MappingNormalizer#directCondition}, a direct one's;
     *  {@link #kept}, one's through joins), and the joins it takes. {@code read} has no value where the condition
     *  cannot be read, and where the set has no main table: a direct one's joins are then those of the condition as
     *  it is written. */
'''),
('''    private final @Nullable Found<RelationalOperation> kept;
''','''    private final @Nullable Condition kept;
'''),
('''            @Nullable Found<RelationalOperation> kept, boolean innerMainMissing, Routed routed, Routes routes,
''','''            @Nullable Condition kept, boolean innerMainMissing, Routed routed, Routes routes,
'''),
('''    @Nullable Found<RelationalOperation> kept() {
''','''    @Nullable Condition kept() {
'''),
('''            Found<RelationalOperation> kept = null;
''','''            Condition kept = null;
'''),
('''                            : ResolvedSet.kept(filter.get(), db, throughFilter, main, md, model);
''','''                            : ResolvedSet.kept(filter.get(), db, throughFilter, main, md, model, md.views());
'''),
('''        private void navigations(RelationalOperation op, List<Chain> into) {
            JoinChainEmission.collectJoinNavigations(op, navigations);
            for (RelationalOperation.JoinNavigation nav : navigations) {
                into.add(ResolvedSet.chain(nav, null, main, md, model, md.views()));
            }
            navigations.clear();
        }
''','''        private void navigations(RelationalOperation op, List<Chain> into) {
            ResolvedSet.navigations(op, null, main, md, model, md.views(), into);
        }
'''),
('''        /** The navigations of the expression in hand. */
        private final List<RelationalOperation.JoinNavigation> navigations = new ArrayList<>();
''',''),
('''                    Chain own = chain(jtc.joins(), jtc.database(), null);
                    if (main != null) {
                        own = own.ending(jtc.terminalColumn(), main, model);
                    }
''','''                    Chain own = chain(jtc.joins(), jtc.database(), null);
'''),
])

p=R+'JoinChainEmission.java'; s=open(p).read()
a=s.index('    static void collectJoinNavigations(RelationalOperation op,'); b=s.index('    /**\n     * The (INNER)-typed mapping ~filter as a ROW-EXPLODING source relation:')
s=s[:a]+'''    /** Each join navigation in {@code op}, an outer one before those in what it reads, is given to {@code met}. */
    static void eachNavigation(RelationalOperation op,
            java.util.function.Consumer<RelationalOperation.JoinNavigation> met) {
        switch (op) {
            case RelationalOperation.JoinNavigation jn -> {
                met.accept(jn);
                if (jn.terminal() != null) {
                    eachNavigation(jn.terminal(), met);
                }
            }
            case RelationalOperation.FunctionCall fc -> fc.args().forEach(a -> eachNavigation(a, met));
            case RelationalOperation.Comparison cmp -> {
                eachNavigation(cmp.left(), met);
                eachNavigation(cmp.right(), met);
            }
            case RelationalOperation.BooleanOp bo -> {
                eachNavigation(bo.left(), met);
                eachNavigation(bo.right(), met);
            }
            case RelationalOperation.IsNull n -> eachNavigation(n.operand(), met);
            case RelationalOperation.IsNotNull n -> eachNavigation(n.operand(), met);
            case RelationalOperation.Group g -> eachNavigation(g.inner(), met);
            case RelationalOperation.ArrayLiteral a -> a.elements().forEach(e -> eachNavigation(e, met));
            case RelationalOperation.Lambda lam -> eachNavigation(lam.body(), met);
            case RelationalOperation.LambdaParam ignored -> { }
            case RelationalOperation.ColumnRef ignored -> { }
            case RelationalOperation.TargetColumnRef ignored -> { }
            case RelationalOperation.Literal ignored -> { }
        }
    }

'''+s[b:]
for old,new in [
('''            @com.legend.base.Nullable Found<RelationalOperation> kept, SetNode.Row row) {
        RelationalOperation condition = Objects.requireNonNull(kept, "the condition of a chain that lands").found();
''','''            ResolvedSet.@com.legend.base.Nullable Condition kept, SetNode.Row row) {
        Objects.requireNonNull(kept, "the condition of a chain that lands").joins().forEach(p::navigates);
        RelationalOperation condition = kept.read().found();
'''),
('''            @com.legend.base.Nullable Found<RelationalOperation> kept,
            @com.legend.base.Nullable ResolvedMapping md) {
''','''            ResolvedSet.@com.legend.base.Nullable Condition kept,
            @com.legend.base.Nullable ResolvedMapping md) {
'''),
]:
    assert s.count(old)==1,(s.count(old),old[:80]); s=s.replace(old,new)
open(p,'w').write(s)

edit('Pipeline.java',[
('''    /** What a chain's slot reads, of one an expression reads another table's column at the end of. */
    private final Map<String, StoreRelation> endOfSlot = new java.util.HashMap<>();
''','''    /** The chains the expressions over its rows take, as the load step resolved them, by how each is written. */
    private final Map<Written, ResolvedSet.Chain> navigated = new java.util.HashMap<>();
'''),
('''                chain.written()), slot);
        if (chain.end() != null) {
            endOfSlot.put(slot, chain.end());
        }
    }
''','''                chain.written()), slot);
    }

    /** An expression over the rows takes {@code chain}, and is translated after this. The chain is not carried for it:
     *  one no line carries is a gap where the expression reads it. */
    void navigates(ResolvedSet.Chain chain) {
        navigated.merge(new Written(java.util.Objects.requireNonNull(chain.db(), "a chain over the pipeline's rows"),
                chain.written()), chain, (one, other) -> one.end() != null ? one : other);
    }
'''),
('''                String slot = slotOfChain.get(new Written(db != null ? db : main.db(), chain));
                if (slot == null) {
                    throw notHoisted(chain);
                }
                return new RelOpTranslator.Hoisted(slot, java.util.Objects.requireNonNull(
                        aliasToTargetTable.get(slot), "a slot reads a table"), endOfSlot.get(slot));
''','''                Written written = new Written(db != null ? db : main.db(), chain);
                String slot = slotOfChain.get(written);
                if (slot == null) {
                    throw notHoisted(chain);
                }
                return new RelOpTranslator.Hoisted(slot, java.util.Objects.requireNonNull(
                        aliasToTargetTable.get(slot), "a slot reads a table"), java.util.Objects.requireNonNull(
                                navigated.get(written), "a chain an expression takes is resolved at load").end());
'''),
])

edit('SetWalk.java',[
('''        for (ResolvedSet.Chain chain : chains) {
            JoinChainEmission.walkChain(p, chain, null, null, mainTable, md, held);
        }
''','''        for (ResolvedSet.Chain chain : chains) {
            JoinChainEmission.walkChain(p, chain, null, null, mainTable, md, held);
            if (p != null) {
                p.navigates(chain);
            }
        }
'''),
])

edit('ViewRelation.java',[
('''        Found<RelationalOperation> filterKeeps = null;
''','''        ResolvedSet.Condition filterKeeps = null;
'''),
('''                    through.filter() instanceof com.legend.model.FilterPointer.Cross c ? c.db() : db, chain, root,
                    null, model);
''','''                    through.filter() instanceof com.legend.model.FilterPointer.Cross c ? c.db() : db, chain, root,
                    null, model, views);
'''),
('''        for (Hoist hoist : hoists) {
            hoist.onto(vp);
        }
''','''        for (Hoist hoist : hoists) {
            hoist.onto(vp);
            vp.navigates(hoist.chain());
        }
'''),
('''        List<RelationalOperation.JoinNavigation> navigations = new ArrayList<>();
        JoinChainEmission.collectJoinNavigations(op, navigations);
        for (RelationalOperation.JoinNavigation nav : navigations) {
            into.add(new Hoist(of, ResolvedSet.chain(nav, of, root, null, model, views)));
        }
''','''        List<ResolvedSet.Chain> chains = new ArrayList<>();
        ResolvedSet.navigations(op, of, root, null, model, views, chains);
        chains.forEach(chain -> into.add(new Hoist(of, chain)));
'''),
])
