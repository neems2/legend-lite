import pathlib, shutil, sys
N = pathlib.Path('/tmp/claude-0/s/042001204567/scratchpad/land/core/src/main/java/com/legend/normalizer')
D = pathlib.Path('/tmp/claude-0/s/042001204567/scratchpad/s6/d')
for f in ('RelationReads.java', 'ResolvedEnd.java', 'ResolvedAssociation.java', 'ModelJoinNesting.java'):
    shutil.copyfile(D / f, N / f)
def edit(name, pairs):
    p = N / name; s = p.read_text()
    for old, new in pairs:
        c = s.count(old)
        if c != 1: sys.exit(f'{name}: {c}: {old[:100]!r}')
        s = s.replace(old, new)
    p.write_text(s)
def cut(name, a, b, new):
    p = N / name; s = p.read_text()
    if s.count(a) != 1 or s.count(b) != 1: sys.exit(f'{name}: {s.count(a)} {a[:80]!r} {s.count(b)} {b[:80]!r}')
    i, j = s.index(a), s.index(b)
    if i >= j: sys.exit(f'{name}: order')
    p.write_text(s[:i] + new + s[j:])
edit('Found.java', [('''            throw failure;
        }
        return value;
    }
''', '''            throw failure;
        }
        return value;
    }

    /** What was found, of a thing the model has or the finding refuses; its refusal, raised. */
    T found() {
        return java.util.Objects.requireNonNull(get(), "a thing the model has, or its refusal");
    }
''')])
edit('ResolvedRelation.java', [('''        /** The relation, as the set's function reads it. */
        com.legend.model.SetNode read() {
            if (written == null) {
                throw new NotImplementedException(java.util.Objects.requireNonNull(gap));
            }
            return new com.legend.model.SetNode.Pure(written);
        }
''', '''        /** The relation, as the set's function reads it. */
        com.legend.model.SetNode read() {
            return new com.legend.model.SetNode.Pure(java.util.Objects.requireNonNull(orGap().written));
        }

        /** These rows, their gap raised. */
        Rows orGap() {
            if (written == null) {
                throw new NotImplementedException(java.util.Objects.requireNonNull(gap));
            }
            return this;
        }
''')])
cut('MappingNormalizer.java', '''    /**
     * XStore association over two Relation-function class mappings: the end
''', '''    // ====================================================================
    // M2M (ClassMapping.Pure)  —  doc §5.5
''', '''    /**
     * XStore association over two ends with rows (a Relation set's, or a
     * table-backed set's column view): the end
     * expression ({@code $this.id == $that.firmId}) reads the two relations'
     * COLUMNS (mapping-local {@code +} columns
     * included — that is what they exist for) and rides the SAME
     * {@code legacyAssocPredicate(a, b, srcRel, tgtRel, {s,t|cond})}
     * emission the table-backed path uses: the relation args type the
     * lambda's rows through the ordinary kernel, and the resolver reads
     * the oriented condition off the call.
     */
    static FunctionDefinition synthesizeXStoreMapping(ResolvedMapping md,
            AssociationMapping.Cross xs, AssociationDefinition ad, ResolvedAssociation.Cross resolved,
            ModelBuilder model) {
        String classA = ad.property1().targetClassFqn();
        String classB = ad.property2().targetClassFqn();
        ResolvedEnd endA = resolved.a().found();
        SetNode rowsA = ResolvedEnd.rows(endA, md, model);
        ResolvedEnd endB = resolved.b().found();
        SetNode rowsB = ResolvedEnd.rows(endB, md, model);
        Found<List<ResolvedAssociation.Condition>> conditions = resolved.conditions();
        if (conditions == null) {
            // route A (docs/XSTORE_LEG.md): property-space emission, sets pinned by id
            return XStorePureEnds.synthesize(md, xs, resolved, classA, classB, endA, endB);
        }
        SetNode.Row srcRow = new SetNode.Row("srcRow");
        SetNode.Row tgtRow = new SetNode.Row("tgtRow");
        boolean selfAssoc = classA.equals(classB);
        // ORIENTATION (the resolver's associationJoin contract): for
        // DISTINCT end classes the cond binds (srcRow=classA-row,
        // tgtRow=classB-row), so a property1 line's $that (the property1
        // destination = classA) maps to srcRow. A SELF-association cannot
        // orient by class — the pinned convention is "property1's
        // destination on tgtRow" (the table-backed emission binds {target}
        // there), which is the INVERSE mapping (audit 8 S1).
        List<SetNode.Pure> conds = new ArrayList<>();
        List<ResolvedAssociation.Condition> lines = conditions.found();
        for (int at = 0; at < lines.size(); at++) {
            boolean isProp1 = resolved.first()[at];
            SetNode.Row thatRow;
            if (selfAssoc) {
                thatRow = isProp1 ? tgtRow : srcRow;
            } else {
                thatRow = isProp1 ? srcRow : tgtRow;
            }
            SetNode.Row thisRow = thatRow == srcRow ? tgtRow : srcRow;
            // the condition stays as it was written ($this.entityIdFk == $that.entityId, never re-ordered):
            // $this and $that are the oriented rows, each property the column its set binds it to
            conds.add(lines.get(at).over(thisRow, thatRow));
        }
        SetNode body = SetNodes.exact(Pure.Lite.LEGACY_ASSOC_PREDICATE, List.of(
                new SetNode.Row("a"), new SetNode.Row("b"),
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                new SetNode.Lambda(List.of(srcRow, tgtRow),
                        List.of(XStorePureEnds.agreed(conds, xs.associationName(), md.qualifiedName())))));
        FunctionDefinition.ParameterDefinition pA = new FunctionDefinition.ParameterDefinition(
                "a", new TypeExpression.NameRef(classA), Multiplicity.Concrete.PURE_ONE);
        FunctionDefinition.ParameterDefinition pB = new FunctionDefinition.ParameterDefinition(
                "b", new TypeExpression.NameRef(classB), Multiplicity.Concrete.PURE_ONE);
        return new FunctionDefinition(
                SynthFqn.mappingAssoc(md.qualifiedName(), xs.associationName()),
                List.of(), List.of(), List.of(pA, pB),
                new TypeExpression.NameRef("meta::pure::metamodel::type::Boolean"),
                Multiplicity.Concrete.PURE_ONE,
                new com.legend.model.NodeBody(body),
                List.of(), List.of())
                .withSynthesizedFrom(new FunctionDefinition.Synthesized(
                        SynthHat.ASSOC, md.qualifiedName(), xs.associationName()));
    }

    /**
     * ModelJoin association: the condition reads the columns of its two
     * ends' rows and rides the legacyAssocPredicate emission (same
     * contract as {@link #synthesizeXStoreMapping}).
     */
    static FunctionDefinition synthesizeModelJoinMapping(ResolvedMapping md,
            AssociationMapping.ModelJoin mj, AssociationDefinition ad2, ResolvedAssociation.Joined resolved,
            ModelBuilder model) {
        String classA = ad2.property1().targetClassFqn();
        String classB = ad2.property2().targetClassFqn();
        SetNode rowsA = ResolvedEnd.rows(resolved.a().found(), md, model);
        SetNode rowsB = ResolvedEnd.rows(resolved.b().found(), md, model);
        ResolvedAssociation.Reading read = resolved.read().found();
        for (Found<ResolvedAssociation.Nested> found : read.hops()) {
            // a NESTED HOP ($employees.address.city): the nested end is joined in beside the row (the engine
            // golden's side subselect: person ⟕ address on Person_Address's condition), the stock NAVIGATE step
            // every @Join property emission uses, so demand/materialization/prefixing are the ONE slot machinery
            ResolvedAssociation.Nested hop = found.found();
            SetNode.Row from = new SetNode.Row("_mj0");
            SetNode.Row to = new SetNode.Row("_mj1");
            SetNode nested = java.util.Objects.requireNonNull(ResolvedEnd.rows(hop.end(), md, model),
                    "the nested end's rows");
            SetNode beside = SetNodes.exact(Pure.Lite.JOIN_SLOT, List.of(
                    java.util.Objects.requireNonNull(hop.fromFirst() ? rowsA : rowsB, "the end's rows"),
                    new SetNode.Col(hop.property(), new SetNode.Lambda(List.of(), List.of(nested)), null, null),
                    new SetNode.Lambda(List.of(from, to), List.of(hop.condition().found().over(from, to)))));
            if (hop.fromFirst()) {
                rowsA = beside;
            } else {
                rowsB = beside;
            }
        }
        SetNode.Row srcRow = new SetNode.Row("srcRow");
        SetNode.Row tgtRow = new SetNode.Row("tgtRow");
        SetNode cond = read.condition().found().over(srcRow, tgtRow);
        SetNode body = SetNodes.exact(Pure.Lite.LEGACY_ASSOC_PREDICATE, List.of(
                new SetNode.Row("a"), new SetNode.Row("b"),
                java.util.Objects.requireNonNull(rowsA, "the first end's rows"),
                java.util.Objects.requireNonNull(rowsB, "the second end's rows"),
                new SetNode.Lambda(List.of(srcRow, tgtRow), List.of(cond))));
        FunctionDefinition.ParameterDefinition pA = new FunctionDefinition.ParameterDefinition(
                "a", new TypeExpression.NameRef(classA), Multiplicity.Concrete.PURE_ONE);
        FunctionDefinition.ParameterDefinition pB = new FunctionDefinition.ParameterDefinition(
                "b", new TypeExpression.NameRef(classB), Multiplicity.Concrete.PURE_ONE);
        return new FunctionDefinition(
                SynthFqn.mappingAssoc(md.qualifiedName(), mj.associationName()),
                List.of(), List.of(), List.of(pA, pB),
                new TypeExpression.NameRef("meta::pure::metamodel::type::Boolean"),
                Multiplicity.Concrete.PURE_ONE,
                new com.legend.model.NodeBody(body),
                List.of(), List.of())
                .withSynthesizedFrom(new FunctionDefinition.Synthesized(
                        SynthHat.ASSOC, md.qualifiedName(), mj.associationName()).ofRelationalLanguage());
    }


''')
cut('MappingNormalizer.java', '''    /** {@code classFqn}'s ~mainTable declaration in {@code md} (loud if absent). A gap of lite's''',
    '''    // ====================================================================
    // EnumeratedColumn  —  doc §5.4.2
''', '')
cut('XStorePureEnds.java', '''    /** An XStore END resolved against the mapping: a Relation(~func) set
''', '''    /**
     * The property-space synthesis — same orientation and
''', '''    /** What the load step finds of a cross-store association mapping, {@code first} telling for each of its lines
     *  whether it maps the association's first property: its two ends, by the sets its first line names, and each
     *  line's condition over their rows, where both have rows that every property is a column of. */
    static ResolvedAssociation.Cross resolve(AssociationMapping.Cross xs, AssociationDefinition ad, boolean[] first,
            ResolvedMapping md, ModelBuilder model) {
        // the line's [srcSet, tgtSet] ids select the sets: srcSet = the
        // OWNING end's, tgtSet = the line's target end's (engine
        // PropertyMappingBuilder uses them the same way)
        AssociationMapping.Cross.XStoreProperty named = xs.propertyMappings2().get(0);
        String setA = first[0] ? named.targetSetId() : named.sourceSetId();
        String setB = first[0] ? named.sourceSetId() : named.targetSetId();
        Found<ResolvedEnd> a = Found.of(() -> ResolvedEnd.of(md, ad.property1().targetClassFqn(), setA, model));
        Found<ResolvedEnd> b = Found.of(() -> ResolvedEnd.of(md, ad.property2().targetClassFqn(), setB, model));
        if (!(a.value() instanceof ResolvedEnd.OfRows endA) || !(b.value() instanceof ResolvedEnd.OfRows endB)
                || endA instanceof ResolvedEnd.OfTable tableA && tableA.lossy()
                || endB instanceof ResolvedEnd.OfTable tableB && tableB.lossy()) {
            return new ResolvedAssociation.Cross(first, a, b, null);
        }
        return new ResolvedAssociation.Cross(first, a, b, Found.of(() -> {
            List<ResolvedAssociation.Condition> conditions = new ArrayList<>();
            for (int at = 0; at < first.length; at++) {
                ValueSpecification written = xs.propertyMappings2().get(at).expression();
                conditions.add(new ResolvedAssociation.Condition(written,
                        "this", RelationReads.of("this", (first[at] ? endB : endA).columns(), xs.associationName(),
                                md.qualifiedName(), Map.of(), model, written),
                        "that", RelationReads.of("that", (first[at] ? endA : endB).columns(), xs.associationName(),
                                md.qualifiedName(), Map.of(), model, written)));
            }
            return conditions;
        }));
    }

''')
edit('XStorePureEnds.java', [
 ('''            AssociationMapping.Cross xs, ResolvedAssociation.Ends ends,
            String classA, String classB, XEnd endA, XEnd endB) {
''', '''            AssociationMapping.Cross xs, ResolvedAssociation.Cross resolved,
            String classA, String classB, ResolvedEnd endA, ResolvedEnd endB) {
'''),
 ('            boolean isProp1 = ends.first()[at];\n', '            boolean isProp1 = resolved.first()[at];\n'),
 ('            XEnd thatEnd = ', '            ResolvedEnd thatEnd = '),
 ('            XEnd thisEnd = ', '            ResolvedEnd thisEnd = '),
 ('    private static SetNode.View view(SetNode.Row row, XEnd end) {', '    private static SetNode.View view(SetNode.Row row, ResolvedEnd end) {'),
 ('        for (String local : end.localProps()) {', '        for (String local : end.locals()) {'),
 ('import com.legend.model.ClassMapping;\n', ''),
 ('import com.legend.model.LegacyMappingDefinition;\n', ''),
 ('import com.legend.model.PropertyMapping;\n', ''),
 ('import java.util.LinkedHashSet;\n', ''),
 ('import java.util.Set;\n', ''),
])
edit('MappingReferences.java', [
 ('''                return new ResolvedAssociation.Ends(first);
            }
            case AssociationMapping.ModelJoin ignored -> {
                return null;
            }
''', '''                return XStorePureEnds.resolve(xs, ad, first, md, model);
            }
            case AssociationMapping.ModelJoin join -> {
                return ModelJoinNesting.resolve(join, ad, md, model);
            }
'''),
 ('''    static @com.legend.base.Nullable ResolvedAssociation checkAssociation(int position, ResolvedMapping md,
''', '''    static ResolvedAssociation checkAssociation(int position, ResolvedMapping md,
'''),
 ('            return new ResolvedAssociation.Predicate(first, null, null);\n', '            return new ResolvedAssociation.Predicate(first, null, null, null);\n'),
 ('''        AssociationSynthesis.OwnAnchors anchors = AssociationSynthesis.lineAnchors(md, ad, first, join, model);
        if (anchors.a() == null && anchors.b() == null) {
            // withheld: neither end has a table to anchor on
            return new ResolvedAssociation.Predicate(first, anchors, null);
        }
''', '''        String classA = ad.property1().targetClassFqn();
        String classB = ad.property2().targetClassFqn();
        AssociationSynthesis.OwnAnchors anchors = AssociationSynthesis.lineAnchors(md, ad, first, join, model);
        String tableless = anchors.a() != null && anchors.b() != null ? null
                : AssociationSynthesis.anchorTableOf(md, classA, model) == null ? classA : classB;
        if (anchors.a() == null && anchors.b() == null) {
            // withheld: neither end has a table to anchor on
            return new ResolvedAssociation.Predicate(first, anchors, null, tableless);
        }
'''),
 ('''            if (join.joins().size() != 1) {
                return new ResolvedAssociation.Predicate(first, anchors, null);
            }
''', '''            if (join.joins().size() != 1) {
                return new ResolvedAssociation.Predicate(first, anchors, null, tableless);
            }
'''),
 ('''                    .orElseThrow(() -> refused(associationAnchorJoinNotFound(hop.joinName(), db, md.qualifiedName()))));
        }
        String classA = ad.property1().targetClassFqn();
        String classB = ad.property2().targetClassFqn();
''', '''                    .orElseThrow(() -> refused(associationAnchorJoinNotFound(hop.joinName(), db, md.qualifiedName()))),
                    tableless);
        }
'''),
 ('''            // withheld: an operation-mapped end
            return new ResolvedAssociation.Predicate(first, anchors, null);
''', '''            // withheld: an operation-mapped end
            return new ResolvedAssociation.Predicate(first, anchors, null, null);
'''),
 ('''                .orElseThrow(() -> refused(associationJoinNotFound(hop.joinName(), hopDb, name, md.qualifiedName()))));
    }
''', '''                .orElseThrow(() -> refused(associationJoinNotFound(hop.joinName(), hopDb, name, md.qualifiedName()))),
                null);
    }
'''),
])
edit('AssociationSynthesis.java', [
 ('                return MappingNormalizer.synthesizeModelJoinMapping(md, mj, ad, model);', '                return MappingNormalizer.synthesizeModelJoinMapping(md, mj, ad, resolved(md, position), model);'),
 ('''            recordWithheld(md, ad, ledger, "end class '"
                    + (anchorTableOf(md, classA, model) == null ? classA : classB)
                    + "' has no table''', '''            recordWithheld(md, ad, ledger, "end class '" + resolved.tableless()
                    + "' has no table'''),
])
cut('ViewRelation.java', '''    /** A class's MAIN SOURCE as a relation expression: the physical
''', '''    static SetNode sourceRefFor(
''', '''    /** An already-resolved table reference as a relation expression: the physical
     * tableReference, or — when the table is a VIEW — the view's
     * RELATION expression (the identity-carrying frame; a bare
     * tableReference would name an unknown physical table). */
''')
print('d1 ok')
