import sys
R='/home/user/legend-lite/core/src/main/java/com/legend/normalizer/'
def edit(f, pairs):
    p=R+f; s=open(p).read()
    for i,(old,new) in enumerate(pairs):
        if s.count(old)!=1: sys.exit(f"{f} #{i}: {s.count(old)} matches: {old[:110]!r}")
        s=s.replace(old,new)
    open(p,'w').write(s)

edit('ResolvedSet.java', [
('''    record Chain(List<JoinChainElement> written, List<Hop> hops, @Nullable ModelException refusal) {
    }
''','''    record Chain(List<JoinChainElement> written, List<Hop> hops, @Nullable ModelException refusal) {

        /** Hop {@code at}, or the refusal of one that could not be resolved. */
        Hop hop(int at) {
            if (at < hops.size()) {
                return hops.get(at);
            }
            throw java.util.Objects.requireNonNull(refusal, "a chain with a database to look in");
        }

        /** Whether this chain and {@code other} reach their last hop by the same joins. */
        boolean meets(Chain other) {
            int last = written.size() - 1;
            if (last != other.written.size() - 1) {
                return false;
            }
            for (int i = 0; i < last; i++) {
                if (i >= hops.size() || i >= other.hops.size()
                        || !hops.get(i).written().joinName().equals(other.hops.get(i).written().joinName())
                        || !hops.get(i).db().equals(other.hops.get(i).db())) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * The set a join line names ({@code prop[setId]}). {@code landing}: that set's class, where no set of the
     * property's own class has a table and the set's class is below it: the navigation is of its rows, unless the
     * property has several routes.
     */
    record Pin(String setId, @Nullable String landing) {
    }
'''),
('''     * What is resolved of one line. {@code chain}: the chain the line itself carries (a join's, a join's terminal
     * column's, an Otherwise block's fallback's). {@code subs}: the same of the lines under it, one for each it
     * holds''','''     * What is resolved of one line. {@code chain}: the chain the line itself carries (a join's, a join's terminal
     * column's, an Otherwise block's fallback's). {@code pin}: the set that chain goes to, where the line names one.
     * {@code subs}: the same of the lines under it, one for each it holds'''),
('''    record Line(@Nullable Chain chain, List<Line> subs, MappingNormalizer.@Nullable EnumDecode decode,
            @Nullable Splice splice, boolean unread, DatabaseDefinition.@Nullable RelationColumn @Nullable [] stored,
            @Nullable Found<BoundDocument.Shape> document) {
        /** A line that carries no chain and holds no line: a column's, an expression's. */
        static final Line PLAIN = new Line(null, List.of(), null, null, false, null, null);
''','''    record Line(@Nullable Chain chain, @Nullable Pin pin, List<Line> subs,
            MappingNormalizer.@Nullable EnumDecode decode, @Nullable Splice splice, boolean unread,
            DatabaseDefinition.@Nullable RelationColumn @Nullable [] stored,
            @Nullable Found<BoundDocument.Shape> document) {
        /** A line that carries no chain and holds no line: a column's, an expression's. */
        static final Line PLAIN = new Line(null, null, List.of(), null, null, false, null, null);
'''),
('''                @Nullable Splice splice) {
            this(chain, subs, decode, splice, false, null, null);
        }
''','''                @Nullable Splice splice) {
            this(chain, null, subs, decode, splice, false, null, null);
        }
'''),
('''            return new Line(chain, read, decode, splice, unread, stored, document);
''','''            return new Line(chain, pin, read, decode, splice, unread, stored, document);
'''),
('''            return new Line(chain, subs, decode, splice, unread, stored, document);
''','''            return new Line(chain, pin, subs, decode, splice, unread, stored, document);
'''),
('''    /**
     * The routed joins ({@code prop[setId]}) of a run of a set's lines, gathered down its blocks and the sets its
     * Inline lines splice from the mapping's own, each line under the class that holds it. {@code byProperty}: a
     * routed property's lines, in order; the fallback of an Otherwise block is one. {@code unnamed}: the lines of
     * a routed property, under the class it is routed under, that name no set. {@code targets}: the class a
     * routed property holds, where the model has it. {@code gap}: why the routes are a gap of lite's (a property
     * routed under two classes; routes are keyed by property name), the routes as far as they were gathered.
     * {@code refusal}: an Inline splice that returns to itself. {@code top}: the class the set's own lines were
     * gathered under; {@code under}: the classes the lines below them were.
     */
    record Routed(Map<String, List<PropertyMapping.Join>> byProperty,
            Map<String, List<PropertyMapping.Join>> unnamed, Map<String, String> targets, @Nullable String gap,
            @Nullable String refusal, String top, Set<String> under) {
        /** Of lines that route nothing. */
        static final Routed NONE = new Routed(Map.of(), Map.of(), Map.of(), null, null, "", Set.of());
''','''    /**
     * What the routed joins ({@code prop[setId]}) of the lines a set writes say of its chains: they are gathered down
     * its blocks and the sets its Inline lines splice from the mapping's own, each line under the class that holds
     * it. {@code properties}: the routed ones; the fallback of an Otherwise block routes its property. {@code gap}:
     * why the routes are a gap of lite's (a property routed under two classes; routes are keyed by property name),
     * the properties as far as they were gathered. {@code refusal}: an Inline splice that returns to itself.
     * {@code top}: the class the set's own lines were gathered under; {@code under}: the classes the lines below
     * them were.
     */
    record Routed(Set<String> properties, @Nullable String gap, @Nullable String refusal, String top,
            Set<String> under) {
        /** Of lines that route nothing. */
        static final Routed NONE = new Routed(Set.of(), null, null, "", Set.of());
'''),
('''    private final Routed routed;
    private final Routed routedRead;
    private final boolean anyUnread;
''','''    private final Routed routed;
    private final Routes routes;
    private final boolean anyUnread;
'''),
('''            boolean innerMainMissing, Routed routed, Routed routedRead, boolean anyUnread,
            @Nullable ModelException lacks, DatabaseDefinition.@Nullable RelationColumn[] stored) {
''','''            boolean innerMainMissing, Routed routed, Routes routes, boolean anyUnread,
            @Nullable ModelException lacks, DatabaseDefinition.@Nullable RelationColumn[] stored) {
'''),
('''        this.routed = routed;
        this.routedRead = routedRead;
''','''        this.routed = routed;
        this.routes = routes;
'''),
('''    /** The routed joins of the lines the set reads. */
    Routed routedRead() {
        return routedRead;
    }
''','''    /** Where the routed properties go, of the lines the set reads. */
    Routes routes() {
        return routes;
    }
'''),
('''        return new ResolvedSet(same, same.mainTable(), lines, declared, inLines, inKeys, direct, inFilter,
                throughFilter, joined, innerMainMissing, routed, routedRead, anyUnread, lacks, stored);
''','''        return new ResolvedSet(same, same.mainTable(), lines, declared, inLines, inKeys, direct, inFilter,
                throughFilter, joined, innerMainMissing, routed, routes, anyUnread, lacks, stored);
'''),
('''        return new ResolvedSet(reads, main, read.lines(), read.declared(), inLines, inKeys, direct, inFilter,
                throughFilter, joined, innerMainMissing, routed, routedRead, false, lacks,
''','''        return new ResolvedSet(reads, main, read.lines(), read.declared(), inLines, inKeys, direct, inFilter,
                throughFilter, joined, innerMainMissing, routed, routes, false, lacks,
'''),
('''                && parent.routed.of(set.className()) && parent.routedRead.of(set.className())
                && parent.lacks == null) {
            return resolver.resolve(set, main, parent.lines, own, parent.inLines, parent.routed, parent.routedRead,
                    parent.anyUnread, null, null, parent.stored, through);
        }
        List<Chain> inLines = new ArrayList<>(0);
        Gathered routes = new Gathered(md.qualifiedName());
''','''                && parent.routed.of(set.className()) && parent.lacks == null) {
            return resolver.resolve(set, main, parent.lines, own, parent.inLines, parent.routed, parent.routes,
                    parent.anyUnread, null, null, parent.stored, through);
        }
        List<Chain> inLines = new ArrayList<>(0);
        Gathered read = new Gathered(md.qualifiedName());
'''),
('''        List<Line> lines = resolver.lines(set.propertyMappings(), routes,
                new In(own, set.className(), false, new java.util.LinkedHashSet<>(), inLines, relation, stored));
        Routed read = routes.routed(set.className());
        Gathered written = routes.apart;
        return resolver.resolve(set, main, lines, own, inLines,
                written == null ? read : written.routed(set.className()), read, written != null, relation,
                routes.missing, stored, through);
''','''        List<Line> lines = resolver.lines(set.propertyMappings(), read,
                new In(own, set.className(), false, new java.util.LinkedHashSet<>(), inLines, relation, stored));
        Gathered written = read.apart;
        return resolver.resolve(set, main, lines, own, inLines,
                (written == null ? read : written).routed(set.className()), read.routes(md, model),
                written != null, relation, read.missing, stored, through);
'''),
('''        private final String mapping;
        private final Map<String, List<PropertyMapping.Join>> byProperty = new java.util.LinkedHashMap<>();
        /** The class a routed property is routed under: one for each, the first. */
        private final Map<String, String> owners = new java.util.HashMap<>();
        private final Map<String, String> targets = new java.util.HashMap<>();
        /** The lines that name no set, and the class each is a line of. */
        private final List<PropertyMapping.Join> unnamed = new ArrayList<>();
        private final List<String> unnamedUnder = new ArrayList<>();
        private final Set<String> under = new HashSet<>();
''','''        private final String mapping;
        /** A routed property's lines, in order. */
        private final Map<String, List<Routes.Way>> byProperty = new java.util.LinkedHashMap<>();
        /** The class a routed property is routed under: one for each, the first. */
        private final Map<String, String> owners = new java.util.HashMap<>();
        /** The class a routed property holds, where the model has it. */
        private final Map<String, String> targets = new java.util.HashMap<>();
        private final List<Unnamed> unnamed = new ArrayList<>();
        private final Set<String> under = new HashSet<>();
'''),
('''                copy.unnamed.addAll(unnamed);
                copy.unnamedUnder.addAll(unnamedUnder);
                copy.under.addAll(under);
''','''                copy.unnamed.addAll(unnamed);
                copy.under.addAll(under);
'''),
('''        /** A routed line of the class {@code owner}, of a property that holds {@code target}. */
        void routed(PropertyMapping.Join line, String owner, @Nullable String target, boolean read) {
            if (apart != null) {
                apart.routed(line, owner, target, true);
            }
            if (!read || ended()) {
                return;
            }
            String property = line.propertyName();
            byProperty.computeIfAbsent(property, k -> new ArrayList<>(2)).add(line);
''','''        /** A routed line of the class {@code owner}, of a property that holds {@code target}. */
        void routed(String property, Routes.Way line, String owner, @Nullable String target, boolean read) {
            if (apart != null) {
                apart.routed(property, line, owner, target, true);
            }
            if (!read || ended()) {
                return;
            }
            byProperty.computeIfAbsent(property, k -> new ArrayList<>(2)).add(line);
'''),
('''        /** A line of the class {@code owner} that names no set. */
        void unnamed(PropertyMapping.Join line, String owner) {
            if (apart != null) {
                apart.unnamed(line, owner);
            }
            if (!ended()) {
                unnamed.add(line);
                unnamedUnder.add(owner);
            }
        }
''','''        void unnamed(Unnamed line) {
            if (apart != null) {
                apart.unnamed(line);
            }
            if (!ended()) {
                unnamed.add(line);
            }
        }
'''),
('''        /** What was gathered, of a set of the class {@code top}. */
        Routed routed(String top) {
            if (byProperty.isEmpty() && !ended()) {
                return Routed.NONE;
            }
            Map<String, List<PropertyMapping.Join>> without = new java.util.HashMap<>();
            for (int i = 0; i < unnamed.size(); i++) {
                PropertyMapping.Join line = unnamed.get(i);
                if (unnamedUnder.get(i).equals(owners.get(line.propertyName()))) {
                    without.computeIfAbsent(line.propertyName(), k -> new ArrayList<>(1)).add(line);
                }
            }
            return new Routed(byProperty, without, targets, gap, refusal, top, under);
        }
    }
''','''        /** What was gathered, of a set of the class {@code top}. */
        Routed routed(String top) {
            return byProperty.isEmpty() && !ended() ? Routed.NONE
                    : new Routed(byProperty.keySet(), gap, refusal, top, under);
        }

        /** Where the gathered lines go: a line that names no set beside the lines of its property that name one,
         *  under the class it is routed under. */
        Routes routes(ResolvedMapping md, ModelBuilder model) {
            if (ended()) {
                return new Routes(Map.of(), Map.of(), gap, refusal);
            }
            if (byProperty.isEmpty()) {
                return Routes.NONE;
            }
            Map<String, List<Chain>> without = new java.util.HashMap<>();
            for (Unnamed line : unnamed) {
                if (line.owner().equals(owners.get(line.property()))) {
                    without.computeIfAbsent(line.property(), k -> new ArrayList<>(1)).add(line.chain());
                }
            }
            return Routes.of(byProperty, without, targets, md, model);
        }

        /** A line of {@code property}, of the class {@code owner}, that names no set. */
        record Unnamed(String property, Chain chain, String owner) {
        }
    }
'''),
('''                    yield new Line(null, List.of(line(lp.body(), List.of(), 0, routes,
                            in.holding(declared == null ? null : declared.block(at), in.owner(), stored))), null,
                            null, false, stored, null);
''','''                    yield new Line(null, null, List.of(line(lp.body(), List.of(), 0, routes,
                            in.holding(declared == null ? null : declared.block(at), in.owner(), stored))), null,
                            null, false, stored, null);
'''),
('''                case PropertyMapping.Embedded emb -> block(null, emb.propertyMappings(), at, routes, in);
                case PropertyMapping.OtherwiseEmbedded oe -> {
                    Chain fallback = null;
                    if (oe.fallback() instanceof PropertyMapping.Join fj) {
                        fallback = chain(fj.joins(), fj.database(), oe.propertyName());
                        // the fallback is a route of the block's property, to the set it or the block names
                        if (in.owner() != null) {
                            routes.routed(new PropertyMapping.Join(oe.propertyName(), fj.database(), fj.joins(),
                                    fj.targetSetId() != null ? fj.targetSetId() : oe.fallbackSetId()), in.owner(),
                                    UnionSynthesis.classOf(declared, at, model), true);
                        }
                    }
                    yield block(fallback, oe.embedded(), at, routes, in);
                }
''','''                case PropertyMapping.Embedded emb -> block(null, null, emb.propertyMappings(), at, routes, in);
                case PropertyMapping.OtherwiseEmbedded oe -> {
                    Chain fallback = null;
                    Pin pin = null;
                    if (oe.fallback() instanceof PropertyMapping.Join fj) {
                        fallback = chain(fj.joins(), fj.database(), oe.propertyName());
                        // the fallback is a route of the block's property, to the set it or the block names
                        pin = pin(fj.targetSetId() != null ? fj.targetSetId() : oe.fallbackSetId(), declared, at);
                        if (in.owner() != null) {
                            routes.routed(oe.propertyName(), new Routes.Way(pin.setId(), fallback), in.owner(),
                                    UnionSynthesis.classOf(declared, at, model), true);
                        }
                    }
                    yield block(fallback, pin, oe.embedded(), at, routes, in);
                }
'''),
('''            if (j.targetSetId() == null) {
                if (in.owner() != null) {
                    routes.unnamed(j, in.owner());
                }
                return new Line(chain, List.of(), null, null);
            }
''','''            if (j.targetSetId() == null) {
                if (in.owner() != null) {
                    routes.unnamed(new Gathered.Unnamed(j.propertyName(), chain, in.owner()));
                }
                return new Line(chain, List.of(), null, null);
            }
'''),
('''            if (in.owner() != null) {
                routes.routed(j, in.owner(), target, !unread);
            }
            return new Line(chain, List.of(), null, null, unread, null, null);
        }
''','''            if (in.owner() != null) {
                routes.routed(j.propertyName(), new Routes.Way(j.targetSetId(), chain), in.owner(), target, !unread);
            }
            return new Line(chain, pin(j.targetSetId(), in.declared(), at), List.of(), null, null, unread, null,
                    null);
        }

        /** The set {@code setId} that line {@code at} names. {@code declared}: what the class of the line declares. */
        private Pin pin(String setId, @Nullable Declared declared, int at) {
            ClassMapping named = md.set(setId);
            TypeExpression type = declared == null ? null : declared.type(at);
            if (named == null || type == null || named.className().equals(TypeExpression.rawClassName(type))) {
                return new Pin(setId, null);
            }
            String target = JoinChainEmission.classTypedTarget(type, model);
            return new Pin(setId, target != null && model.knowledge().isSubtype(named.className(), target)
                    && md.mainOf(target) == null ? named.className() : null);
        }
'''),
('''         *  block's property holds, where the model has it. {@code chain}: the chain the block's line carries. */
        private Line block(@Nullable Chain chain, List<PropertyMapping> inside, int at, Gathered routes, In in) {
''','''         *  block's property holds, where the model has it. {@code chain}: the chain the block's line carries, and
         *  {@code pin} the set it goes to. */
        private Line block(@Nullable Chain chain, @Nullable Pin pin, List<PropertyMapping> inside, int at,
                Gathered routes, In in) {
'''),
('''            return new Line(chain, lines(inside, routes, in.holding(block, owner, stored)), null, null, false,
                    stored, null);
''','''            return new Line(chain, pin, lines(inside, routes, in.holding(block, owner, stored)), null, null, false,
                    stored, null);
'''),
('''            return new Line(null, subs, null, new Splice(own, read, splice, refusal), false, stored, null);
''','''            return new Line(null, null, subs, null, new Splice(own, read, splice, refusal), false, stored, null);
'''),
('''                List<Line> lines, @Nullable Declared declared, List<Chain> inLines, Routed routed, Routed routedRead,
                boolean anyUnread, @Nullable Relation relation, @Nullable ModelException missing,
''','''                List<Line> lines, @Nullable Declared declared, List<Chain> inLines, Routed routed, Routes routes,
                boolean anyUnread, @Nullable Relation relation, @Nullable ModelException missing,
'''),
('''                    joined, innerMainMissing, routed, routedRead, anyUnread, columns, stored);
''','''                    joined, innerMainMissing, routed, routes, anyUnread, columns, stored);
'''),
])
