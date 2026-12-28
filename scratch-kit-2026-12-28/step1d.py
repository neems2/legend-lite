def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('GroupBySynthesis.java',[
('''    static SetNode applyGroupBy(SetNode source,
                                                  ClassMapping.Relational rcm,
                                                  SetNode.Row rowBind, String mainTable,
                                                  Pipeline p, ResolvedMapping md) {
''','''    /** {@code source} grouped by the set's keys, with a column for each aggregate. {@code unwritten} is told of a line
     *  lite cannot write over a group, whose property has no column. */
    static SetNode applyGroupBy(SetNode source,
                                                  ClassMapping.Relational rcm,
                                                  SetNode.Row rowBind, String mainTable,
                                                  Pipeline p, ResolvedMapping md,
                                                  BiConsumer<PropertyMapping, NotImplementedException> unwritten) {
'''),
('''            } else if (!(pm instanceof PropertyMapping.Join) && pmAsRelationalOp(pm) == null) {
                throw new NotImplementedException(
                        CatalogFeature.GROUP_BY, "PropertyMapping '" + pm.getClass().getSimpleName()
                      + "' for property '" + pm.propertyName()
                      + "' is not supported under ~groupBy (only a column, an expression, a join's column, an "
                      + "enumeration of one, and an aggregate are). Mapping=" + md.qualifiedName());
            }
''','''            } else if (!(pm instanceof PropertyMapping.Join) && pmAsRelationalOp(pm) == null) {
                unwritten.accept(pm, new NotImplementedException(
                        CatalogFeature.GROUP_BY, "PropertyMapping '" + pm.getClass().getSimpleName()
                      + "' for property '" + pm.propertyName()
                      + "' is not supported under ~groupBy (only a column, an expression, a join's column, an "
                      + "enumeration of one, and an aggregate are). Mapping=" + md.qualifiedName()));
            }
'''),
('''        for (PropertyMapping pm : aggPms) {
            aggCols.add(aggregate(pm.propertyName(), (RelationalOperation.FunctionCall)
                    Objects.requireNonNull(pmAsRelationalOp(pm)), scope, rowBind, p.view(), false));
        }
''','''        for (PropertyMapping pm : aggPms) {
            try {
                aggCols.add(aggregate(pm.propertyName(), (RelationalOperation.FunctionCall)
                        Objects.requireNonNull(pmAsRelationalOp(pm)), scope, rowBind, p.view(), false));
            } catch (NotImplementedException gap) {
                unwritten.accept(pm, gap);
            }
        }
'''),
])
sub('SetWalk.java',[
('''                p.expr = GroupBySynthesis.applyGroupBy(p.expr, rcm, rowBind, table, p, md);
''','''                p.expr = GroupBySynthesis.applyGroupBy(p.expr, rcm, rowBind, table, p, md, this::unwritten);
'''),
('''                    if (j.joins().size() != 1) {
                        throw new NotImplementedException("multi-hop Join PM '" + j.propertyName()
                                + "' on a ~groupBy class is not supported yet; mapping=" + md.qualifiedName());
                    }
                    structural(j, tree.lines().get(i), rcm.className(), tree.declared(), i, p,
                            routes);
                    p.expr = GroupBySynthesis.renameGroupedNavCond(p.expr, groupedNames, j.propertyName(), md);
''','''                    SetNode groups = p.expr;
                    int slots = p.aliasToTargetTable.size();
                    try {
                        if (j.joins().size() != 1) {
                            throw new NotImplementedException("multi-hop Join PM '" + j.propertyName()
                                    + "' on a ~groupBy class is not supported yet; mapping=" + md.qualifiedName());
                        }
                        chains(j, tree.lines().get(i), rcm.className(), tree.declared(), i, p, routes);
                        p.expr = GroupBySynthesis.renameGroupedNavCond(p.expr, groupedNames, j.propertyName(), md);
                    } catch (NotImplementedException gap) {
                        p.withdraw(groups, slots);
                        unwritten(j, gap);
                    }
'''),
('''            MappingNormalizer.CtorField cf = !grouped
                    ? field(pm, tree.lines().get(i), tree.stored(i), rcm.className(), declared, i,
                            into)
                    : into == null ? null : groupedField(pm, tree.lines().get(i), rcm.className(), declared, i, into);
            if (cf != null) {
''','''            MappingNormalizer.CtorField cf = grouped && into == null ? null
                    : bound(pm, tree.lines().get(i), tree.stored(i), rcm.className(), declared, i, into, grouped);
            if (cf != null) {
'''),
('''    /**
     * One line's value: what it reads is decided (no {@code {target}} outside a join, an enumeration's mapping
''','''    /** A line's field ({@link #field}, or a {@code ~groupBy} set's, {@link #groupedField}): its property's refusal
     *  where lite cannot write its value. */
    private MappingNormalizer.@com.legend.base.Nullable CtorField bound(PropertyMapping pm, ResolvedSet.Line line,
            DatabaseDefinition.@com.legend.base.Nullable RelationColumn stored, String owner,
            @com.legend.base.Nullable Declared declared, int at, @com.legend.base.Nullable Writing w,
            boolean grouped) {
        try {
            return grouped && w != null ? groupedField(pm, line, owner, declared, at, w)
                    : field(pm, line, stored, owner, declared, at, w);
        } catch (NotImplementedException gap) {
            if (w == null) {
                throw gap;
            }
            return new MappingNormalizer.CtorField(pm.propertyName(), new SetNode.Unsupported(gap),
                    pm instanceof PropertyMapping.LocalProperty);
        }
    }

    /** What lite could not write of {@code pm}'s part of the pipeline, raised where its value is written. */
    private static void requireWritten(PropertyMapping pm, @com.legend.base.Nullable Writing w) {
        NotImplementedException gap = w == null ? null : w.pipeline().unwritten.get(pm);
        if (gap != null) {
            throw gap;
        }
    }

    /**
     * One line's value: what it reads is decided (no {@code {target}} outside a join, an enumeration's mapping
'''),
('''            @com.legend.base.Nullable Writing w) {
        MappingNormalizer.CtorField read = read(pm, line, stored, owner, declared, at, w);
''','''            @com.legend.base.Nullable Writing w) {
        requireWritten(pm, w);
        MappingNormalizer.CtorField read = read(pm, line, stored, owner, declared, at, w);
'''),
('''            @com.legend.base.Nullable Declared declared, int at, Writing w) {
        SetNode read = new SetNode.Read(w.row(),
                w.pipeline().groupedColumns''','''            @com.legend.base.Nullable Declared declared, int at, Writing w) {
        requireWritten(pm, w);
        SetNode read = new SetNode.Read(w.row(),
                w.pipeline().groupedColumns'''),
('''            if (into != null && sub instanceof PropertyMapping.Join j && holder.subs().get(i).unbound()) {
                throw new NotImplementedException("Embedded sub-PM '" + j.propertyName() + "' on '" + property
                        + "' is a class-typed Join to an UNMAPPED target class \\u2014 no instance to bind. Mapping="
                        + md.qualifiedName());
            }
            MappingNormalizer.CtorField cf = field(sub, holder.subs().get(i), holder.stored(i), inner, block, i,
                    into);
''','''            if (into != null && sub instanceof PropertyMapping.Join j && holder.subs().get(i).unbound()) {
                into.pipeline().unwritten.putIfAbsent(j, new NotImplementedException("Embedded sub-PM '"
                        + j.propertyName() + "' on '" + property + "' is a class-typed Join to an UNMAPPED target"
                        + " class \\u2014 no instance to bind. Mapping=" + md.qualifiedName()));
            }
            MappingNormalizer.CtorField cf = bound(sub, holder.subs().get(i), holder.stored(i), inner, block, i,
                    into, false);
'''),
])
s=open('GroupBySynthesis.java',encoding='utf-8').read()
i=s.index('import java.util.'); 
print(s[i:i+700])
