import sys
R='/home/user/legend-lite/core/src/main/java/com/legend/normalizer/'
p=R+'UnionSynthesis.java'
s=open(p).read()
def cut(start,end,new,incl_end=False):
    """replace from the one `start` to the first `end` after it"""
    global s
    if s.count(start)!=1: sys.exit(f"{s.count(start)} matches of start: {start[:100]!r}")
    a=s.index(start); b=s.index(end,a+len(start))
    if incl_end: b+=len(end)
    s=s[:a]+new+s[b:]
def rep(old,new):
    global s
    if s.count(old)!=1: sys.exit(f"{s.count(old)} matches: {old[:110]!r}")
    s=s.replace(old,new)

# the pins
cut('''    /** One routed navigation entry: the target's union-member ORDINAL
''','''    /** THE STACK (legacy routes as composition''','')
cut('''    static SetNode stackBody(ResolvedMapping md, ClassMapping operation,
''','''    /** Extends-merge identity''','''    static SetNode stackBody(ClassMapping operation, List<NamedSet> members, MappingLedger ledger) {
        SetNode out = null;
        List<String> ids = new ArrayList<>(members.size());
        for (NamedSet m : members) {
            SetNode call = SetNodes.exact(m.function(), List.of());
            out = out == null ? call : SetNodes.platform("concatenate", List.of(out, call));
            ids.add(m.id());
        }
        // the arms as a FACT beside the body (the binding's memberSetIds)
        ledger.operationMembers.put(ResolvedMapping.idOf(operation), List.copyOf(ids));
        return java.util.Objects.requireNonNull(out, "an operation with no members");
    }

''')
# the classification at build
cut('''    /**
     * Classify every {@code prop[setId]}-routed class-typed Join PM of
''','''    /**
     * The member sets of {@code u}, resolved by set id across includes''','')
cut('''        Map<String, ClassMapping> bySetId = new LinkedHashMap<>(md.includedSets());
        for (ClassMapping cm : md.classMappings()) {
            bySetId.put(ResolvedMapping.idOf(cm), cm);
        }
        List<ClassMapping> memberSets = new ArrayList<>();
        for (String setId : u.memberSetIds()) {
            ClassMapping member = bySetId.get(setId);
''','''            if (!(member instanceof ClassMapping.Relational) && ''','''        List<NamedSet> members = new ArrayList<>(u.memberSetIds().size());
        for (String setId : u.memberSetIds()) {
            ClassMapping member = md.set(setId);
''')
rep('''            memberSets.add(member);
        }
        return Members.of(memberSets);
''','''            members.add(NamedSet.seen(member, md));
        }
        return Members.of(members);
''')
cut('''    record Members(List<ClassMapping> sets, List<String> ids, @com.legend.base.Nullable String gap, boolean mixed)
''','''    /**
     * An Operation UNION class mapping''','''    record Members(List<NamedSet> sets, List<String> ids, @com.legend.base.Nullable String gap, boolean mixed)
            implements Resolved {

        static Members of(List<NamedSet> sets) {
            List<String> ids = new ArrayList<>(sets.size());
            for (NamedSet set : sets) {
                ids.add(set.id());
            }
            return new Members(List.copyOf(sets), ids, null, false);
        }

        static Members gap(String gap, boolean mixed) {
            return new Members(List.of(), List.of(), gap, mixed);
        }

        /** The members, each of which can be stacked; lite's gap where one cannot. */
        List<NamedSet> stacked() {
            if (gap != null) {
                throw new NotImplementedException(gap);
            }
            return sets;
        }
    }

''')
cut('''        List<ClassMapping> memberSets = new ArrayList<>(found.stacked());
        // per-pair AssociationMapping entries''','''    /**
     * Inheritance Operation: the extent''','''        List<NamedSet> members = found.stacked();
        recordKeyThreads(u.className(), members, model, ledger);
        return stackBody(u, members, ledger);
    }

''')
cut('''        List<ClassMapping.Relational> members = new ArrayList<>();
        for (ClassMapping member : md.members(ih).stacked()) {
            members.add((ClassMapping.Relational) member);
        }
''','''        if (members.isEmpty()) {''','''        List<NamedSet> members = md.members(ih).stacked();
''')
rep('''            ledger.operationMembers.put(ResolvedMapping.idOf(ih),
                    List.of(ResolvedMapping.idOf(members.get(0))));
            return MappingNormalizer.synthRelational(md, members.get(0), model, ledger);
''','''            NamedSet sole = members.get(0);
            ledger.operationMembers.put(ResolvedMapping.idOf(ih), List.of(sole.id()));
            return MappingNormalizer.synthRelational(md, (ClassMapping.Relational) sole.set(), model, ledger);
''')
cut('''        // per-pair AssociationMapping entries land on their owning member
        // exactly like the Union-op arm''','''    /** The member sets of the inheritance operation''','''        recordKeyThreads(ih.className(), members, model, ledger);
        return new com.legend.model.NodeBody(stackBody(ih, members, ledger));
    }

''')
rep('''            return Members.of(inheritanceMembers(md, ih, model));
''','''            return Members.of(inheritanceMembers(md, ih, model).stream().map(set -> NamedSet.seen(set, md)).toList());
''')
cut('''                    Map<String, ClassMapping> bySetId = new LinkedHashMap<>();
                    bySetId.putAll(md.includedSets());
''','''                    for (String setId : u2.memberSetIds()) {''','')
rep('''                        if (bySetId.get(setId) instanceof ClassMapping.Relational mr2) {''','''                        if (md.set(setId) instanceof ClassMapping.Relational mr2) {''')
# what nothing reads
cut('''    static final String MEMBER_WITNESS = ClassMapping.memberWitness();
''','''    /**
     * THE TABLE KEY OF A SINGLE-TABLE HIERARCHY IS SHARED''','')
cut('''    /** The sole PRIMARY KEY column of a member set's main table, else null. */
''','''        if (td == null) {
            return null;
        }
        String key = null;''','''    /** The sole PRIMARY KEY column of {@code main}, a member set's main table, else null. */
    private static @com.legend.base.Nullable String tableKey(LegacyMappingDefinition.TableReference main,
            ModelBuilder model) {
        DatabaseDefinition.TableDefinition td = model.knowledge().table(main.database(), main.table()).orElseGet(MissProbe::miss);
''')
cut('''    /**
     * THE chained-route classification (shared by the emitter and the
''','''    /**
     * PER-ARM inbound mid steps''','')
cut('''    static List<LiftMidStep> inboundArmSteps(PropertyMapping.Join j,
''','''            SetNode.Row ms = new SetNode.Row("s");''','''    static List<LiftMidStep> inboundArmSteps(ResolvedSet.Chain chain,
            String prop, String memberTable, ResolvedMapping md) {
        List<LiftMidStep> steps = new ArrayList<>();
        String prevTable = memberTable;
        String prevAlias = null;
        for (int h = chain.written().size() - 1; h >= 1; h--) {
            ResolvedSet.Hop mid = chain.hop(h);
            RelationalOperation joined = mid.join().operation();
            String join = mid.written().joinName();
            String midTgt = MappingNormalizer.determineTargetTable(joined, prevTable, join, prop, h,
                    md.qualifiedName());
''')
rep('''            SetNode midCond = RelOpTranslator.translate(
                    mjd.operation(), midScope, mt, null,
                    RelOpTranslator.PipelineView.outside(true, md.names()));
            String midAlias = "nl__" + prop + "__inb__" + midHop.joinName();
            steps.add(new LiftMidStep(midAlias, midDb, midTgt,
''','''            SetNode midCond = RelOpTranslator.translate(joined, midScope, mt, null,
                    RelOpTranslator.PipelineView.outside(true, md.names()));
            String midAlias = "nl__" + prop + "__inb__" + join;
            steps.add(new LiftMidStep(midAlias, mid.db(), midTgt,
''')
cut('''    static Map<List<String>, Integer> ownSharedKeys(List<ClassMapping> members,
''','''        Map<List<String>, Integer> out = new LinkedHashMap<>();''','''    private static Map<List<String>, Integer> ownSharedKeys(List<NamedSet> members, ModelBuilder model) {
        Map<List<String>, List<Integer>> byTable = new LinkedHashMap<>();
        for (int o = 0; o < members.size(); o++) {
            LegacyMappingDefinition.TableReference main = members.get(o).main();
            String key = main == null ? null : tableKey(main, model);
            if (main != null && key != null) {
                byTable.computeIfAbsent(List.of(main.database(), MappingNormalizer.canonicalTable(main.table()), key),
                        k -> new ArrayList<>()).add(o);
            }
        }
''')
cut('''    private static void recordKeyThreads(ResolvedMapping md, String className,
''','''        // the SHARED table keys ride the same fact''','''    private static void recordKeyThreads(String className, List<NamedSet> members, ModelBuilder model,
            MappingLedger ledger) {
        Map<List<String>, Integer> sharedKeys = ownSharedKeys(members, model);
        List<com.legend.model.KeyThread> threads = new ArrayList<>();
        for (int o = 0; o < members.size(); o++) {
            LegacyMappingDefinition.TableReference main = members.get(o).main();
            if (main == null || !(members.get(o).set() instanceof ClassMapping.Relational mr)) {
                continue;   // a Relation(~func) member has no key table
            }
            String db = main.database();
            String table = main.table();
            for (String col : memberPrimaryKey(mr, main, model)) {
                if (sharedKeys.containsKey(List.of(db,
                        MappingNormalizer.canonicalTable(table), col))) {
                    continue;
                }
                threads.add(new com.legend.model.KeyThread(col + "_" + o,
                        model.knowledge().columnKind(db, table, col), col, o));
            }
        }
''')
rep('''            ClassMapping.Relational first = (ClassMapping.Relational) members.get(sk.getValue());
            String physicalTable = java.util.Objects.requireNonNull(first.mainTable()).table();
''','''            String physicalTable = java.util.Objects.requireNonNull(members.get(sk.getValue()).main()).table();
''')
rep('''    private static List<String> memberPrimaryKey(ClassMapping.Relational mr, ModelBuilder model) {
        var main = java.util.Objects.requireNonNull(mr.mainTable());
''','''    private static List<String> memberPrimaryKey(ClassMapping.Relational mr,
            LegacyMappingDefinition.TableReference main, ModelBuilder model) {
''')
open(p,'w').write(s)
