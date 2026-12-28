import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('SetWalk')
p.r('''    SetWalk(ResolvedSet resolved, ResolvedMapping md, MappingLedger ledger,
            com.legend.model.@com.legend.base.Nullable SetNode sourceOverride) {''','''    SetWalk(BodyBuilder b, ResolvedSet resolved, ResolvedMapping md, MappingLedger ledger,
            @com.legend.base.Nullable SetNode sourceOverride) {''')
p.r('''        this.p = new Pipeline(sourceOverride != null ? sourceOverride
                : com.legend.compiler.spec.SetNodes.tableRead(mainDb, mainTable), ledger, md.views(), md.names(), main);
''','''        this.p = new Pipeline(b, sourceOverride != null ? sourceOverride : b.table(mainDb, mainTable), ledger,
                md.views(), md.names(), main);
''')
p.r('''     * pipeline. The set's parts.
     */
    MappingNormalizer.RelationalParts run() {
        innerSource();
        return java.util.Objects.requireNonNull(passes(routes()));
    }
''','''     * pipeline. The set.
     */
    SetBody run() {
        innerSource();
        return java.util.Objects.requireNonNull(passes(routes()));
    }

    /** What the set's rows were written by. */
    Pipeline pipeline() {
        return java.util.Objects.requireNonNull(p, "a walk that only decides writes nothing");
    }
''')
p.r('''        innerSource();
        filter(new com.legend.model.SetNode.Row("row"));
''','''        innerSource();
        filter();
''')
p.r('''                p.expr = JoinChainEmission.rowsKept(new Pipeline(p.main.rows(p.views), p.ledger(), p.views, p.names,
                        p.main), inner, through, tree.kept(), md);
''','''                p.expr = JoinChainEmission.rowsKept(new Pipeline(p.b, p.main.rows(p.b, p.views), p.ledger(), p.views,
                        p.names, p.main), inner, through, tree.kept(), md);
''')
p.r('''    /** The passes after the routes; the set's parts where the walk builds, null where it only decides. */
    private MappingNormalizer.@com.legend.base.Nullable RelationalParts passes(ResolvedSet.Routed routes) {
        com.legend.model.SetNode.Row rowBind = new com.legend.model.SetNode.Row("row");
''','''    /** The passes after the routes; the set where the walk builds, null where it only decides. */
    private @com.legend.base.Nullable SetBody passes(ResolvedSet.Routed routes) {
''')
p.r('''        filter(rowBind);
        return grouped(rowBind, routes, joinKeys, lineSlots);
''','''        filter();
        return grouped(routes, joinKeys, lineSlots);
''')
p.r("    private void filter(com.legend.model.SetNode.Row rowBind) {","    private void filter() {")
p.r('''                p.expr = MappingNormalizer.applyDirectFilter(p.expr, rowBind,
                        java.util.Objects.requireNonNull(mainTable), p, condition.read().found());
''','''                p.expr = MappingNormalizer.applyDirectFilter(p.expr, p, condition.read().found());
''')
p.r('''                com.legend.model.SetNode keeps = JoinChainEmission.filterThroughJoins(p, jm,
                        java.util.Objects.requireNonNull(tree.throughFilter()), tree.kept(), rowBind);
                p.expr = com.legend.compiler.spec.SetNodes.platform("filter", List.of(p.expr,
                        new com.legend.model.SetNode.Lambda(List.of(rowBind), List.of(keeps))));
''','''                ResolvedSet.Chain through = java.util.Objects.requireNonNull(tree.throughFilter());
                p.expr = p.b.filter(p.expr, "row", row -> JoinChainEmission.filterThroughJoins(p, jm, through,
                        tree.kept(), row));
''')
p.r('''    private MappingNormalizer.@com.legend.base.Nullable RelationalParts grouped(com.legend.model.SetNode.Row rowBind,
            ResolvedSet.Routed routes, Set<String> joinKeys, Set<String> lineSlots) {
''','''    private @com.legend.base.Nullable SetBody grouped(ResolvedSet.Routed routes, Set<String> joinKeys,
            Set<String> lineSlots) {
''')
p.r('''                String table = java.util.Objects.requireNonNull(mainTable);
                p.expr = GroupBySynthesis.applyGroupBy(p.expr, rcm, rowBind, table, p, md, this::unwritten);
                // the class's lines that waited navigate the grouped relation: the join condition's reads of the
                // set's row go to the grouped columns (one that is no group's key is a gap: a grouped set
                // cannot be navigated on what is not a key)
                Map<String, String> groupedNames = GroupBySynthesis.groupedKeyColumnNames(rcm, table);
''','''                p.expr = GroupBySynthesis.applyGroupBy(p, rcm, md, this::unwritten);
                // the class's lines that waited navigate the grouped relation: a join's condition reads the set's
                // columns by the names they have there (one that is no group's key is a gap: a grouped set cannot be
                // navigated on what is not a key)
                p.groupKeys = GroupBySynthesis.groupedKeyColumnNames(rcm, java.util.Objects.requireNonNull(mainTable));
''')
p.r('''                        chains(j, tree.lines().get(i), rcm.className(), tree.declared(), i, p, routes);
                        p.expr = GroupBySynthesis.renameGroupedNavCond(p.expr, groupedNames, j.propertyName(), md);
''','''                        chains(j, tree.lines().get(i), rcm.className(), tree.declared(), i, p, routes);
''')
p.cut('''        Writing w = null;
        if (p != null) {
            String table = java.util.Objects.requireNonNull(mainTable);
''','''    /** The filter a ~filter through joins names is one of its database;''','''        if (p == null) {
            lines(null, grouped);
            return null;
        }
        String table = java.util.Objects.requireNonNull(mainTable);
        // an association's line from this set is its line too, written in the association's mapping
        for (ModelBuilder.IndexedJoin join : tree.associated()) {
            JoinChainEmission.collectColumnsOf(table, join.on(), joinKeys);
        }
        MappingNormalizer.applyDistinct(p, rcm, joinKeys, lineSlots, tree.lines(), md);
        return p.b.set(rcm.className(), p.expr, "row",
                row -> lines(new Writing(row, p.over(row), table, p), grouped));
    }

    /** Each line's value, decided and, with {@code w}, written as the field the instance holds. A dropped route has no
     *  field, and a line lite does not read through its Binding is left out of the instance: a query that reads either
     *  is refused. Either has one where lite cannot write its part of the pipeline: the refusal, with the reason. */
    private BodyBuilder.Lines lines(@com.legend.base.Nullable Writing w, boolean grouped) {
        List<PropertyMapping> pms = rcm.propertyMappings();
        Map<String, BodyBuilder.Field> fields = new LinkedHashMap<>();
        Map<String, BodyBuilder.Field> again = Map.of();
        Declared declared = tree.declared();
        for (int i = 0; i < pms.size(); i++) {
            PropertyMapping pm = pms.get(i);
            boolean leftOut = tree.routes().dropped().containsKey(pm.propertyName())
                    || MappingNormalizer.notReadThroughItsBinding(pm, tree.lines().get(i), rcm.className(),
                            declared, grouped);
            Writing into = w != null && (!leftOut || w.pipeline().gapOf(pm) != null) ? w : null;
            BodyBuilder.Field field = grouped && into == null ? null
                    : bound(pm, tree.lines().get(i), tree.stored(i), rcm.className(), declared, i, into, grouped);
            if (field != null) {
                again = MappingNormalizer.putField(fields, again, pms, pm, field, declared, i);
            }
        }
        return new BodyBuilder.Lines(fields.values(), again.values());
    }

''')
p.cut('''    /** What a line's value is written with: the row the instance is made from,''','''    private static boolean enumerated(PropertyMapping pm) {''','''    /** What a line's value is written with: the row the instance is made from, what an expression over it is written by,
     *  the table a column that names none reads, the pipeline. */
    private record Writing(SetNode row, RelOpTranslator over, String defaultTable, Pipeline pipeline) {
    }

''')
p.cut('''    /** A line's field ({@link #field}, or a {@code ~groupBy} set's, {@link #groupedField})''','''    /** What lite could not write of {@code pm}'s part of the pipeline''','''    /** A line's field: its value ({@link #value}, or a {@code ~groupBy} set's, {@link #groupedValue}), or its
     *  property's refusal where lite cannot write that. Null where the walk only decides this line. */
    private BodyBuilder.@com.legend.base.Nullable Field bound(PropertyMapping pm, ResolvedSet.Line line,
            DatabaseDefinition.@com.legend.base.Nullable RelationColumn stored, String owner,
            @com.legend.base.Nullable Declared declared, int at, @com.legend.base.Nullable Writing w,
            boolean grouped) {
        if (w == null) {
            value(pm, line, stored, owner, declared, at, null);
            return null;
        }
        return w.pipeline().b.field(pm.propertyName(), pm instanceof PropertyMapping.LocalProperty,
                declared == null ? null : declared.stored(at), () -> java.util.Objects.requireNonNull(
                        grouped ? groupedValue(pm, line, owner, declared, at, w)
                                : value(pm, line, stored, owner, declared, at, w), "a line that is written"));
    }

''')
p.cut('''    /**
     * One line's value: what it reads is decided (no {@code {target}} outside a join, an enumeration's mapping
''','''    /** The enumeration mapping an enumerated line is read through, as the set's resolution found it''','''    /**
     * One line's value: what it reads is decided (no {@code {target}} outside a join, an enumeration's mapping
     * found, an embedded block's class, a spliced set) and, with {@code w}, written, read through its Binding where it
     * has one. Null where the walk only decides this line.
     * {@code pm} is line {@code at} of a run of lines of {@code owner}, {@code line} what is resolved of it and
     * {@code stored} the column it reads; {@code declared}: what {@code owner} declares of the lines, null where
     * the model has no such class.
     */
    private @com.legend.base.Nullable SetNode value(PropertyMapping pm, ResolvedSet.Line line,
            DatabaseDefinition.@com.legend.base.Nullable RelationColumn stored, String owner,
            @com.legend.base.Nullable Declared declared, int at,
            @com.legend.base.Nullable Writing w) {
        requireWritten(pm, w);
        SetNode read = read(pm, line, stored, owner, declared, at, w);
        return read == null || w == null ? null : throughBinding(read, line, owner, declared, w);
    }

    private static SetNode throughBinding(SetNode read, ResolvedSet.Line line, String owner,
            @com.legend.base.Nullable Declared declared, Writing w) {
        BoundDocument.Shape document = MappingNormalizer.document(line, owner, declared);
        return document == null ? read : BoundDocument.instance(w.pipeline().b, document, read);
    }

    /** A line of a {@code ~groupBy} set: the grouped row's column of its name (a navigation's slot), which holds
     *  an enumeration's code, decoded here. A line that is neither a key nor an aggregate has no column: it reads
     *  one of its own name, which the typer refuses on it. */
    private SetNode groupedValue(PropertyMapping pm, ResolvedSet.Line line, String owner,
            @com.legend.base.Nullable Declared declared, int at, Writing w) {
        requireWritten(pm, w);
        SetNode read = w.pipeline().b.read(w.row(),
                w.pipeline().groupedColumns.getOrDefault(pm.propertyName(), pm.propertyName()));
        return throughBinding(!enumerated(pm) ? read : decoded(enumeration(line), pm, owner, read, w), line, owner,
                declared, w);
    }

    /** {@code read}, a store's code, as the enumeration mapping {@code em} of line {@code pm} gives it. */
    private SetNode decoded(@com.legend.base.Nullable EnumerationMapping em, PropertyMapping pm, String owner,
            SetNode read, Writing w) {
        if (em == null) {
            throw new IllegalStateException("an enum-mapped property '" + pm.propertyName() + "' of a class the model"
                    + " lacks, '" + owner + "'; mapping=" + md.qualifiedName());
        }
        return MappingNormalizer.decode(w.pipeline().b, em, read, null);
    }

''')
p.cut('''    /** The mapping a line the walk builds is decoded through. */''','''    /** An embedded block's instance: its lines {@code subs}''','''    /** Whether line {@code at}'s property is declared a Boolean. */
    private static boolean truth(@com.legend.base.Nullable Declared declared, int at) {
        ClassDefinition.PropertyDefinition stored = declared == null ? null : declared.stored(at);
        return MappingNormalizer.truth(stored);
    }

    private @com.legend.base.Nullable SetNode read(PropertyMapping pm, ResolvedSet.Line line,
            DatabaseDefinition.@com.legend.base.Nullable RelationColumn stored, String owner,
            @com.legend.base.Nullable Declared declared, int at,
            @com.legend.base.Nullable Writing w) {
        return switch (pm) {
            case PropertyMapping.EnumeratedExpression ee -> {
                noTarget(ee.expression());
                EnumerationMapping em = enumeration(line);
                yield w == null ? null : decoded(em, pm, owner, MappingNormalizer.storeValue(pm, w.row(), w.pipeline(),
                        () -> w.over().value(ee.expression())), w);
            }
            case PropertyMapping.Column col -> w == null ? null : DeclaredCoercions.coerceColumnToDeclared(
                    w.pipeline().b, w.over().columnRead(col.table(), col.column(), w.defaultTable()),
                    held(declared, at), stored, md.views());
            case PropertyMapping.EnumeratedColumn ec -> {
                EnumerationMapping em = enumeration(line);
                yield w == null ? null : decoded(em, pm, owner,
                        w.over().columnRead(ec.table(), ec.column(), w.defaultTable()), w);
            }
            case PropertyMapping.Expression e -> {
                noTarget(e.expression());
                yield w == null ? null : DeclaredCoercions.coerceToDeclaredNumeric(w.pipeline().b,
                        MappingNormalizer.storeValue(pm, w.row(), w.pipeline(),
                                () -> w.over().value(e.expression())), held(declared, at));
            }
            case PropertyMapping.Join j -> {
                if (w == null) {
                    yield null;
                }
                // a class's line reads its navigation's slot, any other its last hop's sub-row
                Held held = held(declared, at);
                yield w.pipeline().b.read(w.row(), held != null && held.cls() != null
                        ? JoinChainEmission.navSlotFor(w.pipeline(), j.propertyName())
                        : JoinChainEmission.slotFor(w.pipeline(), java.util.Objects.requireNonNull(line.chain())));
            }
            case PropertyMapping.JoinTerminalColumn jtc -> {
                RelationalOperation terminal = jtc.terminalColumn();
                noTarget(terminal);
                EnumerationMapping em = jtc.enumMapped() ? enumeration(line) : null;
                if (w == null) {
                    yield null;
                }
                BodyBuilder b = w.pipeline().b;
                String alias = JoinChainEmission.slotFor(w.pipeline(), java.util.Objects.requireNonNull(line.chain()));
                SetNode read = w.over().with(java.util.Objects.requireNonNull(
                        w.pipeline().aliasToTargetTable.get(alias)), b.read(w.row(), alias))
                        .value(truth(declared, at) ? RelOpTranslator.truths(terminal) : terminal);
                // read as the declared property with no cast (an Integer property over a DOUBLE column gives
                // the engine's rows, the raw doubles); wrapped only where the kinds truly differ
                yield jtc.enumMapped() ? decoded(em, pm, owner, read, w)
                        : terminal instanceof RelationalOperation.ColumnRef
                                ? DeclaredCoercions.declaredAssertion(b, read, held(declared, at), stored) : read;
            }
            case PropertyMapping.LocalProperty lp -> value(lp.body(), line.subs().get(0), line.stored(0), owner,
                    declared == null ? null : declared.block(at), 0, w);
            case PropertyMapping.Embedded emb -> embedded(emb.propertyName(), emb.propertyMappings(), line, owner,
                    declared, at, null, null, w);
            case PropertyMapping.InlineEmbedded ie -> inline(ie, line, owner, declared, at, w);
            case PropertyMapping.OtherwiseEmbedded oe -> {
                // the partial instance beside the fallback's navigation, which pass 1 wrote under the property's
                // name
                SetNode partial = embedded(oe.propertyName(), oe.embedded(), line, owner, declared, at,
                        null, null, w);
                yield partial == null || w == null ? null : w.pipeline().b.exact(Pure.Lite.OTHERWISE, partial,
                        w.pipeline().b.read(w.row(), oe.propertyName()));
            }
        };
    }

''')
p.r('''        Map<String, SetNode.Bound> fields = new LinkedHashMap<>();
        Map<String, SetNode.Bound> again = Map.of();
        for (int i = 0; i < subs.size(); i++) {''','''        Map<String, BodyBuilder.Field> fields = new LinkedHashMap<>();
        Map<String, BodyBuilder.Field> again = Map.of();
        for (int i = 0; i < subs.size(); i++) {''')
p.r('''            MappingNormalizer.CtorField cf = bound(sub, holder.subs().get(i), holder.stored(i), inner, block, i,
                    into, false);
            if (cf != null) {
                again = MappingNormalizer.putField(fields, again, subs, sub, cf, block, i);
            }
        }
        return w == null ? null : MappingNormalizer.buildNewInstanceToOne(inner, fields, again, block);
''','''            BodyBuilder.Field field = bound(sub, holder.subs().get(i), holder.stored(i), inner, block, i, into, false);
            if (field != null) {
                again = MappingNormalizer.putField(fields, again, subs, sub, field, block, i);
            }
        }
        return w == null ? null : w.pipeline().b.instance(inner, fields.values(), again.values());
''')
p.save()
import re
print(sorted(set(re.findall(r'^import .*$',p.s,re.M))))
