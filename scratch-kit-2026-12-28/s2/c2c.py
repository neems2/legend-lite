exec(open('/tmp/claude-0/s/042001204567/scratchpad/s6/s2/c2a.py').read().split("O='compiler/spec/Overloads.java'")[0])
L='normalizer/LiftedViews.java'
sub(L,'''/**
 * THE store VIEWS as lifted functions (E.5) — ONE owner of every view's
 * relation body. A view is a zero-arg relation function
 * ({@code <db>$view$<name>(): Any[*]}, provenance {@link SynthHat#VIEW})
 * whose single body expression is {@link ViewRelation#viewRelationExpr}'s
 * output; every consumer — the mapping normalizer's 17 expansion sites
 * (a class on a view, a join hop onto a view, an association end on a
 * view) and the lift itself (a view whose root or hop is another view) —
 * reads the SAME body from here, keyed by the view definition's identity
 * (two schemas may declare a view of one name with different bodies).
 *
 * <p>Built BEFORE the mapping normalizer runs and handed to it as an input
 * of the same phase (T4.1 invariant 5: the normalizer never writes into the
 * model index). {@link #liftAll} lifts every view, those a view reads before
 * it, with an identity cycle guard (a view expanding through itself is
 * loud); a mapping reads what was lifted.
 *''','''/**
 * THE store VIEWS as lifted functions (E.5) — ONE owner of every view. A view is a zero-arg relation function
 * ({@code <db>$view$<name>(): Any[*]}, provenance {@link SynthHat#VIEW}) that {@link ViewRelation} writes; whatever
 * reads the view's rows (a class on a view, a join hop onto a view, an association end on a view, a view whose root
 * or hop is another view) writes them where it stands ({@link #rows}), keyed by the view definition's identity (two
 * schemas may declare a view of one name with different bodies).
 *
 * <p>Built BEFORE the mapping normalizer runs and handed to it as an input
 * of the same phase (T4.1 invariant 5: the normalizer never writes into the
 * model index). {@link #liftAll} finds what every view reads, the views a view reads before
 * it, with an identity cycle guard (a view expanding through itself is
 * loud).
 *''')
sub(L,''' * ({@code FunctionDefinition.Synthesized#withGap}): a function or a query that names the view is typed by the
 * signature, and the query that needs its rows is refused with the gap.
 */''',''' * for a body: a function or a query that names the view is typed by the
 * signature, and the query that needs its rows is refused with the gap.
 */''')
sub(L,'''    private final Map<DatabaseDefinition.ViewDefinition, TypedSpec> bodies =
            new IdentityHashMap<>();
''','''    private final Map<DatabaseDefinition.ViewDefinition, BodyWriter> writers =
            new IdentityHashMap<>();
''')
sub(L,'import com.legend.compiler.spec.BodyBuilder;\n','import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.compiler.spec.BodyWriter;\n')
cut(L,'''    /** The view's relation body — the lifted function's one body expression. Throws the view's own wall where it''',
'''    /** Lifts {@code view}, once:''','''    /** The view's rows, written with {@code b}. Raises the view's own wall where it could not be lifted (the same
     *  exception at every site, another view's or a mapping's). */
    TypedSpec rows(BodyBuilder b, DatabaseDefinition.ViewDefinition view) {
        return writer(view).write(b);
    }

    /** What writes {@code view}'s rows, or its wall, raised. */
    BodyWriter writer(DatabaseDefinition.ViewDefinition view) {
        RuntimeException wall = walls.get(view);
        if (wall != null) {
            throw wall;
        }
        BodyWriter writer = writers.get(view);
        if (writer != null) {
            return writer;
        }
        ModelBuilder.ViewLift owner = owners.get(view);
        if (owner == null) {
            throw undeclared(view);
        }
        throw new ModelException(LegendCompileException.Phase.NORMALIZE, "view '" + owner.spelling()
                + "' expands through itself (cyclic view-on-view chain); store=" + owner.ownerDb());
    }

''')
sub(L,'''    /** Lifts {@code view}, once: it has a body from here on, or its wall. One that is being lifted has neither yet. */''',
'''    /** Lifts {@code view}, once: it can be written from here on, or has its wall. One that is being lifted has neither
     *  yet. */''')
sub(L,'if (owner == null || bodies.containsKey(view) || walls.containsKey(view) || !expanding.add(view)) {','if (owner == null || writers.containsKey(view) || walls.containsKey(view) || !expanding.add(view)) {')
cut(L,'''                walls.put(view, atRun);
                functions.put(view, function(owner, view, signature, com.legend.model.FunctionBody.of(List.of()), atRun));
                return;''','''        } catch (UnsupportedMappingException gap) {
            // met before the view had a signature: no function carries it''','''                unwritten(owner, view, signature, atRun);
                return;
            }
            try {
                BodyWriter writer = ViewRelation.writer(view, owner.spelling(), owner.ownerDb(), model, this,
                        signature, record);
                writers.put(view, writer);
                functions.put(view, function(owner, view, signature, writer));
            } catch (UnsupportedMappingException gap) {
                // a shape lite cannot write yet: the view keeps its function, whose signature is known and whose body
                // raises the gap for whatever needs the view's rows
                unwritten(owner, view, signature, gap);
            } catch (ModelException e) {
                if (!CompileKind.raisedAtRun(e)) {
                    throw e;
                }
                // the wall of a view this one reads (its root, or a join's target), when that wall is the model's
                // error raised at run (that view's filter reads a table it does not join): this view's too, kept as a
                // gap is, so it fails no build; lite's edition refuses it at compile (SpecCompiler.checkEveryBody)
                // and every edition at the first query that needs the view's rows
                unwritten(owner, view, signature, e);
            }
''')
sub(L,'''    /** The platform kind the column holds, as its view was lifted:''','''    /** Keep {@code view} with its signature and {@code refusal}, its wall, for a body: what reads the signature is
     *  answered, and what needs the rows is refused. */
    private void unwritten(ModelBuilder.ViewLift owner, DatabaseDefinition.ViewDefinition view,
            com.legend.compiler.element.type.Type.RelationType signature, RuntimeException refusal) {
        RuntimeException wall = refusal instanceof ModelException mistake && mistake.element() == null
                ? ModelException.attributed(mistake, owner.ownerDb()) : refusal;
        walls.put(view, wall);
        functions.put(view, function(owner, view, signature, b -> {
            throw wall;
        }));
    }

    /** The platform kind the column holds, as its view was lifted:''')
sub(L,'''            com.legend.compiler.element.type.Type.RelationType signature, com.legend.model.FunctionBody body,
            @com.legend.base.Nullable RuntimeException wall) {
        FunctionDefinition.Synthesized from =
                new FunctionDefinition.Synthesized(SynthHat.VIEW, owner.ownerDb(), view.name()).ofRelationalLanguage();
        return new FunctionDefinition(owner.fqn(), List.of(), List.of(), List.of(), spell(signature),
                Multiplicity.Concrete.PURE_ONE, body, List.of(), List.of())
                .withSynthesizedFrom(wall == null ? from : from.withWall(wall));
''','''            com.legend.compiler.element.type.Type.RelationType signature, BodyWriter writer) {
        return new FunctionDefinition(owner.fqn(), List.of(), List.of(), List.of(), spell(signature),
                Multiplicity.Concrete.PURE_ONE, writer, List.of(), List.of())
                .withSynthesizedFrom(new FunctionDefinition.Synthesized(SynthHat.VIEW, owner.ownerDb(), view.name())
                        .ofRelationalLanguage());
''')
sub(L,'''     *  stays the view's wall and is neither ({@link #body} throws it again where the view is read). */''','''     *  stays the view's wall and is neither ({@link #writer} raises it again where the view is read). */''')

V='normalizer/ViewRelation.java'
cut(V,'''    /** THE view's relation body — called by {@link LiftedViews#lift} ONCE per''','''    /** A chain an expression of a view navigates.''','''    /** What writes a view's rows: called by {@link LiftedViews#lift} ONCE per
     *  view, which finds here what the view reads: a view whose root or hop is another view reads that view's rows
     *  from the same owner, which lifts it first. {@code record} is what the view's record resolved (its root table, its
     *  filter): the view's own errors were the record's to find, so what cannot be written here is a gap. */
    static BodyWriter writer(DatabaseDefinition.ViewDefinition view, String viewName, String db,
            ModelBuilder model, LiftedViews views,
            com.legend.compiler.element.type.Type.RelationType signature,
            com.legend.compiler.element.ViewRecord.Checked record) {
        String phys = record.mainTable();
        // the columns the SIGNATURE declares [1] — a PRIMARY KEY of the view, a
        // NOT NULL column — conform by emission: the store's own trust wrap
        // (Pure.Lite.TRUST_ONE erases in SQL); the compiler checks the rest
        java.util.Set<String> ones = new java.util.HashSet<>();
        for (com.legend.compiler.element.type.Type.Column c : signature.columns()) {
            if (c.multiplicity().equals(com.legend.compiler.element.type.Multiplicity.Bounded.ONE)) {
                ones.add(c.name());
            }
        }
        // VIEW-ON-VIEW: the inferred root is itself a view — expand it
        // recursively as the SOURCE relation (engine lineage model:
        // orderPnlViewOnView → root → (v) orderPnlView → (t) orderPnlTable;
        // scanRelationsTests.pure golden). The outer view's ColumnRefs
        // spell <innerView>.<declaredCol>, which is exactly the inner
        // relation's output row, so the scope key stays `phys`.
        StoreRelation root = StoreRelation.of(new LegacyMappingDefinition.TableReference(db, phys), model);
        // JOIN-NAVIGATING expressions (orderPnl: @Join | T.COL), a column's, the ~filter's, a ~groupBy key's, hoist as
        // slots on a real Pipeline before any is translated: the JoinNavigation arm of RelOpTranslator resolves a
        // navigation through the slot its chain was carried in
        List<Hoist> hoists = new ArrayList<>();
        for (DatabaseDefinition.ViewDefinition.ViewColumnMapping vc : view.columnMappings()) {
            hoist(vc.expression(), vc.name(), root, model, views, hoists);
        }
        // the filter's definition is the record's: found, or the view was refused before this ran
        DatabaseDefinition.FilterDefinition viewFilterDef = record.filter();
        // a direct filter's condition is read as legend-engine reads it, a column of the root's plain name on the root
        // (ViewRecord.readOnTheTable), so the lift reads what the record counts as the root
        RelationalOperation condition = null;
        Through through = null;
        if (viewFilterDef != null && view.filter() instanceof FilterMapping.JoinMediated mediated) {
            String of = mediated.inner() ? null : viewName + "_filter";
            ResolvedSet.Chain chain = ResolvedSet.chain(mediated.joins(), mediated.sourceDb(), of, root, null, model,
                    views);
            through = new Through(mediated, new Hoist(of, chain), ResolvedSet.kept(viewFilterDef,
                    mediated.filter() instanceof com.legend.model.FilterPointer.Cross c ? c.db() : db, chain, root,
                    null, model, views));
        } else if (viewFilterDef != null) {
            condition = JoinChainEmission.nullSafe(
                    com.legend.compiler.element.ViewRecord.readOnTheTable(viewFilterDef.condition(), phys), db, model);
            hoist(condition, viewName + "_filter", root, model, views, hoists);
        }
        for (RelationalOperation keyOp : view.groupByColumns()) {
            hoist(keyOp, viewName + "_groupBy", root, model, views, hoists);
        }
        Read read = new Read(view, viewName, root, hoists, condition, through, ones, views);
        read.liftWhatItReads();
        if (through != null && root.missing() != null) {
            // legal in legend-engine, so no error of the model: the view's columns may read another database's table
            throw new UnsupportedMappingException("a filter through joins of the table '" + phys + "', which " + db
                    + " neither declares nor includes, is not supported yet");
        }
        return read;
    }

    /** A view's filter through joins: its chain, and what a row must meet at its end. */
    private record Through(FilterMapping.JoinMediated mapping, Hoist hoist, ResolvedSet.Condition keeps) {
    }

    /**
     * A view, with all it reads found, which writes its rows wherever they are read.
     *
     * @param condition the filter's, where it goes through no join
     * @param ones      the columns the view's signature declares {@code [1]}
     */
    private record Read(DatabaseDefinition.ViewDefinition view, String name, StoreRelation root, List<Hoist> hoists,
            @com.legend.base.Nullable RelationalOperation condition, @com.legend.base.Nullable Through through,
            java.util.Set<String> ones, LiftedViews views) implements BodyWriter {

        /** The views this one reads, its root and those its chains land on, lifted: each can be written, or its wall is
         *  this view's too. */
        void liftWhatItReads() {
            List<DatabaseDefinition.ViewDefinition> read = new ArrayList<>();
            if (root.view() != null) {
                read.add(root.view());
            }
            hoists.forEach(hoist -> read.addAll(hoist.chain().views()));
            if (through != null) {
                read.addAll(through.hoist().chain().views());
            }
            read.forEach(views::lift);
            read.forEach(views::writer);
        }

        @Override
        public TypedSpec write(BodyBuilder b) {
            TypedSpec source = root.rows(b, views);
            if (through != null && through.mapping().inner()) {
                source = JoinChainEmission.rowsKept(Pipeline.forView(b, source, views, root), through.mapping(),
                        through.hoist().chain(), through.keeps(), null);
            }
            Pipeline vp = Pipeline.forView(b, source, views, root);
            for (Hoist hoist : hoists) {
                hoist.onto(vp);
                vp.navigates(hoist.chain());
            }
            // before the filter's own joins: a table only the filter joins is in no column's reach
            java.util.function.Function<TypedSpec, RelOpTranslator> reading = vp.reading();
            TypedSpec src = vp.expr;
            if (condition != null) {
                // a table the filter reads that the view does not join is the record's to find, before this ran
                // (ViewRecord.Checked#raisedAtRun): a table two of the view's joins reach, and a joined table the
                // filter spells otherwise than its join does, are the translator's to answer
                src = b.filter(src, "vr", row -> reading.apply(row).translate(condition));
            } else if (through != null && !through.mapping().inner()) {
                through.hoist().onto(vp);
                src = b.filter(vp.expr, "vr", row -> JoinChainEmission.filterThroughJoins(vp, through.mapping(),
                        through.hoist().chain(), through.keeps(), row));
            }
            if (GroupBySynthesis.groups(view)) {
                src = GroupBySynthesis.viewRows(vp, src, reading, view, name, ones);
            } else {
                src = b.project(src, "vr", row -> {
                    RelOpTranslator over = reading.apply(row);
                    List<BodyBuilder.Column> cols = new ArrayList<>(view.columnMappings().size());
                    for (DatabaseDefinition.ViewDefinition.ViewColumnMapping vc : view.columnMappings()) {
                        cols.add(new BodyBuilder.Column(vc.name(),
                                declaredOne(b, ones, vc.name(), over.value(vc.expression()))));
                    }
                    return cols;
                });
            }
            // over the view's DECLARED columns, as the engine projects them (pureToSQLQuery.pure:5147-5157)
            return view.distinct() ? b.distinct(src) : src;
        }
    }

''')
cut(V,'''    /** The views a view reads, its root and those its chains land on, lifted: each is there to be read, or its wall''','''    /** A column value the signature declares {@code [1]}, trusted to one''','')
sub(V,'import com.legend.compiler.spec.BodyBuilder;\n','import com.legend.compiler.spec.BodyBuilder;\nimport com.legend.compiler.spec.BodyWriter;\n')
sub('normalizer/StoreRelation.java','''    /** Its rows: a view's as the view was lifted, else the table's. */
    TypedSpec rows(BodyBuilder b, LiftedViews views) {
        return view != null ? views.body(view) : b.table(db(), table);''','''    /** Its rows: the view's, else the table's. */
    TypedSpec rows(BodyBuilder b, LiftedViews views) {
        return view != null ? views.rows(b, view) : b.table(db(), table);''')
J='normalizer/JoinChainEmission.java'
sub(J,'return place.view() != null ? p.views.body(place.view()) : p.b.table(db, place.table());','return place.view() != null ? p.views.rows(p.b, place.view()) : p.b.table(db, place.table());')
sub(J,': view != null ? p.views.body(view) : p.b.table(db, tgt), (s, t) -> joined.on(p.b, s, t)));',': view != null ? p.views.rows(p.b, view) : p.b.table(db, tgt), (s, t) -> joined.on(p.b, s, t)));')
sub('normalizer/UnionSynthesis.java','midView != null ? p.views.body(midView)','midView != null ? p.views.rows(p.b, midView)')

F='model/FunctionDefinition.java'
sub(F,'''     *                   ({@link #ofRelationalLanguage})
     * @param wall       what a reader of the body meets where lite did not write one ({@link #withWall}): a gap of
     *                   lite's, or an error of the model raised at run; null for a body that was written
     */''','''     *                   ({@link #ofRelationalLanguage})
     */''')
sub(F,'''                              @com.legend.base.Nullable String forwardProperty, boolean relationalLanguage,
                              @com.legend.base.Nullable RuntimeException wall) {''','''                              @com.legend.base.Nullable String forwardProperty, boolean relationalLanguage) {''')
sub(F,'this(hat, ownerFqn, memberName, null, false, null);','this(hat, ownerFqn, memberName, null, false);')
sub(F,'this(hat, ownerFqn, memberName, forwardProperty, false, null);','this(hat, ownerFqn, memberName, forwardProperty, false);')
cut(F,'''        /** This provenance for a body lite DID NOT WRITE:''','''        /** This provenance for a body that is the RELATIONAL MAPPING LANGUAGE's translation''','')
sub(F,'return new Synthesized(hat, ownerFqn, memberName, forwardProperty, true, wall);','return new Synthesized(hat, ownerFqn, memberName, forwardProperty, true);')
W='compiler/spec/typed/TypedViewRelation.java'
cut(W,'''    /** The refusal of whatever needs the rows of a view,''','''    /** THE one mint: the lifted view''','')
S='compiler/spec/SpecCompiler.java'
sub(S,'''        // a view lite did not write has no body to type: what needs it meets the wall (a gap of lite's, or the
        // model's error raised at run)
        RuntimeException wall = com.legend.compiler.spec.typed.TypedViewRelation.wallOf(fn);
        if (wall != null) {
            throw wall;
        }
''','')
sub(S,'''        // neither upstream compiler looks inside a view's column, so its lifted function is typed on lite's edition
        // alone, and on none for a view lite did not lift, whose function has no body. Named by the index's views,
        // never by its functions, which would expand every mapping to list them
''','''        // neither upstream compiler looks inside a view's column, so its lifted function is typed on lite's edition
        // alone, where an error of the model that stops its writing is the database's. Named by the index's views,
        // never by its functions, which would expand every mapping to list them
''')
sub(S,'''                    RuntimeException wall = null;
                    for (TypedFunction f : ctx.findFunction(fqn)) {
                        wall = wall != null ? wall : com.legend.compiler.spec.typed.TypedViewRelation.wallOf(f);
                    }
                    if (!everyFunction || wall != null) {
                        untyped.add(fqn);
                    }
                    if (wall != null && counts(wall, everyFunction)) {
                        failures.putIfAbsent(db.qualifiedName(), wall);
                    }
''','''                    if (!everyFunction) {
                        untyped.add(fqn);
                        return;
                    }
                    for (TypedFunction f : ctx.findFunction(fqn)) {
                        RuntimeException refusal = unwritten(f);
                        if (refusal != null) {
                            untyped.add(fqn);
                            if (counts(refusal, true)) {
                                failures.putIfAbsent(db.qualifiedName(), refusal);
                            }
                            return;
                        }
                    }
''')
sub('resolver/StoreEscapees.java','''        if (n instanceof com.legend.compiler.spec.typed.TypedUserCall uc
                && com.legend.compiler.spec.typed.TypedViewRelation.wallOf(uc.callee())
                        instanceof RuntimeException wall) {
            // a store view lite did not lift, which this query reads by name: its call stood (the inliner had no body
            // to put in its place), and the view's wall (a gap, or the model's error raised at run) is met here, at use
            throw wall;
        }
''','')
for f,s in out.items():
    open(R+f,'w').write(s)
print('written', list(out))
