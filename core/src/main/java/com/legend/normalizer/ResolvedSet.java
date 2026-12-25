// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.compiler.ModelBuilder;
import com.legend.error.ModelException;
import com.legend.model.ClassMapping;
import com.legend.model.DatabaseDefinition;
import com.legend.model.FilterMapping;
import com.legend.model.FilterPointer;
import com.legend.model.JoinChainElement;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.PropertyMapping;
import com.legend.model.RelationalOperation;
import com.legend.protocol.TypeExpression;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A relational set with the names its lines read resolved: what each name names, found once and kept beside the
 * set's lines. The set's rules are held against it and the set's function is written from it. A name the model
 * lacks is kept as its refusal, raised where the walk of the set reaches it.
 */
final class ResolvedSet {

    /** One hop of a join chain: the join it names and the database the join is in. */
    record Hop(JoinChainElement written, String db, DatabaseDefinition.JoinDefinition join) {
    }

    /**
     * A join chain. {@code hops}: the chain's hops resolved, in order, each of them unless one could not be.
     * {@code refusal} says why the next one is not (a join its database lacks); it is null where every hop is
     * resolved, and where the chain has no database to look in (the set has no main table).
     */
    record Chain(List<JoinChainElement> written, List<Hop> hops, @Nullable ModelException refusal) {
    }

    /**
     * What is resolved of one line. {@code chain}: the chain the line itself carries (a join's, a join's terminal
     * column's, an Otherwise block's fallback's). {@code subs}: the same of the lines under it, one for each it
     * holds: a block's, a spliced set's, a mapping-local property's body. {@code decode}: the enumeration mapping
     * an enumerated line is read through, or why it has none; null for any other line, and for a reference by the
     * property's type under a class the model lacks. {@code splice}: the set an Inline line splices.
     */
    record Line(@Nullable Chain chain, List<Line> subs, MappingNormalizer.@Nullable EnumDecode decode,
            @Nullable Splice splice) {
        /** A line that carries no chain and holds no line: a column's, an expression's. */
        static final Line PLAIN = new Line(null, List.of(), null, null);

        /** This line holding {@code read} of the lines it holds. */
        Line reading(List<Line> read) {
            return new Line(chain, read, decode, splice);
        }
    }

    /**
     * The set an Inline line splices. {@code own}: the first of the mapping's own relational sets of the id, whose
     * lines' chains are written with the line's set's. {@code read}: the one relational set of the id across the
     * mapping and those it includes, whose lines the instance is read through; null where there is none, or
     * several. {@code declared}: what the class of {@code read}, else of {@code own}, declares of its lines; null
     * where there is neither, or the model has no such class. {@code refusal}: why the line is refused: no set of
     * the id, several, or one of a class the property does not hold; a splice that returns to itself is the
     * walk's to refuse.
     */
    record Splice(ClassMapping.@Nullable Relational own, ClassMapping.@Nullable Relational read,
            @Nullable Declared declared, @Nullable String refusal) {
    }

    /** A direct {@code ~filter}: the database it is looked up in, and the filter, null where the database lacks
     *  it. */
    record Direct(String db, DatabaseDefinition.@Nullable FilterDefinition filter) {
    }

    private final ClassMapping.Relational set;
    private final LegacyMappingDefinition.@Nullable TableReference main;
    private final List<Line> lines;
    private final @Nullable Declared declared;
    private final List<Chain> inLines;
    private final List<Chain> inKeys;
    private final @Nullable Direct direct;
    private final List<Chain> inFilter;
    private final @Nullable Chain throughFilter;
    private final @Nullable Direct joined;
    private final boolean innerMainMissing;

    private ResolvedSet(ClassMapping.Relational set, LegacyMappingDefinition.@Nullable TableReference main,
            List<Line> lines, @Nullable Declared declared, List<Chain> inLines, List<Chain> inKeys,
            @Nullable Direct direct, List<Chain> inFilter, @Nullable Chain throughFilter, @Nullable Direct joined,
            boolean innerMainMissing) {
        this.set = set;
        this.main = main;
        this.lines = lines;
        this.declared = declared;
        this.inLines = inLines;
        this.inKeys = inKeys;
        this.direct = direct;
        this.inFilter = inFilter;
        this.throughFilter = throughFilter;
        this.joined = joined;
        this.innerMainMissing = innerMainMissing;
    }

    ClassMapping.Relational set() {
        return set;
    }

    /** The set's main table: the one it writes, else the one its lines' columns name, else null. */
    LegacyMappingDefinition.@Nullable TableReference main() {
        return main;
    }

    /** What is resolved of the set's lines, one for each of {@link #set}'s, in order. */
    List<Line> lines() {
        return lines;
    }

    /** What the set's class declares of each of {@link #set}'s lines; null where the model has no such class. */
    @Nullable Declared declared() {
        return declared;
    }

    /**
     * Whether this set reads, but for its filter, as {@code parent}, the set it extends: the two hold the same
     * lines, resolved alike, over one table and under one grouping, and their classes declare the lines'
     * properties alike. A rule of the walk reads nothing else of a set, so one held of {@code parent} holds of
     * this set.
     */
    boolean readsAs(ResolvedSet parent) {
        return lines == parent.lines && inLines == parent.inLines
                && java.util.Objects.equals(main, parent.main)
                && set.groupBy().equals(parent.set.groupBy())
                && declared != null && parent.declared != null && declared.alike(parent.declared);
    }

    /** The join navigations inside the lines' expressions, in the order the lines hold them. */
    List<Chain> inLines() {
        return inLines;
    }

    /** The join navigations inside the {@code ~groupBy} keys. */
    List<Chain> inKeys() {
        return inKeys;
    }

    /** The set's direct {@code ~filter}; null where it has none, or no database to look in. */
    @Nullable Direct direct() {
        return direct;
    }

    /** The join navigations inside the direct filter's condition. */
    List<Chain> inFilter() {
        return inFilter;
    }

    /** The chain of a {@code ~filter} through joins. */
    @Nullable Chain throughFilter() {
        return throughFilter;
    }

    /** The filter a {@code ~filter} through joins names; null where the set has none, or it names no database to
     *  look in (the chain has none and the set no main table). */
    @Nullable Direct joined() {
        return joined;
    }

    /** Whether the set's filter is an {@code (INNER)} one and its main table is no table and no view of its
     *  database. */
    boolean innerMainMissing() {
        return innerMainMissing;
    }

    /** This set over {@code same}: the same lines, the set as another step holds it (its main table written). */
    ResolvedSet over(ClassMapping.Relational same) {
        if (same == set) {
            return this;
        }
        if (same.propertyMappings() != set.propertyMappings()) {
            throw new IllegalStateException("set '" + ResolvedMapping.idOf(same) + "' of " + same.className()
                    + " is not the set that was resolved");
        }
        return new ResolvedSet(same, same.mainTable(), lines, declared, inLines, inKeys, direct, inFilter,
                throughFilter, joined, innerMainMissing);
    }

    /** This set reading the lines {@code pms} of its own, and no other; {@code read}: what is resolved of each;
     *  {@code readDeclared}: what the set's class declares of them. */
    ResolvedSet reading(List<PropertyMapping> pms, List<Line> read, @Nullable Declared readDeclared) {
        return new ResolvedSet(new ClassMapping.Relational(set.className(), set.setId(), set.extendsSetId(),
                set.root(), set.mainTable(), set.filter(), set.distinct(), set.groupBy(), set.primaryKey(), pms,
                set.propertyTargetSets(), set.aggregation()), main, read, readDeclared, inLines, inKeys, direct,
                inFilter, throughFilter, joined, innerMainMissing);
    }

    /** {@code set} of {@code md} resolved, its main table {@code main}. {@code parent}: the set it extends, as it
     *  was resolved, where that is known: a set that writes no line of its own holds its parent's lines, and where
     *  it looks in its parent's database and its class declares their properties as its parent's does, they
     *  resolve as its parent's did. */
    static ResolvedSet of(ClassMapping.Relational set, LegacyMappingDefinition.@Nullable TableReference main,
            ResolvedMapping md, ModelBuilder model, @Nullable ResolvedSet parent) {
        String mainDb = main == null ? null : main.database();
        Resolver resolver = new Resolver(mainDb, md, model);
        Declared own = md.declared(set, model);
        if (parent != null && sameLines(set.propertyMappings(), parent.set.propertyMappings())
                && java.util.Objects.equals(mainDb, parent.main == null ? null : parent.main.database())
                && (own == null ? parent.declared == null : parent.declared != null && own.alike(parent.declared))) {
            return resolver.resolve(set, main, parent.lines, own, parent.inLines);
        }
        List<Chain> inLines = new ArrayList<>(0);
        return resolver.resolve(set, main, resolver.lines(set.propertyMappings(), own, new HashSet<>(), inLines),
                own, inLines);
    }

    /** Whether {@code lines} are {@code others}, line for line the same objects. */
    static boolean sameLines(List<PropertyMapping> lines, List<PropertyMapping> others) {
        if (lines.size() != others.size()) {
            return false;
        }
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i) != others.get(i)) {
                return false;
            }
        }
        return true;
    }

    /** One chain of {@code md}, resolved: each hop's join in the hop's database (its own, else the chain's, else
     *  the set's main table's). {@code property}: the property the chain is a line of, for the refusal's words. */
    static Chain chain(List<JoinChainElement> hops, @Nullable String chainDb, @Nullable String property,
            @Nullable String mainDb, ModelBuilder model, @Nullable ResolvedMapping md) {
        List<Hop> found = new ArrayList<>(hops.size());
        for (JoinChainElement hop : hops) {
            String db = hop.databaseName() != null ? hop.databaseName() : chainDb != null ? chainDb : mainDb;
            if (db == null) {
                return new Chain(hops, found, null);    // a gap the pipeline meets first
            }
            // the view lift's chain (no mapping) names its store: the view's record refuses a join the view
            // itself navigates, so what is refused here is one inside a database filter's condition
            Optional<DatabaseDefinition.JoinDefinition> join = model.findJoin(db, hop.joinName());
            if (join.isEmpty()) {
                return new Chain(hops, found, MappingReferences.refused("Join '" + hop.joinName()
                        + "' not found in db '" + db + "'; PM='" + property + "', " + ViewRelation.owner(md, db)));
            }
            found.add(new Hop(hop, db, join.get()));
        }
        return new Chain(hops, found, null);
    }

    /** The resolution of one set. */
    private static final class Resolver {
        private final @Nullable String mainDb;
        private final ResolvedMapping md;
        private final ModelBuilder model;
        /** The navigations of the expression in hand. */
        private final List<JoinChainEmission.JoinNavSpec> specs = new ArrayList<>();

        Resolver(@Nullable String mainDb, ResolvedMapping md, ModelBuilder model) {
            this.mainDb = mainDb;
            this.md = md;
            this.model = model;
        }

        ResolvedSet resolve(ClassMapping.Relational set, LegacyMappingDefinition.@Nullable TableReference main,
                List<Line> lines, @Nullable Declared declared, List<Chain> inLines) {
            List<Chain> inKeys = set.groupBy().isEmpty() ? List.of() : new ArrayList<>();
            for (RelationalOperation key : set.groupBy()) {
                navigations(key, inKeys);
            }
            Direct direct = null;
            List<Chain> inFilter = List.of();
            Chain throughFilter = null;
            Direct joined = null;
            boolean innerMainMissing = false;
            if (set.filter() instanceof FilterMapping.Direct d) {
                String db = switch (d.filter()) {
                    case FilterPointer.Cross c -> c.db();
                    case FilterPointer.Local l -> mainDb;
                };
                if (db != null) {
                    Optional<DatabaseDefinition.FilterDefinition> filter = model.findFilter(db, d.filter().name());
                    direct = new Direct(db, filter.isPresent() ? filter.get() : null);
                    if (filter.isPresent()) {
                        inFilter = new ArrayList<>();
                        navigations(filter.get().condition(), inFilter);
                    }
                }
            } else if (set.filter() instanceof FilterMapping.JoinMediated jm) {
                throughFilter = chain(jm.joins(), jm.sourceDb(), null);
                String db = switch (jm.filter()) {
                    case FilterPointer.Cross c -> c.db();
                    case FilterPointer.Local l -> jm.sourceDb();
                };
                if (db != null) {
                    Optional<DatabaseDefinition.FilterDefinition> filter = model.findFilter(db, jm.filter().name());
                    joined = new Direct(db, filter.isPresent() ? filter.get() : null);
                }
                innerMainMissing = jm.inner() && main != null
                        && model.findView(main.database(), main.table()).isEmpty()
                        && model.knowledge().table(main.database(), main.table()).isEmpty();
            }
            return new ResolvedSet(set, main, lines, declared, inLines, inKeys, direct, inFilter, throughFilter,
                    joined, innerMainMissing);
        }

        private Chain chain(List<JoinChainElement> hops, @Nullable String chainDb, @Nullable String property) {
            return ResolvedSet.chain(hops, chainDb, property, mainDb, model, md);
        }

        private void navigations(RelationalOperation op, List<Chain> into) {
            JoinChainEmission.collectJoinNavigations(op, specs);
            for (JoinChainEmission.JoinNavSpec spec : specs) {
                into.add(chain(spec.chain(), spec.chainDb(), null));
            }
            specs.clear();
        }

        /** What is resolved of each of {@code pms}, in order; the navigations inside them gathered into
         *  {@code inLines} as they are met. {@code declared}: what their class declares of them, null where the
         *  model has no such class. */
        List<Line> lines(List<PropertyMapping> pms, @Nullable Declared declared, Set<String> splicing,
                List<Chain> inLines) {
            List<Line> out = null;
            for (int i = 0; i < pms.size(); i++) {
                Line line = line(pms.get(i), declared, i, splicing, inLines);
                if (out == null && line != Line.PLAIN) {
                    out = new ArrayList<>(pms.size());
                    for (int before = 0; before < i; before++) {
                        out.add(Line.PLAIN);
                    }
                }
                if (out != null) {
                    out.add(line);
                }
            }
            return out != null ? out : java.util.Collections.nCopies(pms.size(), Line.PLAIN);
        }

        private Line line(PropertyMapping pm, @Nullable Declared declared, int at, Set<String> splicing,
                List<Chain> inLines) {
            return switch (pm) {
                case PropertyMapping.Column c -> Line.PLAIN;
                case PropertyMapping.EnumeratedColumn c ->
                        new Line(null, List.of(), decode(c.propertyName(), c.enumMappingId(), declared, at), null);
                case PropertyMapping.Expression e -> {
                    navigations(e.expression(), inLines);
                    yield Line.PLAIN;
                }
                case PropertyMapping.EnumeratedExpression e -> {
                    navigations(e.expression(), inLines);
                    yield new Line(null, List.of(), decode(e.propertyName(), e.enumMappingId(), declared, at),
                            null);
                }
                case PropertyMapping.Join j ->
                        new Line(chain(j.joins(), j.database(), j.propertyName()), List.of(), null, null);
                case PropertyMapping.JoinTerminalColumn jtc -> {
                    Chain own = chain(jtc.joins(), jtc.database(), null);
                    navigations(jtc.terminalColumn(), inLines);
                    yield new Line(own, List.of(), jtc.enumMapped()
                            ? decode(jtc.propertyName(), jtc.enumMappingId(), declared, at) : null, null);
                }
                case PropertyMapping.LocalProperty lp -> new Line(null, List.of(line(lp.body(),
                        declared == null ? null : declared.block(at), 0, splicing, inLines)), null, null);
                case PropertyMapping.Embedded emb -> new Line(null, lines(emb.propertyMappings(),
                        declared == null ? null : declared.block(at), splicing, inLines), null, null);
                case PropertyMapping.OtherwiseEmbedded oe -> new Line(
                        oe.fallback() instanceof PropertyMapping.Join fallback
                                ? chain(fallback.joins(), fallback.database(), oe.propertyName()) : null,
                        lines(oe.embedded(), declared == null ? null : declared.block(at), splicing, inLines),
                        null, null);
                case PropertyMapping.InlineEmbedded ie -> inline(ie, declared, at, splicing, inLines);
            };
        }

        /** The enumeration mapping an enumerated line of {@code property} is read through: the one of the id, or
         *  for a reference that writes none the one of the property's declared enumeration, which a class the
         *  model lacks has none of. */
        private MappingNormalizer.@Nullable EnumDecode decode(String property, @Nullable String mappingId,
                @Nullable Declared declared, int at) {
            if (mappingId == null && declared == null) {
                return null;
            }
            return MappingNormalizer.enumDecode(property, mappingId, md, declared == null ? null : declared.type(at),
                    model);
        }

        /** An Inline line: the set it splices, exactly one across the include closure (legend-engine asserts it,
         *  "Found too many or not enough matches"), of the declared class or a subclass. */
        private Line inline(PropertyMapping.InlineEmbedded ie, @Nullable Declared declared, int at,
                Set<String> splicing, List<Chain> inLines) {
            ClassMapping.Relational own = ownRelational(ie.setId());
            List<ClassMapping.Relational> matches = new ArrayList<>(1);
            for (LegacyMappingDefinition m : md.closure()) {
                for (ClassMapping cm : m.classMappings()) {
                    if (cm instanceof ClassMapping.Relational r
                            && java.util.Objects.equals(ResolvedMapping.idOf(r), ie.setId())) {
                        matches.add(r);
                    }
                }
            }
            ClassMapping.Relational read = matches.size() == 1 ? matches.get(0) : null;
            String refusal = null;
            if (matches.isEmpty()) {
                refusal = MappingReferences.inlineUnknownSet(ie.propertyName(), ie.setId(), md.qualifiedName());
            } else if (read == null) {
                refusal = MappingReferences.inlineAmbiguousSet(ie.propertyName(), ie.setId(), matches.size(),
                        matches.stream().map(ClassMapping::className).distinct().toList(), md.qualifiedName());
            } else if (declared != null && declared.type(at) instanceof TypeExpression.NameRef dn
                    && !model.knowledge().isSubtype(read.className(), dn.name())) {
                refusal = MappingReferences.inlineNotSubtype(ie.propertyName(), ie.setId(), read.className(),
                        dn.name(), md.qualifiedName());
            }
            ClassMapping.Relational of = read != null ? read : own;
            Declared splice = of == null ? null : md.declared(of, model);
            // a splice that returns to itself holds no lines: the walk refuses it before it reads them. An
            // included mapping's set is read off the row with no chain of its own written: its lines are
            // resolved for the lines they hold, their navigations kept nowhere
            List<Line> subs = List.of();
            if (of != null && splicing.add(ie.setId())) {
                subs = lines(of.propertyMappings(), splice, splicing, own != null ? inLines : new ArrayList<>());
                splicing.remove(ie.setId());
            }
            return new Line(null, subs, null, new Splice(own, read, splice, refusal));
        }

        /** The first of this mapping's own Relational sets with id {@code setId}. */
        private ClassMapping.@Nullable Relational ownRelational(String setId) {
            for (ClassMapping cm : md.classMappings()) {
                if (cm instanceof ClassMapping.Relational r && java.util.Objects.equals(ResolvedMapping.idOf(r), setId)) {
                    return r;
                }
            }
            return null;
        }
    }
}
