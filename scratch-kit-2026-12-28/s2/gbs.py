N='/tmp/claude-0/s/042001204567/scratchpad/wt/ops/core/src/main/java/com/legend/normalizer/'
class F:
    def __init__(f,name): f.p=N+name+'.java'; f.s=open(f.p,encoding='utf-8').read(); f.n=name
    def r(f,a,b):
        assert f.s.count(a)==1,(f.n,f.s.count(a),a[:110]); f.s=f.s.replace(a,b)
    def cut(f,a,b,new):
        assert f.s.count(a)==1,(f.n,f.s.count(a),a[:110]); i=f.s.index(a); j=f.s.index(b,i); f.s=f.s[:i]+new+f.s[j:]
    def save(f): open(f.p,'w',encoding='utf-8').write(f.s)
# ---- the pipeline: what an expression over its rows is written by
p=F('Pipeline')
p.r("    RelOpTranslator.PipelineView view() {","""@@OVER    RelOpTranslator.PipelineView view() {""")
i=p.s.index('@@OVER'); j=p.s.rfind('\n\n',0,i)   # before the javadoc of view()
p.s=p.s[:j]+'''

    /**
     * What an expression over one of these rows is written by: it reads the main table from the row, and a table a
     * join carries from the join's slot. As the rows are now: what is joined later is not in its reach.
     */
    java.util.function.Function<SetNode, RelOpTranslator> reading() {
        Map<String, String> slots = slotOfTable();
        return row -> {
            Map<String, SetNode> tables = new LinkedHashMap<>();
            tables.put(main.table(), row);
            slots.forEach((table, slot) -> tables.putIfAbsent(table, b.read(row, slot)));
            return new RelOpTranslator(b, tables, null, row, view());
        };
    }

    /** {@link #reading}, of the row {@code row}. */
    RelOpTranslator over(SetNode row) {
        return reading().apply(row);
    }

    /** The same of the condition of a filter through joins: {@code found}, the row the last of them found, is
     *  {@code of}'s row, and what the condition calls its target. */
    RelOpTranslator over(SetNode row, String of, SetNode found) {
        Map<String, SetNode> tables = new LinkedHashMap<>();
        tables.put(of, found);
        tables.putIfAbsent(main.table(), row);
        slotOfTable().forEach((table, slot) -> tables.putIfAbsent(table, b.read(row, slot)));
        return new RelOpTranslator(b, tables, found, row, view());
    }

    /** The slot each joined table is read from by its plain name; one that several joins reach has none, and is
     *  recorded, so a read of it fails and picks no join's row. */
    private Map<String, String> slotOfTable() {
        Map<String, Integer> times = new java.util.HashMap<>();
        aliasToTargetTable.forEach((slot, table) -> {
            if (!classSlots.contains(slot)) {
                times.merge(table, 1, Integer::sum);
            }
        });
        Map<String, String> slots = new LinkedHashMap<>();
        aliasToTargetTable.forEach((slot, table) -> {
            if (classSlots.contains(slot)) {
                return;
            }
            // the main table is the row's, whatever joins reach it again
            if (!table.equals(main.table()) && java.util.Objects.requireNonNull(times.get(table)) > 1) {
                ambiguousTables.add(table);
            } else {
                slots.putIfAbsent(table, slot);
            }
        });
        return slots;
    }'''+p.s[j:].replace('@@OVER','')
p.save()
# ---- the filter through joins
p=F('JoinChainEmission')
p.cut("        SetNode terminalRow = p.b.read(row, terminal);\n","        for (int i = joins.size() - 1; i >= 0; i--) {",'''        String table = Objects.requireNonNull(p.aliasToTargetTable.get(terminal));
        SetNode out = p.over(row, table, p.b.read(row, terminal)).translate(condition);
        boolean found = needs(condition, op -> op instanceof RelationalOperation.TargetColumnRef
                || op instanceof RelationalOperation.ColumnRef c
                        && MappingNormalizer.canonicalTable(c.table()).equals(table));
''')
p.save()
# ---- the grouping
p=F('GroupBySynthesis')
i=p.s.index("    static SetNode renameGroupedNavCond("); i=p.s.rfind("    /**",0,i); j=p.s.index("    static SetNode applyGroupBy("); j=p.s.rfind("    /**",0,j)
p.s=p.s[:i]+p.s[j:]
p.cut("    static SetNode applyGroupBy(SetNode source,","        // Build key ColSpecs.\n",'''    static SetNode applyGroupBy(Pipeline p, ClassMapping.Relational rcm, ResolvedMapping md,
                                BiConsumer<PropertyMapping, NotImplementedException> unwritten) {
        Columns columns = columnsOf(rcm);
        p.groupedColumns.putAll(columns.read());
        List<PropertyMapping> aggPms = new ArrayList<>();
        for (PropertyMapping pm : rcm.propertyMappings()) {
            if (isAggregatePm(pm)) {
                aggPms.add(pm);
            } else if (!(pm instanceof PropertyMapping.Join) && pmAsRelationalOp(pm) == null) {
                unwritten.accept(pm, new NotImplementedException(
                        CatalogFeature.GROUP_BY, "PropertyMapping '" + pm.getClass().getSimpleName()
                      + "' for property '" + pm.propertyName()
                      + "' is not supported under ~groupBy (only a column, an expression, a join's column, an "
                      + "enumeration of one, and an aggregate are). Mapping=" + md.qualifiedName()));
            }
        }
        // the mapped TABLE's rows are grouped by key EXPRESSIONS: the
        // internal-desugar identity (Pure.Lite.GROUP_BY_COMPUTED_KEYS —
        // upstream's relation groupBy takes bare column names; batch 5 leg 5d)
        return p.b.groupBy(p.expr, "row", row -> {
            RelOpTranslator over = p.over(row);
            List<BodyBuilder.Column> keys = new ArrayList<>(rcm.groupBy().size());
            for (int i = 0; i < rcm.groupBy().size(); i++) {
                keys.add(new BodyBuilder.Column(columns.keys().get(i), over.translate(rcm.groupBy().get(i))));
            }
            List<BodyBuilder.Aggregate> aggregates = new ArrayList<>(aggPms.size());
            for (PropertyMapping pm : aggPms) {
                try {
                    aggregates.add(aggregate(p.b, pm.propertyName(), (RelationalOperation.FunctionCall)
                            Objects.requireNonNull(pmAsRelationalOp(pm)), over, false));
                } catch (NotImplementedException gap) {
                    unwritten.accept(pm, gap);
                }
            }
            return new BodyBuilder.Grouping(keys, aggregates);
        });
    }

''')
i=p.s.index("        // Build key ColSpecs.\n"); j=p.s.index("    /** The aggregate column {@code name}: the value",i); p.s=p.s[:i]+p.s[j:]
p.r('''    private static SetNode.Col aggregate(String name, RelationalOperation.FunctionCall call,
            Map<String, SetNode> scope, SetNode.Row row, RelOpTranslator.PipelineView pipeline, boolean one) {''','''    private static BodyBuilder.Aggregate aggregate(BodyBuilder b, String name, RelationalOperation.FunctionCall call,
            RelOpTranslator over, boolean one) {''')
p.cut('''        SetNode.Row vals = new SetNode.Row("vals");
        List<SetNode> taken = new ArrayList<>(call.args().size());
''','''    private static boolean isDistinct(''','''        List<SetNode> besides = new ArrayList<>(call.args().size() - 1);
        for (RelationalOperation beside : call.args().subList(1, call.args().size())) {
            if (readsARow(beside)) {
                throw new NotImplementedException(CatalogFeature.GROUP_BY, "column '" + name + "' aggregates two"
                        + " columns together ('" + call.name() + "'): not supported yet");
            }
            besides.add(over.translate(beside));
        }
        return new BodyBuilder.Aggregate(name, over.translate(of), values -> {
            List<SetNode> taken = new ArrayList<>(call.args().size());
            taken.add(distinct ? b.distinct(values) : values);
            taken.addAll(besides);
            SetNode reduced = b.call(RelOpTranslator.dynaFnName(call), taken);
            return one ? b.one(reduced) : reduced;
        });
    }

''')
open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/gbs.mid','w').write(p.s)
p.cut("    static SetNode viewRows(SetNode source,","    /** {@code name}, or the first like it that none of",'''    static SetNode viewRows(Pipeline vp, SetNode source, java.util.function.Function<SetNode, RelOpTranslator> reading,
            DatabaseDefinition.ViewDefinition view, String viewName, Set<String> ones) {
        BodyBuilder b = vp.b;
        List<DatabaseDefinition.ViewDefinition.ViewColumnMapping> columns = view.columnMappings();
        List<RelationalOperation> keys = view.groupByColumns();
        // the columns worked out from a group's keys and reductions, as read from the grouped relation
        RelationalOperation[] workedOut = new RelationalOperation[columns.size()];
        boolean[] projected = {false};
        java.util.function.Function<SetNode, BodyBuilder.Grouping> grouping = row -> {
            RelOpTranslator over = reading.apply(row);
            Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            for (DatabaseDefinition.ViewDefinition.ViewColumnMapping column : columns) {
                names.add(column.name());
            }
            String[] keyNames = new String[keys.size()];
            List<BodyBuilder.Column> keyCols = new ArrayList<>();
            List<BodyBuilder.Aggregate> aggregates = new ArrayList<>();
            for (int i = 0; i < columns.size(); i++) {
                String name = columns.get(i).name();
                RelationalOperation op = columns.get(i).expression();
                if (op instanceof RelationalOperation.FunctionCall call
                        && (reducesRows(call) || !keys.isEmpty() && isGroupReducer(call) && !aggregates(call))) {
                    aggregates.add(aggregate(b, name, call, over, ones.contains(name)));
                    continue;
                }
                int key = 0;
                while (key < keyNames.length && !(keyNames[key] == null && groupByOpsMatch(op, keys.get(key)))) {
                    key++;
                }
                if (key == keyNames.length && (keys.isEmpty() || aggregates(op))) {
                    workedOut[i] = op;
                    projected[0] = true;
                    continue;
                }
                SetNode value = over.value(op);
                if (key < keyNames.length) {
                    keyNames[key] = name;
                    keyCols.add(new BodyBuilder.Column(name, ViewRelation.declaredOne(b, ones, name, value)));
                } else if (RelOpTranslator.isNull(op)) {
                    // absent in every row: one more key that parts no group
                    keyCols.add(new BodyBuilder.Column(name, value));
                } else {
                    aggregates.add(new BodyBuilder.Aggregate(name, value,
                            values -> ViewRelation.declaredOne(b, ones, name, b.call("first", values))));
                }
            }
            for (int i = 0; i < keyNames.length; i++) {
                if (keyNames[i] == null) {
                    // a key the view does not show: the grouping stays exact, and rows that differ in it alone are the
                    // view's own, which its ~distinct makes one
                    String name = fresh("k" + i, names);
                    keyNames[i] = name;
                    keyCols.add(new BodyBuilder.Column(name, over.translate(keys.get(i))));
                    projected[0] |= view.distinct();
                }
            }
            for (int i = 0; i < workedOut.length; i++) {
                workedOut[i] = workedOut[i] == null ? null
                        : overGroup(workedOut[i], columns.get(i).name(), viewName, keys, keyNames, call -> {
                            String own = fresh("a" + aggregates.size(), names);
                            aggregates.add(aggregate(b, own, call, over, false));
                            return own;
                        });
            }
            return new BodyBuilder.Grouping(keyCols, aggregates);
        };
        // grouped by key EXPRESSIONS: the internal-desugar identity, as a set's rows are ({@link #applyGroupBy})
        SetNode rows = keys.isEmpty() ? b.aggregate(source, "vr", row -> grouping.apply(row).aggregates())
                : b.groupBy(source, "vr", grouping);
        if (!projected[0]) {
            return rows;
        }
        return b.project(rows, "vd", group -> {
            RelOpTranslator over = new RelOpTranslator(b, Map.of(viewName, group), null, group,
                    RelOpTranslator.PipelineView.outside(false, vp.names));
            List<BodyBuilder.Column> shown = new ArrayList<>(columns.size());
            for (int i = 0; i < workedOut.length; i++) {
                String name = columns.get(i).name();
                shown.add(new BodyBuilder.Column(name, workedOut[i] == null ? b.read(group, name)
                        : ViewRelation.declaredOne(b, ones, name, over.value(workedOut[i]))));
            }
            return shown;
        });
    }

''')
p.save()
p=F('GroupBySynthesis')
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.save()
p=F('RelOpTranslator')
p.cut("    SetNode value(RelationalOperation op) {","    /**\n     * DYNA-WIDE MULTIPLICITY CONVENTION","""    SetNode value(RelationalOperation op) {
        return isNull(op) ? b.none() : translate(op);
    }

    /** Whether {@code op} is the store's {@code sqlNull()}. */
    static boolean isNull(RelationalOperation op) {
        RelationalOperation inner = op;
        while (inner instanceof RelationalOperation.Group g) {
            inner = g.inner();
        }
        return inner instanceof RelationalOperation.FunctionCall call && dyna(call) == DynaFn.SQL_NULL;
    }

""")
p.save()
# ---- a view's rows
p=F('ViewRelation')
p.r("    static SetNode viewRelationExpr(\n            DatabaseDefinition.ViewDefinition view,","    static SetNode viewRelationExpr(BodyBuilder b,\n            DatabaseDefinition.ViewDefinition view,")
p.r("        SetNode.Row r = new SetNode.Row(\"vr\");\n","")
p.r("        SetNode source = root.rows(views);","        SetNode source = root.rows(b, views);")
p.r("Pipeline.forView(source, views, root), through","Pipeline.forView(b, source, views, root), through")
p.r("        Pipeline vp = Pipeline.forView(source, views, root);","        Pipeline vp = Pipeline.forView(b, source, views, root);")
p.cut("        Map<String, SetNode> scope = new LinkedHashMap<>();\n        scope.put(phys, r);\n","        if (view.distinct()) {\n            // over the view's DECLARED","""        // before the filter's own joins: a table only the filter joins is in no column's reach
        java.util.function.Function<SetNode, RelOpTranslator> reading = vp.reading();
        SetNode src = vp.expr;
        if (viewFilter != null) {
            // a table the filter reads that the view does not join is the record's to find, before this ran
            // (ViewRecord.Checked#raisedAtRun): a table two of the view's joins reach, and a joined table the filter
            // spells otherwise than its join does, are the translator's to answer
            RelationalOperation condition = viewFilter;
            src = b.filter(src, "vr", row -> reading.apply(row).translate(condition));
        } else if (through != null && filterThrough != null && !through.inner()) {
            filterThrough.onto(vp);
            ResolvedSet.Chain chain = filterThrough.chain();
            ResolvedSet.Condition keeps = filterKeeps;
            src = b.filter(vp.expr, "vr", row -> JoinChainEmission.filterThroughJoins(vp, through, chain, keeps, row));
        }
        if (GroupBySynthesis.groups(view)) {
            src = GroupBySynthesis.viewRows(vp, src, reading, view, viewName, ones);
        } else {
            src = b.project(src, "vr", row -> {
                RelOpTranslator over = reading.apply(row);
                List<BodyBuilder.Column> cols = new ArrayList<>(view.columnMappings().size());
                for (DatabaseDefinition.ViewDefinition.ViewColumnMapping vc : view.columnMappings()) {
                    cols.add(new BodyBuilder.Column(vc.name(), declaredOne(b, ones, vc.name(), over.value(vc.expression()))));
                }
                return cols;
            });
        }
""")
p.r("            src = SetNodes.platform(\"distinct\", List.of(src));","            src = b.distinct(src);")
p.r("    static SetNode declaredOne(java.util.Set<String> ones, String column,\n            SetNode value) {\n        return ones.contains(column)\n                ? new SetNode.Trusted(value)\n                : value;","    static SetNode declaredOne(BodyBuilder b, java.util.Set<String> ones, String column,\n            SetNode value) {\n        return ones.contains(column) ? b.one(value) : value;")
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.save()
p=F('LiftedViews')
p.r("                SetNode body = ViewRelation.viewRelationExpr(\n                        view,","                SetNode body = ViewRelation.viewRelationExpr(new BodyBuilder(),\n                        view,")
p.r("import com.legend.model.SetNode;\n","import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.model.SetNode;\n")
p.save()
