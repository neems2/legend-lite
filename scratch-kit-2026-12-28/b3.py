import sys
R='/home/user/legend-lite/core/src/main/java/com/legend/normalizer/'
def edit(f, pairs):
    p=R+f; s=open(p).read()
    for i,(old,new) in enumerate(pairs):
        if s.count(old)!=1: sys.exit(f"{f} #{i}: {s.count(old)} matches: {old[:110]!r}")
        s=s.replace(old,new)
    open(p,'w').write(s)
def cut(f, start, end, new):
    p=R+f; s=open(p).read()
    if s.count(start)!=1: sys.exit(f"{f}: {s.count(start)} matches of start: {start[:100]!r}")
    a=s.index(start); b=s.index(end,a+len(start))
    open(p,'w').write(s[:a]+new+s[b:])

edit('Pipeline.java', [
('''    /** Routed class-typed navigations: property -> per-PM route entries
     * (target union-member ordinal + join), classified from each PM's
     * OWN {@code Join.targetSetId} (audit 11: the name-keyed map lost
     * same-named duplicates). ONE navigate per property emits the OR
     * over ALL entries, each target-side member-suffixed
     * ({@code FirmID_1}) so exactly the routed members' threads match. */
    final Map<String, List<UnionSynthesis.UnionRoute>> unionRoutes = new LinkedHashMap<>();
    /** Routed properties DROPPED from this synthesis (unresolvable or
     * unsupported route shape — reason on the poison ledger). Their PMs
     * emit nothing and bind no field; demand fails loudly. */
    final Set<String> droppedRoutedProps = new HashSet<>();
''','''    /** The properties navigated through routes ({@link Routes}): one navigation each, which carries them all. */
    final Map<String, Routes.Several> routes = new HashMap<>();
'''),
])

# the chain writer
cut('JoinChainEmission.java','''    /**
     * PER-ARM routed chains (push-into-arm): the member routes diverge, so
''','''    /**
     * One join chain, walked once''','''    /**
     * Emit one physical join chain, a view's or a {@code ~filter}'s: each hop a clean-sheet {@code join} step that
     * binds a sub-row. Shared chain prefixes dedup via {@link Pipeline#pathToSlot}.
     */
    static void emitJoinChain(Pipeline p, List<JoinChainElement> hops, @com.legend.base.Nullable String chainDb,
            @com.legend.base.Nullable String propName, String mainDb, String mainTable, ModelBuilder model,
            @com.legend.base.Nullable ResolvedMapping md) {
        walkChain(p, ResolvedSet.chain(hops, chainDb, propName, mainDb, model, md), propName, null, mainDb,
                mainTable, model, md, false, null, false);
    }

''')
edit('JoinChainEmission.java', [
('''     * lite's ends the rule for this chain, never the walk. {@code declaredType}: what the class of the line
     * declares the property {@code propName} to hold, read where the chain ends at a class.
     */''','''     * lite's ends the rule for this chain, never the walk. {@code declaredType}: what the class of the line
     * declares the property {@code propName} to hold, read where the chain ends at a class, by a navigation there;
     * {@code pin}: the set the line names, null where it names none.
     */'''),
('''            @com.legend.base.Nullable ResolvedMapping md, boolean classTypedTerminus,
            @com.legend.base.Nullable String routedSetId, boolean fromTable) {
''','''            @com.legend.base.Nullable ResolvedMapping md, boolean classTypedTerminus,
            ResolvedSet.@com.legend.base.Nullable Pin pin, boolean fromTable) {
'''),
('''        List<JoinChainElement> hops = chain.written();
        // the hops the pipeline carries: all of them, or a per-arm route's first
        List<JoinChainElement> written = hops;
        if (pipeline != null && classTypedTerminus && propName != null) {
''','''        List<JoinChainElement> hops = chain.written();
        // the hops the pipeline carries: all of them; the first alone where the property's routes part before their
        // last, each joining the rest of its chain inside itself
        int carried = hops.size();
        if (pipeline != null && classTypedTerminus && propName != null) {
'''),
('''            targetClassFqn = classTypedTarget(declaredType, model);
            List<UnionSynthesis.UnionRoute> routeEntries = propName == null
                    ? null : p.unionRoutes.get(propName);
            if (targetClassFqn != null && routedSetId != null
                    && (routeEntries == null || routeEntries.size() == 1)
                    && Objects.requireNonNull(owner).mainOf(targetClassFqn) == null
                    && owner.set(routedSetId)
                            instanceof ClassMapping routed
                    && !routed.className().equals(targetClassFqn)
                    && model.knowledge().isSubtype(routed.className(), targetClassFqn)) {
                targetClassFqn = routed.className();
                // the navigation is no longer a union route: its target
                // rows are the member's own extent, keys unsuffixed
                p.unionRoutes.remove(propName);
            }
        }
        if (pipeline != null) {
            written = perArmHops(pipeline, propName, targetClassFqn, hops);
        }
        int lastIdx = written.size() - 1;
''','''            targetClassFqn = classTypedTarget(declaredType, model);
            Routes.Several several = p.routes.get(propName);
            if (targetClassFqn != null && pin != null && pin.landing() != null
                    && (several == null || several.routes().size() == 1)) {
                // the navigation's rows are the named set's own, through no route
                targetClassFqn = pin.landing();
                p.routes.remove(propName);
            } else if (targetClassFqn != null && several != null && several.parted()) {
                carried = Math.min(1, carried);
            }
        }
        int lastIdx = carried - 1;
'''),
('''            Pipeline building = i < written.size() ? pipeline : null;
''','''            Pipeline building = i < carried ? pipeline : null;
'''),
('''                // ROUTED union navigation: ONE navigate carries the OR over
                // ALL the property's route entries, each entry's condition
                // built from ITS OWN join with target-side reads suffixed by
                // ITS member ordinal (engine `<col>_<i>`) — exactly the
                // routed members' threads carry keys, the others read NULL.
                List<UnionSynthesis.UnionRoute> routes = propName == null ? null
                        : p.unionRoutes.get(propName);
                SetNode.Lambda navCond = condLambda;
                if (routes != null) {
''','''                Routes.Several several = propName == null ? null : p.routes.get(propName);
                if (several != null) {
'''),
('''                            List.of(p.expr, slot, new SetNode.Many(routeList(p, routes,
                                    propName, prevTable, prevAlias, setTable, s, t, model,
                                    Objects.requireNonNull(owner)))));
                } else {
                    p.expr = SetNodes.exact(Pure.Lite.LEGACY_NAVIGATE,
                            routedSetId == null || com.legend.model.SetId.isDefault(routedSetId, targetClassFqn)
                                    ? List.of(p.expr, slot, targetRows, navCond)
                                    : List.of(p.expr, slot, targetRows, navCond, new SetNode.Text(routedSetId)));
                }
''','''                            List.of(p.expr, slot, new SetNode.Many(routeList(p, several,
                                    propName, prevTable, prevAlias, setTable, s, t, model,
                                    Objects.requireNonNull(owner)))));
                } else {
                    p.expr = SetNodes.exact(Pure.Lite.LEGACY_NAVIGATE,
                            pin == null || com.legend.model.SetId.isDefault(pin.setId(), targetClassFqn)
                                    ? List.of(p.expr, slot, targetRows, condLambda)
                                    : List.of(p.expr, slot, targetRows, condLambda, new SetNode.Text(pin.setId())));
                }
'''),
('''    private static List<SetNode> routeList(Pipeline p,
            List<UnionSynthesis.UnionRoute> routes, @com.legend.base.Nullable String propName,
''','''    private static List<SetNode> routeList(Pipeline p,
            Routes.Several several, @com.legend.base.Nullable String propName,
'''),
('''        boolean perArm = !UnionSynthesis.uniformChainedRoutes(
                UnionSynthesis.memberJoins(routes));
        List<SetNode> out = new ArrayList<>(routes.size());
        for (UnionSynthesis.UnionRoute route : routes) {
            PropertyMapping.Join j = route.join();
            List<JoinChainElement> chain = j.joins();
            UnionSynthesis.PinTarget pin = UnionSynthesis.resolvePin(md, j.targetSetId(), model);
            ClassMapping member = pin == null ? null : pin.set();
''','''        List<SetNode> out = new ArrayList<>(several.routes().size());
        for (Routes.Route route : several.routes()) {
            ResolvedSet.Chain chain = route.chain();
            NamedSet to = route.to();
            ClassMapping member = to == null ? null : to.set();
'''),
('''            if (rfMember == null && !(member instanceof ClassMapping.Relational)) {
                throw new NotImplementedException("route '" + propName + "[" + j.targetSetId()
                        + "]' targets a set that is not Relational; mapping=" + md.qualifiedName());
            }
            ClassMapping.Relational rm = member instanceof ClassMapping.Relational r0 ? r0 : null;
            LegacyMappingDefinition.TableReference memberMain = rm == null ? null
                    : rm.mainTable() != null ? rm.mainTable() : MappingNormalizer.inferMainTableQuiet(rm);
            if (rm != null && memberMain == null) {
                throw new NotImplementedException("route '" + propName + "[" + j.targetSetId()
                        + "]' targets a set with no main table; mapping=" + md.qualifiedName());
            }
            boolean inArm = perArm && chain.size() > 1;
            if (inArm && rfMember != null) {
                throw new NotImplementedException("route '" + propName + "[" + j.targetSetId()
                        + "]' pushes a chain into a ~func member; mapping=" + md.qualifiedName());
            }
            JoinChainElement hop = inArm ? chain.get(0) : chain.get(chain.size() - 1);
            String db = hop.databaseName() != null ? hop.databaseName() : j.database();
            DatabaseDefinition.JoinDefinition jd = model.findJoin(db, hop.joinName()).orElseThrow(() ->
                    MappingReferences.refused(MappingReferences.joinNotFound(hop.joinName(), db, propName,
                            md.qualifiedName())));
            if (inArm || prevAlias == null) {
                collectColumnsOf(mainTable, jd.operation(), p.joinKeys);   // each route starts from the set's table
            }
''','''            if (to == null || rfMember == null && !(member instanceof ClassMapping.Relational)) {
                throw new NotImplementedException("route '" + propName + "[" + route.setId()
                        + "]' targets a set that is not Relational; mapping=" + md.qualifiedName());
            }
            LegacyMappingDefinition.TableReference memberMain = to.main();
            if (rfMember == null && memberMain == null) {
                throw new NotImplementedException("route '" + propName + "[" + route.setId()
                        + "]' targets a set with no main table; mapping=" + md.qualifiedName());
            }
            int last = chain.written().size() - 1;
            boolean inArm = several.parted() && last > 0;
            if (inArm && rfMember != null) {
                throw new NotImplementedException("route '" + propName + "[" + route.setId()
                        + "]' pushes a chain into a ~func member; mapping=" + md.qualifiedName());
            }
            ResolvedSet.Hop hop = chain.hop(inArm ? 0 : last);
            String db = hop.db();
            RelationalOperation on = hop.join().operation();
            if (inArm || prevAlias == null) {
                collectColumnsOf(mainTable, on, p.joinKeys);   // each route starts from the set's table
            }
'''),
('''                List<UnionSynthesis.LiftMidStep> steps = UnionSynthesis.inboundArmSteps(
                        j, java.util.Objects.requireNonNull(propName), mm.table(), md, model);
''','''                List<UnionSynthesis.LiftMidStep> steps = UnionSynthesis.inboundArmSteps(
                        chain, java.util.Objects.requireNonNull(propName), mm.table(), md);
'''),
('''                scope.put(landing.table(), new SetNode.Read(t, landing.alias()));
                cond = RelOpTranslator.translate(
                        ViewRelation.declaredSpelling(jd.operation(), db, model),
''','''                scope.put(landing.table(), new SetNode.Read(t, landing.alias()));
                cond = RelOpTranslator.translate(
                        ViewRelation.declaredSpelling(on, db, model),
'''),
('''                RelOpTranslator.collectTablesIn(jd.operation(), tables);
                tables.remove(rPrev);
''','''                RelOpTranslator.collectTablesIn(on, tables);
                tables.remove(rPrev);
'''),
('''                        : MappingNormalizer.determineTargetTable(jd.operation(), rPrev,
                                hop.joinName(), propName, chain.size(), md.qualifiedName());
''','''                        : MappingNormalizer.determineTargetTable(on, rPrev,
                                hop.written().joinName(), propName, last + 1, md.qualifiedName());
'''),
('''                    scope.put(tgt, t);
                }
                cond = RelOpTranslator.translate(
                        ViewRelation.declaredSpelling(jd.operation(), db, model),
''','''                    scope.put(tgt, t);
                }
                cond = RelOpTranslator.translate(
                        ViewRelation.declaredSpelling(on, db, model),
'''),
('''            SetNode target = SetNodes.exact(
                    UnionSynthesis.memberFunction(java.util.Objects.requireNonNull(pin)),
                    List.of());
''','''            SetNode target = SetNodes.exact(to.function(), List.of());
'''),
('''        emitJoinChain(p, filter.joins(), filter.sourceDb(), /* propName */ null, mainDb, mainTable,
                r, model, md, /* classTypedTerminus */ false);
''','''        emitJoinChain(p, filter.joins(), filter.sourceDb(), /* propName */ null, mainDb, mainTable, model, md);
'''),
])
cut('JoinChainEmission.java','''    static void collectJoinNavigationsInPms(List<PropertyMapping> pms,
                                                   List<JoinNavSpec> out) {
''','''    static void collectColumnsOf(String table,''','')

edit('ViewRelation.java', [
('''                        vc0.name(), db, phys, r, model, md,
                        /*classTypedTerminus*/ false);
''','''                        vc0.name(), db, phys, model, md);
'''),
('''                        viewName + "_filter", db, phys, r, model, md,
                        /*classTypedTerminus*/ false);
''','''                        viewName + "_filter", db, phys, model, md);
'''),
('''                        viewName + "_groupBy", db, phys, r, model, md,
                        /*classTypedTerminus*/ false);
''','''                        viewName + "_groupBy", db, phys, model, md);
'''),
('''            JoinChainEmission.emitJoinChain(vp, through.joins(), through.sourceDb(), viewName + "_filter", db,
                    phys, r, model, md, /*classTypedTerminus*/ false);
''','''            JoinChainEmission.emitJoinChain(vp, through.joins(), through.sourceDb(), viewName + "_filter", db,
                    phys, model, md);
'''),
])

edit('SetWalk.java', [
('''    /** What a set's routes say of its chains. {@code routed}: the properties a routed join reaches, whose chains
     *  land where the routes say (per arm, or from the navigation's route list), in the pipeline alone.
     *  {@code held}: whether a chain is held to legend-pure's rule that each hop reads the table the chain has
     *  reached. */
    private record Routes(Set<String> routed, boolean held) {
    }

''',''),
('''    void decide() {
        innerSource();
        Routes routes = routes();
''','''    void decide() {
        innerSource();
        ResolvedSet.Routed routes = routes();
'''),
('''    private MappingNormalizer.@com.legend.base.Nullable RelationalParts passes(Routes routes) {
''','''    private MappingNormalizer.@com.legend.base.Nullable RelationalParts passes(ResolvedSet.Routed routes) {
'''),
('''        navigations(tree.inLines(), routes.held());
''','''        navigations(tree.inLines(), held(routes));
'''),
('''            Routes routes, Set<String> joinKeys, Set<String> lineSlots) {
''','''            ResolvedSet.Routed routes, Set<String> joinKeys, Set<String> lineSlots) {
'''),
('''            Writing into = w != null && !w.pipeline().droppedRoutedProps.contains(pm.propertyName())
''','''            Writing into = w != null && !tree.routes().dropped().containsKey(pm.propertyName())
'''),
('''            @com.legend.base.Nullable Declared declared, int at, Set<String> splicing,
            @com.legend.base.Nullable Pipeline p, Routes routes) {
        switch (pm) {
            case PropertyMapping.Join j -> JoinChainEmission.walkChain(
                    p != null && p.droppedRoutedProps.contains(j.propertyName()) ? null : p,
                    java.util.Objects.requireNonNull(line.chain()), j.propertyName(), type(declared, at), mainDb,
                    mainTable, model, md, true, j.targetSetId(),
                    routes.held() && !routes.routed().contains(j.propertyName()) && !associationLine(j));
            case PropertyMapping.JoinTerminalColumn jtc -> JoinChainEmission.walkChain(p,
                    java.util.Objects.requireNonNull(line.chain()), null, null, mainDb, mainTable, model, md, false,
                    null, routes.held());
''','''            @com.legend.base.Nullable Declared declared, int at, Set<String> splicing,
            @com.legend.base.Nullable Pipeline p, ResolvedSet.Routed routes) {
        switch (pm) {
            case PropertyMapping.Join j -> JoinChainEmission.walkChain(
                    p != null && tree.routes().dropped().containsKey(j.propertyName()) ? null : p,
                    java.util.Objects.requireNonNull(line.chain()), j.propertyName(), type(declared, at), mainDb,
                    mainTable, model, md, true, line.pin(),
                    held(routes) && !routes.properties().contains(j.propertyName()) && !associationLine(j));
            case PropertyMapping.JoinTerminalColumn jtc -> JoinChainEmission.walkChain(p,
                    java.util.Objects.requireNonNull(line.chain()), null, null, mainDb, mainTable, model, md, false,
                    null, held(routes));
'''),
('''            @com.legend.base.Nullable Declared declared, int at, Set<String> splicing,
            @com.legend.base.Nullable Pipeline p, Routes routes) {
        if (!(oe.fallback() instanceof PropertyMapping.Join fallback)) {
''','''            @com.legend.base.Nullable Declared declared, int at, Set<String> splicing,
            @com.legend.base.Nullable Pipeline p, ResolvedSet.Routed routes) {
        if (!(oe.fallback() instanceof PropertyMapping.Join)) {
'''),
('''                mainDb, mainTable, model, md, true,
                fallback.targetSetId() != null ? fallback.targetSetId() : oe.fallbackSetId(),
                routes.held() && !routes.routed().contains(oe.propertyName()) && targetMapped);
''','''                mainDb, mainTable, model, md, true, line.pin(),
                held(routes) && !routes.properties().contains(oe.propertyName()) && targetMapped);
'''),
])
cut('SetWalk.java','''    /**
     * The routed joins ({@code prop[setId]}), as the set's resolution gathered them''','''    /**
     * Pass 1: the chains a line carries of itself''','''    /**
     * The routed joins ({@code prop[setId]}) of the lines the set writes, as its resolution gathered them: an Inline
     * splice that returns to itself is refused here. With a pipeline, where the ones it reads go is written into it.
     * Null where a property is routed under two owners, a gap of lite's: nothing is built past it, and nothing
     * more of this set is decided.
     */
    private ResolvedSet.@com.legend.base.Nullable Routed routes() {
        ResolvedSet.Routed written = tree.routed();
        if (p == null) {
            if (written.refusal() != null) {
                throw refused(written.refusal());
            }
            return written.gap() == null ? written : null;
        }
        Routes read = tree.routes();
        if (read.refusal() != null) {
            throw refused(read.refusal());
        }
        read.dropped().forEach((property, reason) -> p.ledger().poison(new PoisonKey.ForClass(rcm.className()),
                "property '" + property + "' routes to " + reason + "; the property is dropped from this synthesis"));
        if (read.gap() != null) {
            throw new NotImplementedException(read.gap());
        }
        p.routes.putAll(read.several());
        return written;
    }

    /** Whether a chain is held to legend-pure's rule that each hop reads the table the chain has reached: a line the
     *  set does not read still routes its property, so the lines it reads are held as the set as written holds them,
     *  and to none where its routes are a gap. A routed property's chain is held to none: it lands where the routes
     *  say, in the pipeline alone. */
    private static boolean held(ResolvedSet.Routed routes) {
        return routes.gap() == null;
    }

''')

edit('ResolvedMapping.java', [
('''    /** Per-pair association entries for {@code classFqn}: own first, then
     * each include's, depth-first. */
    Map<String, List<PropertyMapping.Join>> pairEntries(String classFqn) {
        Map<String, List<PropertyMapping.Join>> out = new LinkedHashMap<>();
        closure.ownPairs(md, classFqn, out);
        closure.pairEntries(classFqn).forEach((setId, joins) ->
                out.computeIfAbsent(setId, k -> new ArrayList<>()).addAll(joins));
        return out;
    }

''',''),
('''    /** Whether this mapping or one it includes writes a class mapping of the id {@code setId}''','''    /** The mapping that defines {@code set}, a set this mapping sees: this one, else one it includes. */
    LegacyMappingDefinition defining(ClassMapping set) {
        String id = idOf(set);
        ClassMapping own = ownById.get(id);
        return own != null && own.className().equals(set.className()) ? md : closure.defining(id);
    }

    /** Whether this mapping or one it includes writes a class mapping of the id {@code setId}'''),
])
cut('MappingClosures.java','''        /** Per-pair association entries for {@code classFqn} (or a
''','''    }
}''','')
edit('MappingClosures.java', [
('''        private final Map<String, Map<String, List<PropertyMapping.Join>>> pairEntries = new HashMap<>();
''','''        /** The mapping each of {@link #sets()} is defined by, by the set's id. */
        private final Map<String, LegacyMappingDefinition> defining = new HashMap<>();
'''),
('''                for (ClassMapping cm : included.classMappings()) {
                    local.put(ResolvedMapping.idOf(cm), cm);
                }
''','''                for (ClassMapping cm : included.classMappings()) {
                    String id = ResolvedMapping.idOf(cm);
                    local.put(id, cm);
                    defining.put(id, included);
                }
'''),
('''        /** The Union operation set for {@code classFqn} through the
''','''        /** The included mapping that defines the set {@link #sets()} holds of the id {@code setId}. */
        LegacyMappingDefinition defining(String setId) {
            sets();
            return java.util.Objects.requireNonNull(defining.get(setId), "a set the includes show");
        }

        /** The Union operation set for {@code classFqn} through the
'''),
])
