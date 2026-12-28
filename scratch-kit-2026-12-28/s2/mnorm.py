import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('MappingNormalizer')
# ---- the function of a class mapping
p.r('''        com.legend.model.FunctionBody body = switch (cm) {
            case ClassMapping.Pure pcm       -> new com.legend.model.NodeBody(synthM2M(md, pcm));
            case ClassMapping.Relational rcm -> synthRelational(md, rcm, ledger);
            case ClassMapping.Union u        -> new com.legend.model.NodeBody(UnionSynthesis.synthUnion(md, u, ledger));
            case ClassMapping.Inheritance ih -> UnionSynthesis.synthInheritance(md, ih, ledger);
            case ClassMapping.RelationFunction rf -> new com.legend.model.NodeBody(synthRelationFunction(md, rf));
        };
''','''        BodyBuilder b = new BodyBuilder();
        com.legend.model.FunctionBody body = switch (cm) {
            case ClassMapping.Pure pcm       -> new com.legend.model.NodeBody(synthM2M(b, md, pcm));
            case ClassMapping.Relational rcm -> synthRelational(b, md, rcm, ledger);
            case ClassMapping.Union u        -> new com.legend.model.NodeBody(UnionSynthesis.synthUnion(b, md, u, ledger));
            case ClassMapping.Inheritance ih -> UnionSynthesis.synthInheritance(b, md, ih, ledger);
            case ClassMapping.RelationFunction rf -> new com.legend.model.NodeBody(synthRelationFunction(b, md, rf));
        };
''')
# ---- a relation function's set
p.cut("    private static SetNode synthRelationFunction(ResolvedMapping md, ClassMapping.RelationFunction rf) {","    /**\n     * XStore association over two ends with rows",'''    private static SetNode synthRelationFunction(BodyBuilder b, ResolvedMapping md, ClassMapping.RelationFunction rf) {
        ResolvedRelation resolved = md.resolved(rf);
        return b.map(java.util.Objects.requireNonNull(resolved.rows().get()).read(b), RELATION_ROW,
                row -> relationInstance(b, resolved.block(), row, md));
    }

    /** The name a line's expression reads a relation-function set's row by. */
    static final String RELATION_ROW = "src";

    /** The instance the lines of {@code block} make over {@code row}: an embedded block is an inner instance over
     *  the same row, an Inline line the sibling set's in its place. */
    private static SetNode relationInstance(BodyBuilder b, ResolvedRelation.Block block, SetNode row,
            ResolvedMapping md) {
        Map<String, BodyBuilder.Field> fields = new LinkedHashMap<>();
        for (ResolvedRelation.Line line : block.lines()) {
            ClassMapping.RelationFunction.Col c = line.written();
            String property = c.property();
            switch (line) {
                case ResolvedRelation.Local local -> {
                }
                case ResolvedRelation.Returning returning -> fields.put(property, b.refused(property, false,
                        new NotImplementedException("Relation set's Inline '" + property + "' returns to set '"
                                + c.inlineSetId() + "', which is being spliced; mapping=" + md.qualifiedName())));
                case ResolvedRelation.Spliced spliced -> fields.put(property, b.field(property, false,
                        spliced.stored().get(), () -> relationInstance(b, spliced.block(), row, md)));
                case ResolvedRelation.Embedded embedded -> fields.put(property, b.field(property, false,
                        embedded.stored().get(), () -> relationInstance(b, embedded.block(), row, md)));
                case ResolvedRelation.Value value -> {
                    BoundDocument.Shape document = value.document() == null ? null : value.document().get();
                    // a line whose Binding is not read yet is left out of the instance: a query that reads it is refused
                    if (value.document() == null || document != null) {
                        ClassDefinition.PropertyDefinition stored = value.stored().get();
                        fields.put(property, b.field(property, false, stored,
                                () -> relationValue(b, value, document, truth(stored), row)));
                    }
                }
            }
        }
        return b.instance(block.className(), fields.values());
    }

    /** What a column or an expression line of a Relation set reads of {@code row}, through its {@code document} where it
     *  has one. {@code truth}: the property is a Boolean. */
    private static SetNode relationValue(BodyBuilder b, ResolvedRelation.Value value,
            BoundDocument.@com.legend.base.Nullable Shape document, boolean truth, SetNode row) {
        ClassMapping.RelationFunction.Col c = value.written();
        SetNode read = c.expr() != null ? written(b, c.expr(), truth) : b.read(row, java.util.Objects.requireNonNull(
                c.column(), "column read on an embedded ~func col"));
        if (value.enumeration() != null) {
            read = decode(b, value.enumeration(), read, null);
        }
        return document == null ? read : BoundDocument.instance(b, document, read);
    }

''')
# ---- its associations
p.r('''        String classA = ad.property1().targetClassFqn();
        String classB = ad.property2().targetClassFqn();
        ResolvedEnd endA = resolved.a().found();
        SetNode rowsA = ResolvedEnd.rows(endA, md.views());
        ResolvedEnd endB = resolved.b().found();
        SetNode rowsB = ResolvedEnd.rows(endB, md.views());
''','''        BodyBuilder b = new BodyBuilder();
        String classA = ad.property1().targetClassFqn();
        String classB = ad.property2().targetClassFqn();
        ResolvedEnd endA = resolved.a().found();
        SetNode rowsA = ResolvedEnd.rows(b, endA, md.views());
        ResolvedEnd endB = resolved.b().found();
        SetNode rowsB = ResolvedEnd.rows(b, endB, md.views());
''')
p.r("            return XStorePureEnds.synthesize(md, xs, resolved, classA, classB, endA, endB);","            return XStorePureEnds.synthesize(b, md, xs, resolved, classA, classB, endA, endB);")
p.r('''        SetNode.Row srcRow = SetNode.Row.own("srcRow");
        SetNode.Row tgtRow = SetNode.Row.own("tgtRow");
        boolean selfAssoc = classA.equals(classB);
''','''        boolean selfAssoc = classA.equals(classB);
''')
p.cut("        List<SetNode.Pure> conds = new ArrayList<>();\n","        FunctionDefinition.ParameterDefinition pA =",'''        List<ResolvedAssociation.Condition> lines = conditions.found();
        List<XStorePureEnds.Stated> stated = new ArrayList<>(lines.size());
        for (int at = 0; at < lines.size(); at++) {
            boolean thatFirst = resolved.first()[at] != selfAssoc;
            ResolvedAssociation.Condition line = lines.get(at);
            stated.add(new XStorePureEnds.Stated(line.written(), Map.of(
                    line.first(), new XStorePureEnds.Side(!thatFirst, false, line.ofFirst().reads()),
                    line.second(), new XStorePureEnds.Side(thatFirst, false, line.ofSecond().reads()))));
        }
        XStorePureEnds.requireOne(stated, xs.associationName(), md.qualifiedName());
        boolean thatFirst = resolved.first()[0] != selfAssoc;
        // the condition stays as it was written ($this.entityIdFk == $that.entityId, never re-ordered):
        // $this and $that are the oriented rows, each property the column its set binds it to
        SetNode body = b.linkedAsWritten(
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                (src, tgt) -> lines.get(0).over(b, thatFirst ? tgt : src, thatFirst ? src : tgt));
''')
p.r('''        SetNode rowsA = ResolvedEnd.rows(resolved.a().found(), md.views());
        SetNode rowsB = ResolvedEnd.rows(resolved.b().found(), md.views());
''','''        BodyBuilder b = new BodyBuilder();
        SetNode rowsA = ResolvedEnd.rows(b, resolved.a().found(), md.views());
        SetNode rowsB = ResolvedEnd.rows(b, resolved.b().found(), md.views());
''')
p.r('''            SetNode.Row from = SetNode.Row.own("_mj0");
            SetNode.Row to = SetNode.Row.own("_mj1");
            SetNode nested = java.util.Objects.requireNonNull(ResolvedEnd.rows(hop.end(), md.views()),
                    "the nested end's rows");
            SetNode beside = SetNodes.exact(Pure.Lite.JOIN_SLOT, List.of(
                    java.util.Objects.requireNonNull(hop.fromFirst() ? rowsA : rowsB, "the end's rows"),
                    new SetNode.Col(hop.property(), new SetNode.Lambda(List.of(), List.of(nested)), null, null),
                    new SetNode.Lambda(List.of(from, to), List.of(hop.condition().found().over(from, to)))));
''','''            SetNode nested = java.util.Objects.requireNonNull(ResolvedEnd.rows(b, hop.end(), md.views()),
                    "the nested end's rows");
            SetNode beside = b.joinAsWritten(
                    java.util.Objects.requireNonNull(hop.fromFirst() ? rowsA : rowsB, "the end's rows"),
                    hop.property(), nested, (from, to) -> hop.condition().found().over(b, from, to));
''')
p.r('''        SetNode.Row srcRow = SetNode.Row.own("srcRow");
        SetNode.Row tgtRow = SetNode.Row.own("tgtRow");
        SetNode cond = read.condition().found().over(srcRow, tgtRow);
        SetNode body = SetNodes.exact(Pure.Lite.LEGACY_ASSOC_PREDICATE, List.of(
                new SetNode.Row("a"), new SetNode.Row("b"),
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                new SetNode.Lambda(List.of(srcRow, tgtRow), List.of(cond))));
''','''        ResolvedAssociation.Condition condition = read.condition().found();
        SetNode body = b.linkedAsWritten(
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                (src, tgt) -> condition.over(b, src, tgt));
''')
# ---- a model-to-model set
p.r("    private static SetNode synthM2M(ResolvedMapping md, ClassMapping.Pure pcm) {","    private static SetNode synthM2M(BodyBuilder b, ResolvedMapping md, ClassMapping.Pure pcm) {")
p.cut('''        SetNode source = SetNodes.platform("getAll",
''','''    /** The properties a set maps by more than one line, of a Pure set. */''','''        SetNode source = b.extent(srcFqn);
        ValueSpecification filter = pcm.filter();
        if (filter != null) {
            source = b.filter(source, "src", row -> b.written(filter));
        }
        return b.map(source, "src", row -> b.instance(pcm.className(), m2mFields(b, md, pcm, row).values()));
    }

    /** The fields of a Pure set's instance over {@code row}, which its lines' expressions read as {@code $src}. */
    private static Map<String, BodyBuilder.Field> m2mFields(BodyBuilder b, ResolvedMapping md, ClassMapping.Pure pcm,
            SetNode row) {
        Map<String, BodyBuilder.Field> fields = new LinkedHashMap<>();
        ResolvedPure resolved = md.resolved(pcm);
        for (ResolvedPure.Line line : resolved.lines()) {
            ClassMapping.Pure.PropertyBinding pb = line.written();
            switch (line) {
                case ResolvedPure.Local local -> fields.put(pb.propertyName(),
                        M2mRouteGuards.localField(b, pb, resolved.target(), md, local.collides()));
                // it makes an instance of each of its values, so it says how many the set has
                case ResolvedPure.Explosion explosion -> throw new NotImplementedException(
                        CatalogFeature.M2M_TRANSFORM_OVER_TO_MANY, "M2M explosion '" + pb.propertyName() + "*' is a"
                      + " roadmap feature (index-aligned zip fan-out \\u2014 one"
                      + " target instance per source element); mapping="
                      + md.qualifiedName());
                // a name an earlier line made a gap stays one
                case ResolvedPure.Value value -> fields.merge(value.key(), b.field(value.key(), false, null,
                        () -> value.decode() == null ? m2mPropertyValue(b, pb, value.valueClass(), md)
                                : m2mEnumeration(b, pb, pcm.className(), value.decode())),
                        (held, next) -> held.refused() ? held : next);
            }
        }
        for (String name : resolved.taken()) {
            fields.put(name, b.field(name, false, null, () -> b.read(row, name)));
        }
        return fields;
    }

''')
p.method("    private static SetNode m2mEnumeration(",'''    /** A property's enumeration transform, Pure's {@code toDomainValue} of each value it is given: one the enumeration
     *  mapping does not list raises, where a column's answers nothing. */
    private static SetNode m2mEnumeration(BodyBuilder b, ClassMapping.Pure.PropertyBinding pb, String ownerClassFqn,
            EnumerationMapping em) {
        if (em.valueMappings().isEmpty()) {
            throw new NotImplementedException(CatalogFeature.M2M_ENUMERATION, "property '"
                    + pb.propertyName() + "' of '" + ownerClassFqn + "' is given through enumeration mapping '"
                    + pb.enumMappingId() + "', which lists no value");
        }
        return b.map(b.written(pb.expression()), "given", given -> decode(b, em, given,
                "Unmapped value: enumeration mapping '" + pb.enumMappingId()
                        + "' does not list a value that property '" + pb.propertyName() + "' is given"));
    }
''')
p.r("    private static SetNode m2mPropertyValue(ClassMapping.Pure.PropertyBinding pb,","    private static SetNode m2mPropertyValue(BodyBuilder b, ClassMapping.Pure.PropertyBinding pb,")
p.r("        if (innerFqn == null) return new SetNode.Pure(pb.expression());","        if (innerFqn == null) return b.written(pb.expression());")
p.r("        if (!md.writes(setId)) return new SetNode.Pure(pb.expression());","        if (!md.writes(setId)) return b.written(pb.expression());")
p.r('''        return new SetNode.Handed(set == null ? innerFqn : set.className(), new SetNode.Pure(pb.expression()),
                setId, sources.isEmpty() ? null
                : new SetNode.Handoff(md.qualifiedName(), pb.propertyName(), sources,
                        set instanceof ClassMapping.Union));
''','''        return b.handed(b.written(pb.expression()), set == null ? innerFqn : set.className(), setId,
                md.qualifiedName(), pb.propertyName(), sources, set instanceof ClassMapping.Union);
''')
# ---- a relational set
p.r("    static com.legend.model.SetBody synthRelational(ResolvedMapping md,","    static com.legend.model.SetBody synthRelational(BodyBuilder b, ResolvedMapping md,")
p.r("            return synthTableBackedMapping(md, written, ledger, null);","            return synthTableBackedMapping(b, md, written, ledger, null);")
p.r("        return synthTableBackedMapping(md, written.through(","        return synthTableBackedMapping(b, md, written.through(")
i=p.s.index("    record RelationalParts("); i=p.s.rfind("    /**",0,i)
j=p.s.index("    /**\n     * The set {@code rcm} built from {@code parent}, the set it extends,")
p.s=p.s[:i]+'''    /**
     * A relational set as its mapping's expansion built it, kept while the mapping is expanded: a set that extends
     * it and maps nothing of its own is built from it ({@link #extended}), not expanded again. {@code set}: the set
     * as it was expanded; {@code rows}: what its lines read, written by {@code by}; {@code written}: its function's body;
     * {@code resolved}: the set as the mapping's record resolved it.
     */
    record Built(ClassMapping.Relational set, SetNode rows, Pipeline by, com.legend.model.SetBody written,
            ResolvedSet resolved) {
    }

    private static com.legend.model.SetBody synthTableBackedMapping(BodyBuilder b, ResolvedMapping md,
                                                              ResolvedSet resolved,
                                                              MappingLedger ledger,
                                                              @com.legend.base.Nullable SetNode sourceOverride) {
        ClassMapping.Relational rcm = resolved.set();
        Built parent = ledger.built(rcm.extendsSetId());
        Built extended = parent == null ? null : extended(b, rcm, resolved, parent);
        if (extended != null) {
            ledger.built(ResolvedMapping.idOf(rcm), extended);
            return extended.written();
        }
        int recorded = ledger.written();
        // sourceOverride: a source that is no table, a view's frame, whose name the set's columns are read by
        SetWalk walk = new SetWalk(b, resolved, md, ledger, sourceOverride);
        com.legend.model.SetBody written = walk.run();
        // what the expansion recorded is recorded against this set's class: a set built from this one would record
        // nothing
        if (ledger.written() == recorded) {
            ledger.built(ResolvedMapping.idOf(rcm),
                    new Built(rcm, walk.pipeline().expr, walk.pipeline(), written, resolved));
        }
        return written;
    }

'''+p.s[j:]
p.r("    private static @com.legend.base.Nullable Built extended(ClassMapping.Relational rcm, ResolvedSet resolved,\n            Built parent) {","    private static @com.legend.base.Nullable Built extended(BodyBuilder b, ClassMapping.Relational rcm,\n            ResolvedSet resolved, Built parent) {")
p.r('''        RelationalParts parts = parent.parts();
        if (java.util.Objects.equals(rcm.filter(), of.filter())) {
            return new Built(rcm, parts, parent.lines(), resolved);
        }
''','''        if (java.util.Objects.equals(rcm.filter(), of.filter())) {
            return new Built(rcm, parent.rows(), parent.by(),
                    b.set(rcm.className(), parent.rows(), parent.written()), resolved);
        }
''')
p.r('''        var main = java.util.Objects.requireNonNull(rcm.mainTable(), "relational set without ~mainTable");
        // the set's resolution found the filter;''','''        // the set's resolution found the filter;''')
p.r('''        SetNode rows = applyDirectFilter(parts.pipeline(), parts.rowBind(), canonicalTable(main.table()),
                parts.state(), condition.read().found());
        return new Built(rcm, new RelationalParts(rows, parts.rowBind(), parts.fields(), parts.again(),
                parts.state(), parts.declared()), parent.lines(), resolved);
''','''        SetNode rows = applyDirectFilter(parent.rows(), parent.by(), condition.read().found());
        return new Built(rcm, rows, parent.by(), b.set(rcm.className(), rows, parent.written()), resolved);
''')
i=p.s.index("    static RelationalParts synthTableBackedParts("); i=p.s.rfind("    /**",0,i); j=p.s.index("    static void applyDistinct(",i)
print(p.s[i:j][:1500])
p.s=p.s[:i].rstrip('\n')+'\n\n@@DIST'+p.s[j:]
open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/mn.mid','w').write(p.s)
