// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.compiler.ModelBuilder;
import com.legend.error.CompileKind;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.error.NotImplementedException;
import com.legend.model.AssociationDefinition;
import com.legend.model.AssociationMapping;
import com.legend.model.AssociationPropertyMapping;
import com.legend.model.ClassDefinition;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.legend.normalizer.MappingReferences.*;

/**
 * One relational set, walked once: every name its lines read is resolved, every line decided, and what the model
 * refuses is refused. With a pipeline the set's function is built as the walk goes; with none the walk only decides.
 */
final class SetWalk {
    /** The set as the walk reads it: with a ledger, without the filter an (INNER) source has taken. */
    private ClassMapping.Relational rcm;
    private final LegacyMappingDefinition.@com.legend.base.Nullable TableReference main;
    private final ResolvedMapping md;
    private final ModelBuilder model;
    private final Set<String> mapped;
    /** The set's main relation as the pipeline names it (canonical), and its database. */
    private final @com.legend.base.Nullable String mainTable;
    private final @com.legend.base.Nullable String mainDb;
    /** The properties a routed join reaches: their chains land where the routes say (per arm, or from the
     *  navigation's route list), in the pipeline alone. */
    private Set<String> routedProps = Set.of();

    /** The closure's association lines through joins ({@link MappingReferences#associationLines}). */
    private final Set<AssociationLine> associationLines;

    /** What the mapping's expansion records into; none while the walk only decides. */
    private final @com.legend.base.Nullable MappingLedger ledger;
    /** With a ledger, a source the pipeline starts from that is no table: a view's frame. */
    private final com.legend.model.@com.legend.base.Nullable SetNode sourceOverride;
    /** The pipeline the walk writes the set's function into, with a ledger. */
    private @com.legend.base.Nullable Pipeline p;

    /** A walk that only decides. */
    SetWalk(ClassMapping.Relational rcm,
            LegacyMappingDefinition.@com.legend.base.Nullable TableReference main, ResolvedMapping md,
            ModelBuilder model, Set<String> mapped, Set<AssociationLine> associationLines) {
        this.rcm = rcm;
        this.main = main;
        this.md = md;
        this.model = model;
        this.mapped = mapped;
        this.associationLines = associationLines;
        this.mainTable = main == null ? null : MappingNormalizer.canonicalTable(main.table());
        this.mainDb = main == null ? null : main.database();
        this.ledger = null;
        this.sourceOverride = null;
    }

    /** A walk that decides and builds the set's function as it goes. */
    SetWalk(ClassMapping.Relational rcm, ResolvedMapping md, ModelBuilder model, MappingLedger ledger,
            com.legend.model.@com.legend.base.Nullable SetNode sourceOverride) {
        this.rcm = rcm;
        this.main = java.util.Objects.requireNonNull(rcm.mainTable(), "relational set without ~mainTable");
        this.md = md;
        this.model = model;
        this.mapped = ledger.mapped();
        this.associationLines = ledger.associationLines(md);
        this.mainTable = MappingNormalizer.canonicalTable(main.table());
        this.mainDb = main.database();
        this.ledger = ledger;
        this.sourceOverride = sourceOverride;
    }

    /** {@link MappingReferences#filterJoinFromItsTable}: the filter's chain, each hop from
     *  the table it has reached. */
    void filterChainFromItsTable(FilterMapping.JoinMediated jm) {
        chain(jm.joins(), jm.sourceDb(), null, mainTable, true, true);
    }

    /** {@link MappingReferences#associationChainsFromTheirTables}: an association line's chain, each hop from
     *  the table it has reached, the first from this set's. */
    void associationChainFromItsTable(PropertyMapping.Join line) {
        chain(line.joins(), line.database(), line.propertyName(), mainTable, true, true);
    }

    /** Whether {@code j} is a line of an association mapping of the closure, which the expansion's view injects
     *  into its source set (AssociationSynthesis.injectMultiHopAssociationPMs). */
    private boolean associationLine(PropertyMapping.Join j) {
        return associationLines.contains(new AssociationLine(j.propertyName(), j.joins()));
    }

    /**
     * The walk, in the order the set's function is written: an (INNER) filter's source, the routes, the lines'
     * own chains, the navigations inside expressions, the filter, the grouping, each line's value. Every step
     * decides first (a name found, a rule held, a refusal raised) and then, with a ledger, writes its part of the
     * pipeline. The set's parts where it builds, null where it only decides.
     */
    MappingNormalizer.@com.legend.base.Nullable RelationalParts run() {
        com.legend.model.SetNode source = sourceOverride;
        // an (INNER) ~filter's row-exploding source comes first: its chain from the main table as written, its
        // filter, its main table. The engine swaps the main table for a subselect that joins the filter's chain,
        // applies the condition and projects every base column under its own name: one row a matching child
        if (rcm.filter() instanceof FilterMapping.JoinMediated inner && inner.inner()) {
            chain(inner.joins(), inner.sourceDb(), null, main == null ? null : main.table(), true, true);
            filter(inner);
            if (main != null && model.findView(main.database(), main.table()).isEmpty()
                    && model.knowledge().table(main.database(), main.table()).isEmpty()) {
                throw refused(innerMainTableNotFound(main.table(), main.database(), rcm.className(),
                        md.qualifiedName()));
            }
            if (ledger != null) {
                source = JoinChainEmission.innerFilteredSource(rcm, inner, model, md, ledger);
                rcm = new ClassMapping.Relational(rcm.className(), rcm.setId(), rcm.extendsSetId(), rcm.root(),
                        rcm.mainTable(), null, rcm.distinct(), rcm.groupBy(), rcm.primaryKey(),
                        rcm.propertyMappings(), rcm.propertyTargetSets(), rcm.aggregation());
            }
        }
        com.legend.model.SetNode.Row rowBind = new com.legend.model.SetNode.Row("row");
        if (ledger != null) {
            // the database is an element and the table a string, the shapes #>{db.TABLE}# produces
            p = new Pipeline(source != null ? source : com.legend.compiler.spec.SetNodes.tableRead(
                    java.util.Objects.requireNonNull(mainDb), java.util.Objects.requireNonNull(mainTable)),
                    ledger, md.views(), md.names());
        }
        Pipeline p = this.p;
        if (!routes()) {
            return null;
        }
        // pass 1: the lines' own chains. On a ~groupBy set a class's line waits: its navigation lands after
        // the grouping, over the grouped rows, on the group's key columns
        boolean grouped = !rcm.groupBy().isEmpty();
        for (PropertyMapping pm : rcm.propertyMappings()) {
            structural(pm, rcm.className(), new HashSet<>(), grouped && pm instanceof PropertyMapping.Join ? null : p);
        }
        // the lines' own joins: a ~distinct set is distinct by their keys and reads their slots
        Set<String> joinKeys = p == null ? Set.of() : new LinkedHashSet<>(p.joinKeys);
        Set<String> lineSlots = p == null ? Set.of() : new LinkedHashSet<>(p.aliasToTargetTable.keySet());
        // pass 2: the navigations in expressions and terminals, ~groupBy keys, a direct ~filter's condition.
        // A property mapping's are from the table, as legend-pure refuses them otherwise; a ~groupBy key's it
        // compiles (the probe g1, 2026-12-18); a store filter's are not probed, and keep main's answer
        List<JoinChainEmission.JoinNavSpec> nested = new ArrayList<>();
        JoinChainEmission.collectJoinNavigationsInPms(rcm.propertyMappings(), nested, md);
        int ofProperties = nested.size();
        for (RelationalOperation key : rcm.groupBy()) {
            JoinChainEmission.collectJoinNavigations(key, nested);
        }
        DatabaseDefinition.FilterDefinition direct = null;
        String directDb = null;
        if (rcm.filter() instanceof FilterMapping.Direct d) {
            directDb = switch (d.filter()) {
                case FilterPointer.Cross c -> c.db();
                case FilterPointer.Local l -> mainDb;
            };
            // a filter the database lacks is refused below, by its name (the miss is the answer here)
            direct = directDb == null ? null : MissProbe.knownMiss(model.findFilter(directDb, d.filter().name()));
            if (direct != null) {
                JoinChainEmission.collectJoinNavigations(direct.condition(), nested);
            }
        }
        for (int i = 0; i < nested.size(); i++) {
            JoinChainEmission.JoinNavSpec spec = nested.get(i);
            JoinChainEmission.walkChain(p, spec.chain(), spec.chainDb(), null, rcm.className(), mainDb, mainTable,
                    model, md, false, null, i < ofProperties);
        }
        // pass 3: a join-mediated ~filter's chain. That it starts at the set's table is legend-pure's rule
        // alone (legend-engine compiles the probe j1): an edition's check, filterJoinFromItsTable
        if (rcm.filter() instanceof FilterMapping.JoinMediated jm && !jm.inner()) {
            JoinChainEmission.walkChain(p, jm.joins(), jm.sourceDb(), null, rcm.className(), mainDb, mainTable,
                    model, md, false, null, false);
        }
        // the ~filter; a direct one's condition is translated with no join target
        if (rcm.filter() instanceof FilterMapping.Direct d && directDb != null) {
            if (direct == null) {
                throw refused(filterNotFound(d.filter().name(), directDb, rcm.className(), md.qualifiedName()));
            }
            directFilterTarget(direct, directDb);
        }
        if (rcm.filter() instanceof FilterMapping.JoinMediated jm && !jm.inner()) {
            filter(jm);
        }
        if (p != null && rcm.filter() != null) {
            p.expr = MappingNormalizer.applyFilter(p.expr, rcm, rowBind, java.util.Objects.requireNonNull(mainDb),
                    java.util.Objects.requireNonNull(mainTable), p, model, md);
        }
        if (grouped) {
            // ~groupBy: the keys and the aggregates' selectors are translated with no join target; the
            // properties read the grouped row
            for (RelationalOperation key : rcm.groupBy()) {
                noTarget(key);
            }
            for (PropertyMapping pm : rcm.propertyMappings()) {
                if (GroupBySynthesis.isAggregatePm(pm)
                        && GroupBySynthesis.pmAsRelationalOp(pm) instanceof RelationalOperation.FunctionCall fc
                        && fc.args().size() == 1) {
                    noTarget(fc.args().get(0));
                }
                if (pm instanceof PropertyMapping.EnumeratedColumn
                        || pm instanceof PropertyMapping.EnumeratedExpression
                        || pm instanceof PropertyMapping.JoinTerminalColumn jtc && jtc.enumMapped()) {
                    terminal(pm, rcm.className(), new LinkedHashSet<>());
                }
            }
            if (p != null) {
                String table = java.util.Objects.requireNonNull(mainTable);
                p.expr = GroupBySynthesis.applyGroupBy(p.expr, rcm, rowBind, table, p, md);
                // the class's lines that waited navigate the grouped relation: the join condition's reads of the
                // set's row go to the grouped columns (one that is no group's key is a gap: a grouped set
                // cannot be navigated on what is not a key)
                Map<String, String> groupedNames = GroupBySynthesis.groupedKeyColumnNames(rcm, table);
                for (PropertyMapping pm : rcm.propertyMappings()) {
                    if (!(pm instanceof PropertyMapping.Join j)) {
                        continue;
                    }
                    if (j.joins().size() != 1) {
                        throw new NotImplementedException("multi-hop Join PM '" + j.propertyName()
                                + "' on a ~groupBy class is not supported yet; mapping=" + md.qualifiedName());
                    }
                    structural(j, rcm.className(), new HashSet<>(), p);
                    p.expr = GroupBySynthesis.renameGroupedNavCond(p.expr, groupedNames, j.propertyName(), md);
                }
            }
        } else {
            // each line's value
            for (PropertyMapping pm : rcm.propertyMappings()) {
                terminal(pm, rcm.className(), new LinkedHashSet<>());
            }
        }
        if (p == null) {
            return null;
        }
        String table = java.util.Objects.requireNonNull(mainTable);
        MappingNormalizer.applyDistinct(p, rcm, rowBind, table, joinKeys, lineSlots, grouped, md, model);
        return MappingNormalizer.terminal(p, rcm, rowBind, table, grouped, md, model);
    }

    /** A join-mediated ~filter's filter (applyJoinMediatedFilter, innerFilteredSource). */
    private void filter(FilterMapping.JoinMediated jm) {
        String db = switch (jm.filter()) {
            case FilterPointer.Cross c -> c.db();
            case FilterPointer.Local l -> jm.sourceDb();
        };
        if (db != null && model.findFilter(db, jm.filter().name()).isEmpty()) {
            throw refused(filterNotFound(jm.filter().name(), db, rcm.className(), md.qualifiedName()));
        }
    }

    /** A direct ~filter's condition as applyDirectFilter translates it: through the set's view frame, or with
     *  a view's columns read through to their expressions. */
    private void directFilterTarget(DatabaseDefinition.FilterDefinition fd, String filterDb) {
        if (mainDb == null || mainTable == null) {
            return;
        }
        RelationalOperation condition;
        try {
            condition = model.findView(mainDb, mainTable).isPresent()
                    ? ViewRelation.frameRewriteIfView(fd.condition(), mainDb, mainTable, md, model)
                    : ViewRelation.inlineViewRefs(fd.condition(), filterDb, model);
        } catch (NotImplementedException gap) {
            return;
        }
        noTarget(condition);
    }

    /** One join chain ({@link JoinChainEmission#walkChain}, with no pipeline). {@code landings}: whether the
     *  expansion lands the hops this way (not a routed property's, whose routes land them). */
    private void chain(List<JoinChainElement> hops, @com.legend.base.Nullable String chainDb,
            @com.legend.base.Nullable String property, @com.legend.base.Nullable String source,
            boolean landings, boolean fromTable) {
        JoinChainEmission.walkChain(null, hops, chainDb, property, null, mainDb, source, model, md, false, null,
                landings && fromTable);
    }

    /**
     * The routed joins ({@code prop[setId]}), collected once: an Inline splice that returns to itself is refused
     * here. With a pipeline they are classified into it. False where a property is routed under two owners, a gap
     * of lite's: nothing is built past it, and nothing more of this set is decided.
     */
    boolean routes() {
        Map<String, List<PropertyMapping.Join>> routed = new LinkedHashMap<>();
        Map<String, List<PropertyMapping.Join>> unnamed = new java.util.HashMap<>();
        Map<String, String> owners = new LinkedHashMap<>();
        try {
            UnionSynthesis.collectRoutedJoins(rcm.propertyMappings(), rcm.className(), md, model, routed, unnamed,
                    owners, new LinkedHashSet<>());
        } catch (NotImplementedException gap) {
            if (p != null) {
                throw gap;
            }
            return false;
        }
        routedProps = routed.keySet();
        if (p != null) {
            UnionSynthesis.classifyUnionRoutes(md, rcm, model, p, routed, unnamed, owners);
        }
        return true;
    }

    /**
     * Pass 1: the chains a line carries of itself, descending where an embedded block's lines and a spliced set's
     * do. A routed property's chain lands where its routes say, so it is held to no rule here, and one the
     * classification dropped writes nothing; that an association's line starts at the set's table is legend-pure's
     * rule alone, an edition's check ({@link MappingReferences#associationChainsFromTheirTables}).
     */
    private void structural(PropertyMapping pm, String owner, Set<String> splicing,
            @com.legend.base.Nullable Pipeline p) {
        switch (pm) {
            case PropertyMapping.Join j -> JoinChainEmission.walkChain(
                    p != null && p.droppedRoutedProps.contains(j.propertyName()) ? null : p, j.joins(),
                    j.database(), j.propertyName(), owner, mainDb, mainTable, model, md, true, j.targetSetId(),
                    !routedProps.contains(j.propertyName()) && !associationLine(j));
            case PropertyMapping.JoinTerminalColumn jtc -> JoinChainEmission.walkChain(p, jtc.joins(),
                    jtc.database(), null, owner, mainDb, mainTable, model, md, false, null, true);
            case PropertyMapping.LocalProperty lp -> structural(lp.body(), owner, splicing, p);
            case PropertyMapping.OtherwiseEmbedded oe -> otherwise(oe, owner, splicing, p);
            case PropertyMapping.Embedded emb -> {
                // the block's lines share the set's row, so their chains are the set's own; they map the
                // embedded class's properties
                String inner = classOf(owner, emb.propertyName());
                if (inner != null) {
                    for (PropertyMapping sub : emb.propertyMappings()) {
                        subLine(sub, inner, "Embedded", "; distinct same-named class-typed joins across embedded"
                                + " levels are a roadmap feature.", p);
                        structural(sub, inner, splicing, p);
                    }
                }
            }
            case PropertyMapping.InlineEmbedded ie -> {
                // the spliced set's lines map its own class's properties (a subclass of the declared one)
                ClassMapping.Relational referenced = ownRelational(ie.setId());
                if (referenced != null && classOf(owner, ie.propertyName()) != null && splicing.add(ie.setId())) {
                    for (PropertyMapping sub : referenced.propertyMappings()) {
                        subLine(sub, referenced.className(), "Inline-embedded", ".", p);
                        structural(sub, referenced.className(), splicing, p);
                    }
                    splicing.remove(ie.setId());
                }
            }
            default -> {
                // a column, an enumeration's, an expression: the navigations inside them are pass 2's
            }
        }
    }

    /** The class {@code property} of {@code owner} is declared to hold, or null: the property is of no class, or
     *  the model has no such owner (refused where a rule needs one). */
    private @com.legend.base.Nullable String classOf(String owner, String property) {
        ClassDefinition oc = MissProbe.knownMiss(model.knowledge().hierarchyClass(owner));
        return oc != null && model.knowledge().propertyType(oc, property) instanceof TypeExpression.NameRef nr
                ? nr.name() : null;
    }

    /** A line of an embedded block or of a spliced set, as the pipeline takes it: a navigation's slot is its
     *  property's name, so one the pipeline holds already for another class's property is a gap of lite's. */
    private void subLine(PropertyMapping sub, String inner, String kind, String rest,
            @com.legend.base.Nullable Pipeline p) {
        if (p == null) {
            return;
        }
        if (sub instanceof PropertyMapping.Join j && p.aliasToTargetTable.containsKey(j.propertyName())
                && JoinChainEmission.classTypedTargetIfMapped(inner, j.propertyName(), model, p.ledger()) != null
                && !inner.equals(p.navSlotOwner.get(j.propertyName()))) {
            throw new NotImplementedException(kind + " sub-PM '" + j.propertyName()
                    + "' collides with an existing pipeline slot of the same name" + rest + " Mapping="
                    + md.qualifiedName());
        }
        JoinChainEmission.recordNavSlotOwner(p, sub, inner, model);
    }

    /** An Otherwise-embedded line: its fallback's chain, a navigation the pipeline writes under the property's
     *  name (the terminal reads it beside the partial instance), then the partial's own lines. */
    private void otherwise(PropertyMapping.OtherwiseEmbedded oe, String owner, Set<String> splicing,
            @com.legend.base.Nullable Pipeline p) {
        if (!(oe.fallback() instanceof PropertyMapping.Join fallback)) {
            if (p != null) {
                throw new NotImplementedException("OtherwiseEmbedded PM '" + oe.propertyName() + "' fallback kind "
                        + oe.fallback().getClass().getSimpleName() + " not supported (Join only). Mapping="
                        + md.qualifiedName());
            }
            return;     // a gap of lite's: nothing is built past it, and this line is decided no further
        }
        ClassDefinition oc = model.knowledge().hierarchyClass(owner)
                .orElseThrow(() -> refused(otherwiseUnknownOwner(oe.propertyName(), owner, md.qualifiedName())));
        if (!(model.knowledge().propertyType(oc, oe.propertyName()) instanceof TypeExpression.NameRef nr)) {
            throw refused(otherwiseNonClass(oe.propertyName(), md.qualifiedName()));
        }
        boolean targetMapped = mapped.contains(nr.name());
        if (p != null && !targetMapped) {
            throw new NotImplementedException("OtherwiseEmbedded PM '" + oe.propertyName() + "' target class '"
                    + nr.name() + "' is not mapped; mapping=" + md.qualifiedName());
        }
        // the fallback's set is a pin the navigation carries (a route into that set's function); an unmapped
        // target is a gap met before the chain, whose joins are names still
        JoinChainEmission.walkChain(p, fallback.joins(), fallback.database(), oe.propertyName(), owner, mainDb,
                mainTable, model, md, true,
                fallback.targetSetId() != null ? fallback.targetSetId() : oe.fallbackSetId(),
                !routedProps.contains(oe.propertyName()) && targetMapped);
        for (PropertyMapping sub : oe.embedded()) {
            subLine(sub, nr.name(), "Otherwise-embedded", ".", p);
            structural(sub, nr.name(), splicing, p);
        }
    }

    /** The terminal (MappingNormalizer.translatePmToField): what each property's value reads. */
    private void terminal(PropertyMapping pm, String owner, Set<String> inlineStack) {
        switch (pm) {
            case PropertyMapping.EnumeratedExpression ee -> {
                noTarget(ee.expression());
                enumMapped(ee.propertyName(), ee.enumMappingId(), owner, md, model);
            }
            case PropertyMapping.EnumeratedColumn ec ->
                    enumMapped(ec.propertyName(), ec.enumMappingId(), owner, md, model);
            case PropertyMapping.Expression e -> noTarget(e.expression());
            case PropertyMapping.JoinTerminalColumn jtc -> {
                noTarget(jtc.terminalColumn());
                if (jtc.enumMapped()) {
                    enumMapped(jtc.propertyName(), jtc.enumMappingId(), owner, md, model);
                }
            }
            case PropertyMapping.LocalProperty lp -> terminal(lp.body(), owner, inlineStack);
            case PropertyMapping.Embedded emb ->
                    embedded(emb.propertyName(), emb.propertyMappings(), owner, null, inlineStack);
            case PropertyMapping.OtherwiseEmbedded oe ->
                    embedded(oe.propertyName(), oe.embedded(), owner, null, inlineStack);
            case PropertyMapping.InlineEmbedded ie -> inline(ie, owner, inlineStack);
            case PropertyMapping.Column ignored -> {
            }
            case PropertyMapping.Join ignored -> {
            }
        }
    }

    /** MappingNormalizer.materializeEmbedded. */
    private void embedded(String property, List<PropertyMapping> subs, String owner,
            @com.legend.base.Nullable String innerOverride, Set<String> inlineStack) {
        ClassDefinition oc = model.knowledge().hierarchyClass(owner)
                .orElseThrow(() -> refused(embeddedUnknownOwner(property, owner, md.qualifiedName())));
        String inner = innerOverride != null ? innerOverride
                : model.knowledge().propertyType(oc, property) instanceof TypeExpression.NameRef nr
                        ? nr.name() : null;
        if (inner == null) {
            throw refused(embeddedNonClass(property, owner, md.qualifiedName()));
        }
        for (PropertyMapping sub : subs) {
            terminal(sub, inner, inlineStack);
        }
    }

    /** MappingNormalizer.materializeInlineEmbedded: the referenced set, exactly one across the include
     *  closure, of the declared class or a subclass, never splicing itself. */
    private void inline(PropertyMapping.InlineEmbedded ie, String owner, Set<String> inlineStack) {
        List<ClassMapping.Relational> matches = new ArrayList<>();
        for (LegacyMappingDefinition m : md.closure()) {
            for (ClassMapping cm : m.classMappings()) {
                if (cm instanceof ClassMapping.Relational r
                        && java.util.Objects.equals(ResolvedMapping.idOf(r), ie.setId())) {
                    matches.add(r);
                }
            }
        }
        if (matches.isEmpty()) {
            throw refused(inlineUnknownSet(ie.propertyName(), ie.setId(), md.qualifiedName()));
        }
        if (matches.size() > 1) {
            throw refused(inlineAmbiguousSet(ie.propertyName(), ie.setId(), matches.size(),
                    matches.stream().map(ClassMapping::className).distinct().toList(), md.qualifiedName()));
        }
        ClassMapping.Relational referenced = matches.get(0);
        ClassDefinition oc = MissProbe.knownMiss(model.knowledge().hierarchyClass(owner));
        if (model.knowledge().propertyType(oc, ie.propertyName()) instanceof TypeExpression.NameRef dn
                && !model.knowledge().isSubtype(referenced.className(), dn.name())) {
            throw refused(inlineNotSubtype(ie.propertyName(), ie.setId(), referenced.className(), dn.name(),
                    md.qualifiedName()));
        }
        if (!inlineStack.add(ie.setId())) {
            throw refused(inlineCycle(ie.setId(), ie.propertyName(), owner, inlineStack, md.qualifiedName()));
        }
        try {
            embedded(ie.propertyName(), referenced.propertyMappings(), owner, referenced.className(),
                    inlineStack);
        } finally {
            inlineStack.remove(ie.setId());
        }
    }

    /** A relational operation translated with no join target (RelOpTranslator.translate): no {@code {target}}
     *  in it, a join navigation's terminal included. */
    private void noTarget(RelationalOperation op) {
        for (RelationalOperation o : op.descendants()) {
            if (o instanceof RelationalOperation.TargetColumnRef t) {
                throw refused(targetOutsideJoin(t.column()));
            }
        }
    }

    /** The first of this mapping's own Relational sets with id {@code setId} (the structural walks' rule). */
    private ClassMapping.@com.legend.base.Nullable Relational ownRelational(String setId) {
        for (ClassMapping cm : md.classMappings()) {
            if (cm instanceof ClassMapping.Relational r2
                    && java.util.Objects.equals(ResolvedMapping.idOf(r2), setId)) {
                return r2;
            }
        }
        return null;
    }
}
