def sub(p,pairs):
    s=open(p,encoding='utf-8').read()
    for a,b in pairs:
        assert s.count(a)==1,(p,s.count(a),a[:110])
        s=s.replace(a,b)
    open(p,'w',encoding='utf-8').write(s)
sub('Pipeline.java',[
('''                ResolvedSet.Chain resolved = java.util.Objects.requireNonNull(navigated.get(new Written(
                        db != null ? db : main.db(), chain)), "a chain an expression takes is resolved at load");
''','''                Written taken = new Written(db != null ? db : main.db(), chain);
                com.legend.error.NotImplementedException gap = unreached.get(taken);
                if (gap != null) {
                    throw gap;
                }
                ResolvedSet.Chain resolved = java.util.Objects.requireNonNull(navigated.get(taken),
                        "a chain an expression takes is resolved at load");
'''),
])
sub('SetWalk.java',[
# the walk's head
('''     * decides first (a name found, a rule held, a refusal raised) and then, with a ledger, writes its part of the
     * pipeline. The set's parts.
     */
    MappingNormalizer.RelationalParts run() {
        innerSource();
        return java.util.Objects.requireNonNull(passes(java.util.Objects.requireNonNull(routes())));
    }

    /** The walk where it only decides. Nothing is decided past routes that are a gap of lite's. */
    void decide() {
        innerSource();
        ResolvedSet.Routed routes = routes();
        if (routes != null) {
            passes(routes);
        }
    }
''','''     * decides first (a name found, a rule held, a refusal raised) and then, with a ledger, writes its part of the
     * pipeline. The set's parts.
     */
    MappingNormalizer.RelationalParts run() {
        innerSource();
        return java.util.Objects.requireNonNull(passes(routes()));
    }

    /** The walk where it only decides. */
    void decide() {
        innerSource();
        passes(routes());
    }
'''),
('''        navigations(tree.inLines().carried(), held(routes));
        if (p != null) {
            tree.inLines().apart().forEach(p::navigates);
        }
        navigations(tree.inKeys(), FromTable.NO);
''','''        for (ResolvedSet.Chain chain : tree.inLines().carried()) {
            try {
                navigation(chain, FromTable.YES);
            } catch (NotImplementedException gap) {
                if (p == null || rcm.distinct()) {
                    throw gap;
                }
                p.unreached(chain, gap);
            }
        }
        if (p != null) {
            tree.inLines().apart().forEach(p::navigates);
        }
        for (ResolvedSet.Chain key : tree.inKeys()) {
            navigation(key, FromTable.NO);
        }
'''),
('''        if (condition != null) {
            navigations(condition.joins(), FromTable.NO);
        }
''','''        if (condition != null) {
            for (ResolvedSet.Chain chain : condition.joins()) {
                navigation(chain, FromTable.NO);
            }
        }
'''),
('''    /** The join navigations inside expressions, each walked from the set's table. */
    private void navigations(List<ResolvedSet.Chain> chains, FromTable held) {
        for (ResolvedSet.Chain chain : chains) {
            JoinChainEmission.walkChain(p, chain, null, null, mainTable, md, held);
            if (p != null) {
                p.navigates(chain);
            }
        }
    }

    /**
     * The routed joins ({@code prop[setId]}) of the lines the set writes, as its resolution gathered them: an Inline
     * splice that returns to itself is refused here. Null where a property is routed under two owners, a gap of
     * lite's: nothing is built past it, and nothing more of this set is decided.
     */
    private ResolvedSet.@com.legend.base.Nullable Routed routes() {
        ResolvedSet.Routed written = tree.routed();
        if (p == null) {
            if (written.refusal() != null) {
                throw refused(written.refusal());
            }
            return written.gap() == null ? written : null;
        }
''','''    /** A join navigation inside an expression, walked from the set's table. */
    private void navigation(ResolvedSet.Chain chain, FromTable held) {
        JoinChainEmission.walkChain(p, chain, null, null, mainTable, md, held);
        if (p != null) {
            p.navigates(chain);
        }
    }

    /**
     * The routed joins ({@code prop[setId]}) of the lines the set writes, as its resolution gathered them: an Inline
     * splice that returns to itself is refused here.
     */
    private ResolvedSet.Routed routes() {
        ResolvedSet.Routed written = tree.routed();
        if (p == null) {
            if (written.refusal() != null) {
                throw refused(written.refusal());
            }
            return written;
        }
'''),
('''                "property '" + property + "' routes to " + reason + "; the property is dropped from this synthesis"));
        if (read.gap() != null) {
            throw new NotImplementedException(read.gap());
        }
        return written;
    }

    /** Where the chain of {@code line}, a line of {@code property}, which holds {@code held}, goes. */
    private JoinChainEmission.Navigated navigated(String property, ResolvedSet.Line line,
            @com.legend.base.Nullable Held held) {
        return''','''                "property '" + property + "' routes to " + reason + "; the property is dropped from this synthesis"));
        return written;
    }

    /** Where the chain of {@code line}, a line of {@code property}, which holds {@code held}, goes. */
    private JoinChainEmission.Navigated navigated(String property, ResolvedSet.Line line,
            @com.legend.base.Nullable Held held) {
        String gap = tree.routes().gaps().get(property);
        if (gap != null) {
            throw new NotImplementedException(gap);
        }
        return'''),
('''    /** Whether a chain is held to legend-pure's rule that each hop reads the table the chain has reached: a line the
     *  set does not read still routes its property, so the lines it reads are held as the set as written holds them,
     *  and to none where its routes are a gap. A routed property's chain is held to none: it lands where the routes
     *  say, in the pipeline alone. */
    private static FromTable held(ResolvedSet.Routed routes) {
        return routes.gap() == null ? FromTable.YES : FromTable.NO;
    }

    /**
     * Pass 1: the chains a line carries of itself, descending where an embedded block's lines and a spliced set's
     * do. A routed property's chain lands where its routes say, so it is held to no rule here, and one the
     * classification dropped writes nothing; that an association's line starts at the set's table is legend-pure's
     * rule alone, an edition's check ({@link MappingReferences#associationChainsFromTheirTables}).
     * {@code pm} is line {@code at} of a run of lines of {@code owner}; {@code declared}: what {@code owner}
     * declares of them, null where the model has no such class.
     */
    private void structural(PropertyMapping pm, ResolvedSet.Line line, String owner,
            @com.legend.base.Nullable Declared declared, int at,
            @com.legend.base.Nullable Pipeline p, ResolvedSet.Routed routes) {
        switch (pm) {
''','''    /** A line's part of pass 1 ({@link #chains}). What lite cannot write of it, its property is refused with. */
    private void structural(PropertyMapping pm, ResolvedSet.Line line, String owner,
            @com.legend.base.Nullable Declared declared, int at,
            @com.legend.base.Nullable Pipeline p, ResolvedSet.Routed routes) {
        try {
            chains(pm, line, owner, declared, at, p, routes);
        } catch (NotImplementedException gap) {
            unwritten(pm, gap);
        }
    }

    /** Lite cannot write {@code pm}: its property is refused with {@code gap}, where a query reads it. But the rows of
     *  a {@code ~distinct} set are told apart by what its lines read, so without one they are not known. */
    private void unwritten(PropertyMapping pm, NotImplementedException gap) {
        if (p == null || rcm.distinct()) {
            throw gap;
        }
        p.unwritten.put(pm, gap);
    }

    /**
     * Pass 1: the chains a line carries of itself, descending where an embedded block's lines and a spliced set's
     * do. A chain is held to legend-pure's rule that each hop reads the table the chain has reached, but a routed
     * property's, which lands where its routes say, in the pipeline alone; a line the set does not read routes its
     * property all the same. One the classification dropped writes nothing; that an association's line starts at the
     * set's table is legend-pure's rule alone, an edition's check
     * ({@link MappingReferences#associationChainsFromTheirTables}).
     * {@code pm} is line {@code at} of a run of lines of {@code owner}; {@code declared}: what {@code owner}
     * declares of them, null where the model has no such class.
     */
    private void chains(PropertyMapping pm, ResolvedSet.Line line, String owner,
            @com.legend.base.Nullable Declared declared, int at,
            @com.legend.base.Nullable Pipeline p, ResolvedSet.Routed routes) {
        switch (pm) {
'''),
('''                        mainTable, md, held(routes) == FromTable.NO
                                || routes.properties().contains(j.propertyName()) ? FromTable.NO
                                : FromTable.BUT_AN_ASSOCIATIONS);
''','''                        mainTable, md, routes.properties().contains(j.propertyName()) ? FromTable.NO
                                : FromTable.BUT_AN_ASSOCIATIONS);
'''),
('''                    java.util.Objects.requireNonNull(line.chain()), null, null, mainTable, md, held(routes));
            case PropertyMapping.LocalProperty lp''','''                    java.util.Objects.requireNonNull(line.chain()), null, null, mainTable, md, FromTable.YES);
            case PropertyMapping.LocalProperty lp'''),
('''                        subLine(sub, line.subs().get(i), inner.name(), held(block, i), "Embedded", "; distinct"
                                + " same-named class-typed joins across embedded levels are a roadmap feature.", p);
                        structural(sub, line.subs().get(i), inner.name(), block, i, p, routes);
''','''                        subLine(sub, line.subs().get(i), inner.name(), block, i, "Embedded", "; distinct"
                                + " same-named class-typed joins across embedded levels are a roadmap feature.", p,
                                routes);
'''),
('''                        subLine(sub, line.subs().get(i), referenced.className(), held(splice, i), "Inline-embedded",
                                ".", p);
                        structural(sub, line.subs().get(i), referenced.className(), splice, i, p, routes);
''','''                        subLine(sub, line.subs().get(i), referenced.className(), splice, i, "Inline-embedded", ".",
                                p, routes);
'''),
('''    /** A line of an embedded block or of a spliced set, as the pipeline takes it: a navigation's slot is its
     *  property's name, so one the pipeline holds already for another class's property is a gap of lite's.
     *  {@code line}: what is resolved of it; {@code held}: what the property of {@code inner} it names holds. */
    private void subLine(PropertyMapping sub, ResolvedSet.Line line, String inner,
            @com.legend.base.Nullable Held held, String kind, String rest, @com.legend.base.Nullable Pipeline p) {
        if (p == null) {
            return;
        }
        if (sub instanceof PropertyMapping.Join j && p.aliasToTargetTable.containsKey(j.propertyName())
                && !line.unbound() && !inner.equals(p.navSlotOwner.get(j.propertyName()))) {
            throw new NotImplementedException(kind + " sub-PM '" + j.propertyName()
                    + "' collides with an existing pipeline slot of the same name" + rest + " Mapping="
                    + md.qualifiedName());
        }
        JoinChainEmission.recordNavSlotOwner(p, sub, inner, held);
    }
''','''    /** Line {@code at} of an embedded block or of a spliced set, whose lines map {@code inner}. A navigation's slot is
     *  its property's name, so one the pipeline holds already for another class's property is a gap of lite's.
     *  {@code line}: what is resolved of it. */
    private void subLine(PropertyMapping sub, ResolvedSet.Line line, String inner,
            @com.legend.base.Nullable Declared declared, int at, String kind, String rest,
            @com.legend.base.Nullable Pipeline p, ResolvedSet.Routed routes) {
        if (p != null) {
            if (sub instanceof PropertyMapping.Join j && p.aliasToTargetTable.containsKey(j.propertyName())
                    && !line.unbound() && !inner.equals(p.navSlotOwner.get(j.propertyName()))) {
                unwritten(sub, new NotImplementedException(kind + " sub-PM '" + j.propertyName()
                        + "' collides with an existing pipeline slot of the same name" + rest + " Mapping="
                        + md.qualifiedName()));
                return;
            }
            JoinChainEmission.recordNavSlotOwner(p, sub, inner, held(declared, at));
        }
        structural(sub, line, inner, declared, at, p, routes);
    }
'''),
('''                routes.properties().contains(oe.propertyName()) || !targetMapped ? FromTable.NO : held(routes));
''','''                routes.properties().contains(oe.propertyName()) || !targetMapped ? FromTable.NO : FromTable.YES);
'''),
('''            subLine(sub, line.subs().get(i), nr.name(), held(block, i), "Otherwise-embedded", ".", p);
            structural(sub, line.subs().get(i), nr.name(), block, i, p, routes);
''','''            subLine(sub, line.subs().get(i), nr.name(), block, i, "Otherwise-embedded", ".", p, routes);
'''),
])
