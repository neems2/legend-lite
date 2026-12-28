import re
N='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/normalizer/'
def edit(name, pairs):
    p=N+name+'.java'; s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(name,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
edit('Pipeline',[
("""    Pipeline(SetNode expr, MappingLedger ledger, LiftedViews views, SynthesizedNames.Section names,
            StoreRelation main) {
        this(expr, ledger, false, views, names, main);
    }
""","""    /** What its rows, and all that reads them, are written with. */
    final BodyBuilder b;

    Pipeline(BodyBuilder b, SetNode expr, MappingLedger ledger, LiftedViews views, SynthesizedNames.Section names,
            StoreRelation main) {
        this(b, expr, ledger, false, views, names, main);
    }
"""),
("    private Pipeline(SetNode expr, @com.legend.base.Nullable MappingLedger ledger,","    private Pipeline(BodyBuilder b, SetNode expr, @com.legend.base.Nullable MappingLedger ledger,"),
("        this.expr = expr;\n","        this.b = b;\n        this.expr = expr;\n"),
("    static Pipeline forView(SetNode expr, LiftedViews views, StoreRelation root) {\n        return new Pipeline(expr, null,","    static Pipeline forView(BodyBuilder b, SetNode expr, LiftedViews views, StoreRelation root) {\n        return new Pipeline(b, expr, null,"),
("import com.legend.model.SetNode;\n","import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.model.SetNode;\n"),
])
edit('StoreRelation',[
("    SetNode rows(LiftedViews views) {\n        return view != null ? views.body(view) : SetNodes.tableRead(db(), table);","    SetNode rows(BodyBuilder b, LiftedViews views) {\n        return view != null ? views.body(view) : b.table(db(), table);"),
("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n"),
])
s=open(N+'JoinChainEmission.java',encoding='utf-8').read()
def cut(a,b,new,incl=False):
    """the text from a up to b (kept unless incl), replaced"""
    global s
    assert s.count(a)==1,(s.count(a),a[:90]); i=s.index(a); j=s.index(b,i); j+=len(b) if incl else 0
    s=s[:i]+new+s[j:]
def r(a,b):
    global s
    assert s.count(a)==1,(s.count(a),a[:90]); s=s.replace(a,b)
cut("            SetNode.Row s = new SetNode.Row(\"s\");\n            SetNode.Row t","            p.aliasToTargetTable.put(slotAlias, targetTable);\n","""            Joined joined = new Joined(hop.joinName(), joinCond, prevTable, prevAlias, targetTable,
                    RelOpTranslator.PipelineView.outside(md != null, p.names));
            String slot = Objects.requireNonNull(slotAlias, "slotAlias");
            if (emitNavigate) {
                String target = Objects.requireNonNull(targetClassFqn);
                p.expr = several != null
                        ? p.b.navigate(p.expr, slot, target,
                                routes(p, several, propName, prevTable, prevAlias, Objects.requireNonNull(md)))
                        : p.b.navigate(p.expr, slot, target, rows(p, hopDb, place),
                                (row, found) -> joined.on(p.b, row, found),
                                pin == null || com.legend.model.SetId.isDefault(pin.setId(), target) ? null : pin.setId());
                p.classSlots.add(slot);
            } else {
                p.expr = p.b.join(p.expr, slot, place.view() == null ? null : targetTable, rows(p, hopDb, place),
                        (row, found) -> joined.on(p.b, row, found));
                p.slotOfStep.put(step, slot);
                p.joined.put(slot, joined);
            }
""")
r("            p.aliasToTargetTable.put(slotAlias, targetTable);\n            prevTable = targetTable;\n            prevAlias = slotAlias;\n","            p.aliasToTargetTable.put(slot, targetTable);\n            prevTable = targetTable;\n            prevAlias = slot;\n")
r("p.views.body(place.view()) : SetNodes.tableRead(db, place.table())","p.views.body(place.view()) : p.b.table(db, place.table())")
r("        SetNode on(SetNode.Row row, SetNode.Row target) {\n            return condition(row, target, null);","        SetNode on(BodyBuilder b, SetNode row, SetNode target) {\n            return condition(b, row, target, null);")
r("        SetNode found(SetNode.Row row, SetNode target) {\n            return condition(row, target, row);","        SetNode found(BodyBuilder b, SetNode row, SetNode target) {\n            return condition(b, row, target, row);")
r("        private SetNode condition(SetNode.Row row, SetNode target,\n                @com.legend.base.Nullable SetNode.Row rowBind) {","        private SetNode condition(BodyBuilder b, SetNode row, SetNode target,\n                @com.legend.base.Nullable SetNode rowBind) {")
r("scope.put(fromTable, fromAlias == null ? row : new SetNode.Read(row, fromAlias));","scope.put(fromTable, fromAlias == null ? row : b.read(row, fromAlias));")
r("            return RelOpTranslator.translate(on, scope, target, rowBind, view);","            return new RelOpTranslator(b, scope, target, rowBind, view).translate(on);")
r("            ResolvedSet.@com.legend.base.Nullable Condition kept, SetNode.Row row) {","            ResolvedSet.@com.legend.base.Nullable Condition kept, SetNode row) {")
r("        SetNode terminalRow = new SetNode.Read(row, terminal);","        SetNode terminalRow = p.b.read(row, terminal);")
r("        SetNode out = RelOpTranslator.translate(condition, scope, terminalRow, row, p.view());","        SetNode out = new RelOpTranslator(p.b, scope, terminalRow, row, p.view()).translate(condition);")
r("                        && terminalRow.equals(scope.get(MappingNormalizer.canonicalTable(c.table()))));","                        && scope.get(MappingNormalizer.canonicalTable(c.table())) == terminalRow);")
r("""                out = SetNodes.platform("and", List.of(out, join.found(row, new SetNode.Read(row, slot))));""","""                out = p.b.call("and", out, join.found(p.b, row, p.b.read(row, slot)));""")
# the routes
r("""    private static List<SetNode> routeList(Pipeline p, Routes.Several several, @com.legend.base.Nullable String propName,
            @com.legend.base.Nullable String prevTable, @com.legend.base.Nullable String prevAlias,
            SetNode.Row s, SetNode.Row t, ResolvedMapping md) {""","""    private static List<BodyBuilder.Route> routes(Pipeline p, Routes.Several several,
            @com.legend.base.Nullable String propName, @com.legend.base.Nullable String prevTable,
            @com.legend.base.Nullable String prevAlias, ResolvedMapping md) {""")
r("        List<SetNode> out = new ArrayList<>(several.routes().size());\n        for (Routes.Route route","        List<BodyBuilder.Route> out = new ArrayList<>(several.routes().size());\n        RelOpTranslator.PipelineView outside = RelOpTranslator.PipelineView.outside(true, p.names);\n        for (Routes.Route route")
cut("            SetNode rows;\n            SetNode cond;\n            if (inArm) {","            } else {\n                String rPrev","""            // a ROOT route beside others names the root set's own function
            // (its class-level function); the queried mapping resolves it
            if (inArm) {
                UnionSynthesis.Arm arm = UnionSynthesis.inboundArm(p, chain, Objects.requireNonNull(propName),
                        Objects.requireNonNull(memberMain), md);
                out.add(p.b.route(p.expr, to.function(), arm.rows(), (s, t) -> {
                    Map<String, SetNode> scope = new LinkedHashMap<>();
                    scope.put(mainTable, s);
                    scope.put(arm.table(), p.b.read(t, arm.alias()));
                    return new RelOpTranslator(p.b, scope, t, null, outside).translate(on);
                }));
""")
cut("                rows = function != null ? function.found().read()\n","        }\n        return out;\n    }\n","""                Joined joined = new Joined(chain.written().get(at).joinName(), on, rPrev, prevAlias, tgt, outside);
                out.add(p.b.route(p.expr, to.function(), function != null ? function.found().read(p.b)
                        : view != null ? p.views.body(view) : p.b.table(db, tgt), (s, t) -> joined.on(p.b, s, t)));
            }
""")
cut("        SetNode.Row r = new SetNode.Row(\"irow\");\n","    }\n","""        walkChain(p, through, null, null, p.main.table(), md, FromTable.NO);
        SetNode rows = p.b.filter(p.expr, "irow", row -> filterThroughJoins(p, filter, through, kept, row));
        // every base column under its original name: a table's columns, or
        // a view's declared columns (the frame's row)
        return p.b.project(rows, "vd", row -> p.main.columns().stream()
                .map(name -> new BodyBuilder.Column(name, p.b.read(row, name))).toList());
""")
r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
r("import com.legend.builtin.Pure;\n","")
open(N+'JoinChainEmission.java','w',encoding='utf-8').write(s)

# the union's inbound arm
s=open(N+'UnionSynthesis.java',encoding='utf-8').read()
r("""     * hops but the FIRST, reversed), each joined inside the member
     * thread. The first hop's condition reads the last mid's row.
     */
    static List<LiftMidStep> inboundArmSteps(ResolvedSet.Chain chain,
            String prop, StoreRelation member, ResolvedMapping md) {
        List<LiftMidStep> steps = new ArrayList<>();
""","""     * hops but the FIRST, reversed), each joined inside the member
     * thread. The first hop's condition reads the last mid's row.
     */
    static Arm inboundArm(Pipeline p, ResolvedSet.Chain chain,
            String prop, StoreRelation member, ResolvedMapping md) {
        SetNode rows = member.rows(p.b, p.views);
        RelOpTranslator.PipelineView outside = RelOpTranslator.PipelineView.outside(true, md.names());
""")
r("        String prevAlias = null;\n        for (int h = chain.written().size() - 1; h >= 1; h--) {","        String prevAlias = null;\n        for (int h = chain.written().size() - 1; h >= 1; h--) {")
cut("            SetNode.Row ms = new SetNode.Row(\"s\");\n","            prevTable = midTgt;\n","""            JoinChainEmission.Joined hop = new JoinChainEmission.Joined(join, joined.on(), prevTable, prevAlias, midTgt,
                    outside);
            String midAlias = "nl__" + prop + "__inb__" + join;
            rows = p.b.join(rows, midAlias, null, midView != null ? p.views.body(midView)
                    : p.b.table(java.util.Objects.requireNonNull(chain.db(h)), midTgt), (s, t) -> hop.on(p.b, s, t));
""")
r("            prevAlias = midAlias;\n        }\n        return steps;\n","            prevAlias = midAlias;\n        }\n        return new Arm(rows, prevTable, java.util.Objects.requireNonNull(prevAlias, \"a chain of several hops\"));\n")
cut("    /** One physical MID hop of a CHAINED lift entry","    record LiftMidStep(","""    /** {@code rows}: the member's, with every table between beside them; {@code alias}: the slot the first hop lands
     *  on, of {@code table}. */
""")
cut("    record LiftMidStep(","    }\n","    record Arm(SetNode rows, String table, String alias) {\n")
open(N+'UnionSynthesis.java','w',encoding='utf-8').write(s)
# the builder's route
p=N+'../compiler/spec/BodyBuilder.java'
s=open(p,encoding='utf-8').read()
cut("    /** {@link #navigate} to the instances of several sets","    /**\n     * Whether an instance of one end","""    /** {@link #navigate} to the instances of several sets, each by a route of its own. */
    public SetNode navigate(SetNode rows, String slot, String classFqn, List<Route> routes) {
        List<SetNode> written = new ArrayList<>(routes.size());
        for (Route route : routes) {
            written.add(route.written());
        }
        return exact(Pure.Lite.LEGACY_NAVIGATE, rows, slot(slot, extent(classFqn), null), new SetNode.Many(written));
    }

    /**
     * A way from {@code rows} to the instances one set makes.
     *
     * @param function the set's function
     * @param through the rows its instances are made of
     */
    public Route route(SetNode rows, String function, SetNode through, BinaryOperator<SetNode> on) {
        return new Route(exact(Pure.Lite.ROUTE, function(function), through, ofTwo("s", "t", on)));
    }

""")
r("""    /** A way to one set's instances: the set's function, the rows its instances are made of, and the condition. */
    public record Route(String function, SetNode through, BinaryOperator<SetNode> on) {
""","""    /** What {@link #route} answers. */
    public record Route(SetNode written) {
""")
open(p,'w',encoding='utf-8').write(s)
