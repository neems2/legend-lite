import sys; sys.path.insert(0,'/tmp/claude-0/s/042001204567/scratchpad/s6/s2')
from lib import *
p=F('MappingNormalizer')
p.s=open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/mn.mid').read()
p.r('@@DIST','''    /** The walk's {@code ~distinct} step, into its pipeline. {@code joinKeys}, {@code lineSlots}: the lines' own
     *  joins, the main table's columns they start from and their slots: a join only an expression or the filter
     *  reads gives the distinct neither. */
''')
p.r('''    static void applyDistinct(Pipeline p, ClassMapping.Relational rcm, SetNode.Row rowBind, String mainTable,
            Set<String> joinKeys, Set<String> lineSlots, boolean grouped, List<ResolvedSet.Line> lines,
            ResolvedMapping md) {''','''    static void applyDistinct(Pipeline p, ClassMapping.Relational rcm, Set<String> joinKeys, Set<String> lineSlots,
            List<ResolvedSet.Line> lines, ResolvedMapping md) {''')
p.r('''            List<SetNode.Col> values = new ArrayList<>();
            Set<String> mappedCols = new LinkedHashSet<>();
''','''            BodyBuilder b = p.b;
            List<Computed> values = new ArrayList<>();
            Set<String> mappedCols = new LinkedHashSet<>();
''')
p.r('''            if (grouped) {
                // the grouped row holds each line's value under its property's name, and a join's key under its
                // key's: a key that is no group's key is no column of it
                Map<String, String> keys = GroupBySynthesis.groupedKeyColumnNames(rcm, mainTable);
                for (String key : joinKeys) {''','''            Map<String, String> keys = p.groupKeys;
            if (keys != null) {
                // the grouped row holds each line's value under its property's name, and a join's key under its
                // key's: a key that is no group's key is no column of it
                for (String key : joinKeys) {''')
p.r('''                Map<String, SetNode> scope = new LinkedHashMap<>();
                scope.put(mainTable, rowBind);
                seedAliasScope(scope, p, rowBind, mainTable);
                distinctValues(rcm.propertyMappings(), lines, scope, rowBind, p, values);
''','''                computed(rcm.propertyMappings(), lines, values);
''')
p.r('''                List<SetNode.Col> cols = mappedCols.stream()
                        .map(c -> new SetNode.Col(c, null, null)).toList();
                p.expr = SetNodes.platform("select",
                        List.of(p.expr, new SetNode.Cols(cols)));
                p.expr = SetNodes.platform("distinct", List.of(p.expr));
''','''                p.expr = b.distinct(b.select(p.expr, List.copyOf(mappedCols)));
''')
p.r('''                List<SetNode.Col> cols = new ArrayList<>(mappedCols.stream()
                        .map(c -> new SetNode.Col(c, null, null)).toList());
                if (!values.isEmpty()) {
                    p.expr = SetNodes.platform("extend", List.of(p.expr, new SetNode.Cols(values)));
                    values.forEach(v -> cols.add(new SetNode.Col(v.name(), null, null)));
                }
                for (String alias : lineSlots) {
                    cols.add(new SetNode.Col(alias, null, null));
                }
                p.expr = SetNodes.platform("distinct",
                        List.of(p.expr, new SetNode.Cols(cols)));
''','''                List<String> cols = new ArrayList<>(mappedCols);
                if (!values.isEmpty()) {
                    p.expr = b.extend(p.expr, "row", row -> {
                        RelOpTranslator over = p.over(row);
                        List<BodyBuilder.Column> columns = new ArrayList<>(values.size());
                        for (Computed value : values) {
                            String name = "distinct_" + columns.size() + "__" + value.line().propertyName();
                            columns.add(new BodyBuilder.Column(name, over.value(value.by())));
                            p.distinctValues.put(value.line(), name);
                            cols.add(name);
                        }
                        return columns;
                    });
                }
                cols.addAll(lineSlots);
                p.expr = b.distinct(p.expr, cols);
''')
p.r('''    static Map<String, SetNode.Bound> putField(Map<String, SetNode.Bound> fields,
            Map<String, SetNode.Bound> again, List<PropertyMapping> lines, PropertyMapping pm, CtorField cf,
            @com.legend.base.Nullable Declared declared, int at) {
        SetNode.Bound key = new SetNode.Bound(cf.name(), cf.value(), cf.isLocal());
        SetNode.Bound before = fields.put(cf.name(), key);
        if (before == null) {
            return again;
        }
        if (before.value() instanceof SetNode.Unsupported) {
            fields.put(cf.name(), before);      // its other lines alone are not the property's rows
        }
        if (!MappingReferences.dataTypeMappedAgain(lines, pm, declared, at)) {
            return again;
        }
        Map<String, SetNode.Bound> more = again.isEmpty() ? new LinkedHashMap<>() : again;
        more.put(cf.name(), key);
        return more;
    }
''','''    static Map<String, BodyBuilder.Field> putField(Map<String, BodyBuilder.Field> fields,
            Map<String, BodyBuilder.Field> again, List<PropertyMapping> lines, PropertyMapping pm,
            BodyBuilder.Field field, @com.legend.base.Nullable Declared declared, int at) {
        BodyBuilder.Field before = fields.put(field.name(), field);
        if (before == null) {
            return again;
        }
        if (before.refused()) {
            fields.put(field.name(), before);      // its other lines alone are not the property's rows
        }
        if (!MappingReferences.dataTypeMappedAgain(lines, pm, declared, at)) {
            return again;
        }
        Map<String, BodyBuilder.Field> more = again.isEmpty() ? new LinkedHashMap<>() : again;
        more.put(field.name(), field);
        return more;
    }
''')
i=p.s.index("    private static void distinctValues(List<PropertyMapping> pms,"); i=p.s.rfind("    /**",0,i)
j=p.s.index("    /** The MAIN-TABLE columns property mappings read into {@code sink}")
p.s=p.s[:i]+'''    /** A line that computes its value, and what it computes it by. */
    private record Computed(PropertyMapping line, RelationalOperation by) {
    }

    /** Each of {@code pms} that is an expression, whose value a distinct set has a column of its own for
     *  ({@link Pipeline#distinctValues}). An enumeration's is its store's code: the set is distinct before it is
     *  decoded. */
    private static void computed(List<PropertyMapping> pms, List<ResolvedSet.Line> lines, List<Computed> into) {
        for (int i = 0; i < lines.size(); i++) {
            PropertyMapping pm = pms.get(i);
            ResolvedSet.Line line = lines.get(i);
            switch (pm) {
                case PropertyMapping.LocalProperty lp -> computed(List.of(lp.body()), line.subs(), into);
                case PropertyMapping.Embedded emb -> computed(emb.propertyMappings(), line.subs(), into);
                case PropertyMapping.OtherwiseEmbedded oe -> computed(oe.embedded(), line.subs(), into);
                case PropertyMapping.InlineEmbedded ignored -> {
                    ClassMapping.Relational read = Objects.requireNonNull(line.splice()).read();
                    if (read != null) {
                        computed(read.propertyMappings(), line.subs(), into);
                    }
                }
                case PropertyMapping.Expression e -> into.add(new Computed(pm, e.expression()));
                case PropertyMapping.EnumeratedExpression e -> into.add(new Computed(pm, e.expression()));
                case PropertyMapping.Column ignored -> { }
                case PropertyMapping.EnumeratedColumn ignored -> { }
                case PropertyMapping.JoinTerminalColumn ignored -> { }
                case PropertyMapping.Join ignored -> { }
            }
        }
    }

    /** {@code pm}'s value: {@code computed}, or the column a distinct computed it into. */
    static SetNode storeValue(PropertyMapping pm, SetNode row, Pipeline pipeline,
            java.util.function.Supplier<SetNode> computed) {
        String column = pipeline.distinctValues.get(pm);
        return column == null ? computed.get() : pipeline.b.read(row, column);
    }

'''+p.s[j:]
p.r("                case PropertyMapping.Expression ignored -> { }            // its value's column (distinctValues)","                case PropertyMapping.Expression ignored -> { }            // its value's column (computed)")
p.r("    record CtorField(String name, SetNode value, boolean isLocal) {}\n\n","")
p.method("    static SetNode applyDirectFilter(SetNode source,",'''    /** A direct {@code ~filter} over {@code rows}, which {@code by} wrote: its {@code condition} is the one
     *  {@link #directCondition} gives. */
    static SetNode applyDirectFilter(SetNode rows, Pipeline by, RelationalOperation condition) {
        return by.b.filter(rows, "row", row -> by.over(row).translate(condition));
    }
''')
# ---- decoding
i=p.s.index("    static SetNode decode(EnumerationMapping em, SetNode read) {"); i=p.s.rfind("    /**",0,i)
k=p.s.index("    private static List<SetNode> decoded(EnumerationMapping em,"); j=p.s.index("\n    }\n",k)+7
p.s=p.s[:i]+'''    /** The value {@code em} gives {@code read}: each mapped value tests its source values in turn. No match is
     *  {@code []}, or raises {@code unmapped}, where there is one to say. */
    static SetNode decode(BodyBuilder b, EnumerationMapping em, SetNode read,
            @com.legend.base.Nullable String unmapped) {
        SetNode decoded = b.none();
        List<EnumerationMapping.EnumValueMapping> values = em.valueMappings();
        for (int i = values.size() - 1; i >= 0; i--) {
            EnumerationMapping.EnumValueMapping ev = values.get(i);
            SetNode disj = null;
            for (EnumerationMapping.SourceValue sv : ev.sourceValues()) {
                SetNode eq = b.call("equal", read, sourceValue(b, sv));
                disj = disj == null ? eq : b.call("or", disj, eq);
            }
            SetNode matches = java.util.Objects.requireNonNull(disj,
                    "a value the record let through declares a source value");
            SetNode then = b.enumValue(em.enumName(), ev.enumValue());
            decoded = unmapped != null && i == values.size() - 1
                    ? b.choiceOrRaise(matches, then, unmapped, b.enumValue(em.enumName(), values.get(0).enumValue()))
                    : b.choice(matches, then, decoded);
        }
        return decoded;
    }

    private static SetNode sourceValue(BodyBuilder b, EnumerationMapping.SourceValue value) {
        if (value instanceof EnumerationMapping.SourceValue.StringValue s) {
            return b.text(s.value());
        }
        if (value instanceof EnumerationMapping.SourceValue.IntegerValue i) {
            return b.whole(i.value());
        }
        if (value instanceof EnumerationMapping.SourceValue.EnumRef er) {
            return b.enumValue(er.enumPath(), er.enumValueName());
        }
        // a gap of lite's, refused when a query needs it (the normalizer on demand, 2026-12-16)
        throw new NotImplementedException("Unhandled SourceValue: " + value);
    }
'''+p.s[j:]
# ---- the scope of an expression: the pipeline's own
i=p.s.index("    static void seedAliasScope(Map<String, SetNode> scope,"); j=p.s.index("\n    }\n",i)+7
p.s=p.s[:i].rstrip('\n')+'\n\n'+p.s[j:].lstrip('\n')
# ---- instances
i=p.s.index("    private static SetNode buildNewInstance(@com.legend.base.Nullable String classFqn,\n                                                      Map<String, SetNode.Bound> fields) {")
print(p.s[i-700:i])
j=p.s.index("    static String simpleTypeName(String name) {")
p.s=p.s[:i].rstrip('\n')+'\n\n'+p.s[j:]
i=p.s.index("    private static final Set<String> PRIMITIVE_TYPE_NAMES = Set.of(")
j=p.s.index("    private static @com.legend.base.Nullable SetNode truths(ValueSpecification written) {"); j=p.s.rfind("    /**",0,j)
p.s=p.s[:i]+'''    /** Whether {@code stored} is a Boolean. */
    static boolean truth(ClassDefinition.@com.legend.base.Nullable PropertyDefinition stored) {
        return stored != null && stored.type() instanceof TypeExpression.NameRef of
                && "Boolean".equals(BodyBuilder.primitive(of.name()));
    }

    /** {@code value}, which a person wrote for a property, {@code truth} where that is a Boolean. */
    private static SetNode written(BodyBuilder b, ValueSpecification value, boolean truth) {
        SetNode read = truth ? truths(b, value) : null;
        return read == null ? b.written(value) : read;
    }

    /** {@code written}, for a Boolean property: the string 'true' or 'false' as the truth it spells ({@link
     *  RelOpTranslator#truths}, of an operation), an {@code if} of two one-expression branches of no parameter with each
     *  branch read the same way. Null where it holds no such string: the value stays as it was written. */
    private static @com.legend.base.Nullable SetNode truths(BodyBuilder b, ValueSpecification written) {
        if (written instanceof CString cs) {
            return cs.value().equals("true") ? b.truth(true) : cs.value().equals("false") ? b.truth(false) : null;
        }
        if (!(written instanceof AppliedFunction af)
                || !com.legend.compiler.ResolvedNames.names(af,
                        Pure.IF__BOOLEAN_1__FUNCTION_1__FUNCTION_1.qualifiedName())
                || af.parameters().size() != 3
                || !(af.parameters().get(1) instanceof LambdaFunction first) || !first.parameters().isEmpty()
                || first.body().size() != 1
                || !(af.parameters().get(2) instanceof LambdaFunction second) || !second.parameters().isEmpty()
                || second.body().size() != 1) {
            return null;
        }
        SetNode then = truths(b, first.body().get(0));
        SetNode otherwise = truths(b, second.body().get(0));
        return then == null && otherwise == null ? null : b.choice(b.written(af.parameters().get(0)),
                then != null ? then : b.written(first.body().get(0)),
                otherwise != null ? otherwise : b.written(second.body().get(0)));
    }
}
'''
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.save()
# ---- the associations
p=F('AssociationSynthesis')
p.r('''        SetNode.Row srcRow = new SetNode.Row("srcRow");
        SetNode.Row tgtRow = new SetNode.Row("tgtRow");
''','')
p.cut('''        SetNode predicateBody = predicate(java.util.Objects.requireNonNull(resolved.landed(),
''','''        FunctionDefinition.ParameterDefinition pA =''','''        Landed landed = java.util.Objects.requireNonNull(resolved.landed(), "the join of an association's predicate")
                .found();
        boolean swap = targetIsA && MappingNormalizer.containsTargetColumnRef(landed.on());
        // The adapter lambda speaks ROW scope; its row types are knowable
        // right here (the two ends' ~mainTable), so say them: the src/tgt
        // Relation args bind the signature's S,T and the lambda's columns
        // type through the ordinary kernel — no Any punt, no bespoke
        // checker. The resolver reads the tables from the CALL instead of
        // re-deriving them from the classes' mappings.
        BodyBuilder b = new BodyBuilder();
        SetNode body = b.linked(anchors.a().rows(b, md.views()), anchors.b().rows(b, md.views()),
                (src, tgt) -> predicate(b, landed, anchors.a().table(), swap ? tgt : src, swap ? src : tgt, md));

''')
i=p.s.index("    private static SetNode predicate(Landed landed, String sourceTable,"); i=p.s.rfind("    /**",0,i); j=p.s.index("\n    }\n",i)+7
p.s=p.s[:i]+'''    /** The condition an association's join {@code landed} makes: {@code named} the row of the table it names,
     *  {@code sourceTable}, and {@code target} the row of its {@code {target}}. */
    private static SetNode predicate(BodyBuilder b, Landed landed, String sourceTable, SetNode named, SetNode target,
            ResolvedMapping md) {
        Map<String, SetNode> tables = new LinkedHashMap<>();
        tables.put(sourceTable, named);
        if (!landed.table().equals(sourceTable)) {
            tables.put(landed.table(), target);
        }
        return new RelOpTranslator(b, tables, target, null, RelOpTranslator.PipelineView.outside(true, md.names()))
                .translate(landed.on());
    }
'''+p.s[j:]
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.save()
p=F('XStorePureEnds')
p.r('''    static FunctionDefinition synthesize(ResolvedMapping md,
''','''    static FunctionDefinition synthesize(BodyBuilder b, ResolvedMapping md,
''')
p.cut('''        SetNode.Row srcRow = SetNode.Row.own("srcRow");
''','''        FunctionDefinition.ParameterDefinition pA =''','''        boolean selfAssoc = classA.equals(classB);
        List<AssociationMapping.Cross.XStoreProperty> lines = xs.propertyMappings2();
        List<Stated> stated = new ArrayList<>(lines.size());
        for (int at = 0; at < lines.size(); at++) {
            // orientation mirrors synthesizeXStoreMapping (audit 8 S1)
            boolean thatFirst = resolved.first()[at] != selfAssoc;
            stated.add(new Stated(lines.get(at).expression(), Map.of(
                    "this", new Side(!thatFirst, true, locals(resolved.first()[at] ? endB : endA)),
                    "that", new Side(thatFirst, true, locals(resolved.first()[at] ? endA : endB)))));
        }
        requireOne(stated, xs.associationName(), md.qualifiedName());
        boolean thatFirst = resolved.first()[0] != selfAssoc;
        ResolvedEnd thisEnd = resolved.first()[0] ? endB : endA;
        ResolvedEnd thatEnd = resolved.first()[0] ? endA : endB;
        // the condition stays as it was written, its AUTHORED operand order with it (the engine spells
        // `$this.entityIdFk == $that.entityId` verbatim — the modelJoins goldens, and
        // testPersonToFirmUsingFromProject's XStore plan equals its single-store plan): $this and $that are
        // the oriented rows, a property an end's SET declares as a local (+p) its marker
        SetNode body = b.linkedAsWritten(endA.setId(), endB.setId(), (src, tgt) -> {
            Map<String, BodyBuilder.View> views = new LinkedHashMap<>();
            views.put("this", view(b, thatFirst ? tgt : src, thisEnd));
            views.put("that", view(b, thatFirst ? src : tgt, thatEnd));
            return b.written(lines.get(0).expression(), views);
        });
''')
p.cut('''    /** The view of an end's row in the property-space condition''','''    private static boolean commutes(AppliedFunction call) {''','''    /** The view of an end's row in the property-space condition: the row itself, a property the end's SET declares
     *  as a local ({@code +p}) the {@code legacyLocalProperty} marker over it. */
    private static BodyBuilder.View view(BodyBuilder b, SetNode row, ResolvedEnd end) {
        // NOTE (batch 110 probe): the marker is Any-typed, so an ORDERING comparison over a +prop on this route
        // does not type (lessThan(Any, Integer)); a cast to the declared local type was tried and regressed six
        // XStore Pure-end tests — the typed-local read is an open leg of route A
        Map<String, SetNode> locals = new LinkedHashMap<>();
        for (String local : end.locals()) {
            locals.put(local, b.exact(Pure.Lite.LEGACY_LOCAL_PROPERTY, row, b.text(local)));
        }
        return b.whole(row, locals);
    }

    private static Map<String, String> locals(ResolvedEnd end) {
        Map<String, String> locals = new LinkedHashMap<>();
        end.locals().forEach(local -> locals.put(local, local));
        return locals;
    }

    /** What a line of a cross-store association states: its condition, and what each variable of that is. */
    record Stated(ValueSpecification written, Map<String, Side> of) {
    }

    /** What a variable of a line's condition is: the row of the association's first end or of its second, read as a row
     *  itself ({@code whole}) or by its properties alone, {@code reads} what each of these is read as. */
    record Side(boolean first, boolean whole, Map<String, ?> reads) {
    }

    /** That the lines of a cross-store association state one condition, which is then the first's, in its AUTHORED
     *  operand order. The two directions must AGREE (audit S6): a single shared predicate is required for now. */
    static void requireOne(List<Stated> lines, String assocName, String mappingName) {
        Stated first = lines.get(0);
        for (Stated line : lines) {
            if (!sameCondition(line.written(), line.of(), first.written(), first.of())) {
                throw new NotImplementedException(
                        "XStore association '" + assocName
                        + "' has direction-specific conditions; a single"
                        + " shared predicate is required for now (mapping="
                        + mappingName + ")");
            }
        }
    }

    private static @com.legend.base.Nullable Side side(ValueSpecification of, Map<String, Side> sides) {
        return of instanceof Variable v ? sides.get(v.name()) : null;
    }

    /** Whether {@code a} and {@code b}, each over its own variables, are one condition: the same expression
     *  over the same rows' reads, but for the order of the operands of an equality, a conjunction or a
     *  disjunction, which commute (the two direction lines write one predicate with {@code $this} and
     *  {@code $that} exchanged, {@code $this.id == $that.firmId} and {@code $this.firmId == $that.id}, and may
     *  order its conjuncts differently). */
    private static boolean sameCondition(ValueSpecification a, Map<String, Side> ofA,
            ValueSpecification b, Map<String, Side> ofB) {
        if (a instanceof Variable va && b instanceof Variable vb) {
            // (a variable that is not its row whole is itself alone)
            Side rowA = side(va, ofA);
            Side rowB = side(vb, ofB);
            boolean wholeA = rowA != null && rowA.whole();
            boolean wholeB = rowB != null && rowB.whole();
            return wholeA && wholeB ? rowA.first() == rowB.first() : wholeA == wholeB && va.name().equals(vb.name());
        }
        if (a instanceof AppliedProperty pa && b instanceof AppliedProperty pb) {
            Side rowA = side(pa.receiver(), ofA);
            Side rowB = side(pb.receiver(), ofB);
            if (rowA == null || rowB == null) {
                return rowA == rowB && pa.property().equals(pb.property())
                        && sameCondition(pa.receiver(), ofA, pb.receiver(), ofB);
            }
            Object readA = rowA.reads().get(pa.property());
            Object readB = rowB.reads().get(pb.property());
            return rowA.first() == rowB.first() && (readA == null || readB == null
                    ? readA == readB && pa.property().equals(pb.property()) : readA.equals(readB));
        }
        if (a instanceof AppliedFunction fa && b instanceof AppliedFunction fb) {
            List<ValueSpecification> pa = fa.parameters();
            List<ValueSpecification> pb = fb.parameters();
            if (!fa.function().equals(fb.function()) || pa.size() != pb.size()) {
                return false;
            }
            return sameConditions(pa, ofA, pb, ofB) || pa.size() == 2 && commutes(fa)
                    && sameCondition(pa.get(0), ofA, pb.get(1), ofB)
                    && sameCondition(pa.get(1), ofA, pb.get(0), ofB);
        }
        if (a instanceof PureCollection ca && b instanceof PureCollection cb) {
            return sameConditions(ca.values(), ofA, cb.values(), ofB);
        }
        if (a instanceof LambdaFunction la && b instanceof LambdaFunction lb) {
            return la.parameters().equals(lb.parameters()) && sameConditions(la.body(), ofA, lb.body(), ofB);
        }
        return a.equals(b);
    }

''')
p.cut("    private static boolean sameConditions(List<ValueSpecification> a, Map<String, SetNode.View> viewsA,","            if (!sameCondition(a.get(i),",'''    private static boolean sameConditions(List<ValueSpecification> a, Map<String, Side> ofA,
            List<ValueSpecification> b, Map<String, Side> ofB) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
''')
p.r("            if (!sameCondition(a.get(i), viewsA, b.get(i), viewsB)) {","            if (!sameCondition(a.get(i), ofA, b.get(i), ofB)) {")
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.save()
p=F('SetWalk')
p.r("import com.legend.compiler.spec.SetNodes;\n","import com.legend.compiler.spec.BodyBuilder;\n")
p.r("import com.legend.model.ClassMapping;\n","import com.legend.model.ClassDefinition;\nimport com.legend.model.ClassMapping;\n")
p.r("import com.legend.model.SetNode;\n","import com.legend.model.SetBody;\nimport com.legend.model.SetNode;\n")
p.save()
p=F('ResolvedAssociation')
p.r("import java.util.List;\n","import java.util.LinkedHashMap;\nimport java.util.List;\nimport java.util.Map;\n")
p.save()
