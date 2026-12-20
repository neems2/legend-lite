// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.base.Nullable;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.Temporal;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.error.MappingResolutionException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A class query CUT by position ({@code take}, {@code limit}, {@code first}, {@code drop}, {@code slice}) and then
 * spread through a to-many navigation: the cut counts the class's OBJECTS, and each object then gives one row per
 * element it navigates to, one row with an empty cell when it reaches none (legend-pure's {@code tds.pure:337};
 * several to-many columns multiply). {@code Equity.all()->sort(..)->take(5)->project(~[t: e|$e.ticker,
 * s: e|$e.instrument.news.storyId])} is the news of five equities, never five stories. legend-engine 4.145.0 raises on
 * this family; register row {@code class-cut-before-project}.
 *
 * <p>The resolver materializes the root's rows with every navigation joined and folds the chain's ops on top
 * (StoreResolver.resolveObject): a cut over a join that can fan out counts the joined rows (2026-10-27: a LIMIT 5 after
 * the LEFT JOIN to the news). ONE rule decides the family (the user, 2026-12-20: "Yes keep the everyday shapes and
 * refuse the rare ones"): <b>no join that can fan out may stay below the cut.</b> Where every such join is an
 * association join no filter or sort reads, under a {@code project} with no {@code distinct} and no property dated by
 * another navigation's value, those joins move ABOVE the ops ({@link #joinsAbove}): the cut rows are the class's, and
 * the projection's joins fan them out after. Any other shape of the family is refused by name at compile time: a join
 * a filter or sort reads on the way to the to-many, a join of the class mapping's own, an aggregate taken for each
 * element of a to-many (its copy of the to-many joins below the cut), a {@code groupBy} or a {@code distinct}, a
 * navigation-dated window (which drops an object, register row {@code navigation-dated-window-drops-object}).
 *
 * <p>The rows keep the order asked for: the outermost sort is re-applied above the moved joins, since a join does not
 * keep its input's order. Only the OUTERMOST sort is re-applied: rows that tie on its key may lose an inner sort's
 * order ({@code sortBy(a)->take(n)->sortBy(b)}). A head dated by the row's own date or a literal carries its window
 * in its join's condition, so it moves with the join; a head dated by another navigation's value is windowed by a
 * filter over the joined rows (TemporalFrame#applyOuterNavDateFilters), which is why that shape is refused.
 *
 * <p>Outside the family nothing changes: a chain with no cut, a cut whose projection and later ops spread no to-many
 * (a filter before the cut that crosses a to-many keeps its engine row semantics: the cut counts its rows; a TO-ONE
 * property dated by another navigation's value keeps its window below the cut, which drops an object before the cut
 * counts, register row {@code navigation-dated-window-drops-object}), a graph fetch.
 */
final class CutBeforeFanOut {

    private CutBeforeFanOut() {
    }

    /**
     * What the chain reads, as the resolver's demand scan found it.
     *
     * @param opPaths      the navigation paths the chain's ops read
     * @param postCutPaths those the ops AFTER the innermost cut read
     * @param paths        every path the chain reads, the terminal's and the nav-date chains' included
     * @param aggregated   the aggregated navigations' keys (a dotted key is an aggregate for each element of its
     *                     first hop)
     * @param mappingJoins the class mapping's join slots and navigate steps the root's materialization joins
     * @param exists       the navigations an EXISTS serves, by head or dotted path (a dotted one is a path under an
     *                     emptiness call: its last hop joins no row)
     * @param dated        the chain's milestoned navigations' dates, by chain key
     */
    record Demand(Set<List<String>> opPaths, Set<List<String>> postCutPaths, Set<List<String>> paths,
            Set<String> aggregated, Set<String> mappingJoins, Set<String> exists,
            Map<String, TemporalFrame.TemporalSpec> dated) {
    }

    /**
     * The association joins to fold above the chain's ops, in their fold order; empty when the cut cannot miscount
     * (see the class comment).
     *
     * @param joinsByChain the registered joins, by dotted chain key
     * @param assocJoins   every registered join, in fold order
     * @throws MappingResolutionException when a join that can fan out would stay below the cut
     */
    static List<AssociationJoins.AssocJoin> joinsAbove(ModelContext ctx,
            ClassSource cs, List<TypedSpec> ops, TypedSpec top, Demand demand,
            Map<String, AssociationJoins.AssocJoin> joinsByChain,
            List<AssociationJoins.AssocJoin> assocJoins) {
        int cut = innermostCut(ops);
        if (cut < 0) {
            return List.of();
        }
        Hops hops = new Hops(ctx, cs, joinsByChain, demand.mappingJoins(), demand.dated());
        if (!spreads(top) && demand.postCutPaths().stream().noneMatch(hops::joinsToMany)) {
            return List.of();   // not the family: no step after the cut spreads a to-many into rows
        }
        Set<String> opChains = new HashSet<>();
        for (List<String> path : demand.opPaths()) {
            for (int i = 1; i < path.size(); i++) {
                opChains.add(String.join(".", path.subList(0, i)));
            }
        }
        Set<AssociationJoins.AssocJoin> read = identitySet();
        for (var e : joinsByChain.entrySet()) {
            if (opChains.contains(e.getKey())) {
                read.add(e.getValue());
            }
        }
        String blocker = blocker(top, ops, demand.dated());
        Set<AssociationJoins.AssocJoin> above = identitySet();
        if (blocker == null) {
            for (AssociationJoins.AssocJoin aj : assocJoins) {
                if (!read.contains(aj)) {
                    above.add(aj);
                }
            }
        }
        // THE RULE: every hop that can give an object several rows is joined above the cut, or the shape is refused
        boolean moves = false;
        List<String[]> refused = new ArrayList<>();   // {chain, reason}, the blocker's first
        for (List<String> path : demand.paths()) {
            boolean mappedByJoin = hops.mappedByJoin(path.get(0));
            for (int i = 0; i < path.size() && !hops.isMilestoningStruct(path, i); i++) {
                if (!hops.many(path, i) || i > 0 && i == path.size() - 1
                        && demand.exists().contains(String.join(".", path))) {
                    continue;   // one row, or an EXISTS under an emptiness call serves the hop
                }
                String chain = display(path.subList(0, i + 1));
                String key = hops.joinKey(path, i);
                if (mappedByJoin) {
                    if (key != null || hops.joinedByMapping(path.get(0))) {
                        refused.add(new String[] {chain, "the class mapping reaches '"
                                + SyntheticHeads.displayName(path.get(0)) + "' by a join of its own"});
                    }
                    continue;   // else an EXISTS or an aggregate serves it: no join, no row per element
                }
                if (key == null) {
                    continue;   // the same
                }
                AssociationJoins.AssocJoin aj = joinsByChain.get(key);
                if (above.contains(aj)) {
                    moves = true;
                } else if (read.contains(aj)) {
                    refused.add(new String[] {chain, "a filter or sort reads '" + display(List.of(key.split("\\.")))
                            + "'"});
                } else {
                    refused.add(0, new String[] {chain, java.util.Objects.requireNonNull(blocker,
                            "resolver bug: a join no op reads stayed below the cut")});
                }
            }
        }
        for (String key : demand.aggregated()) {
            int dot = key.indexOf('.');
            if (dot > 0 && hops.many(List.of(key.substring(0, dot)), 0)) {
                String mid = SyntheticHeads.displayName(key.substring(0, dot));
                refused.add(new String[] {mid, "an aggregate is taken for each element of '" + mid + "'"});
            }
        }
        if (!refused.isEmpty()) {
            throw refusal(cs, refused.get(0)[0], refused.get(0)[1]);
        }
        if (!moves) {
            return List.of();
        }
        List<AssociationJoins.AssocJoin> out = new ArrayList<>();
        for (AssociationJoins.AssocJoin aj : assocJoins) {
            if (above.contains(aj)) {
                out.add(aj);
            }
        }
        return out;
    }

    /** The joins that fold below the cut: {@code joins} less those {@code above} it, in order, compared by
     *  identity. */
    static List<AssociationJoins.AssocJoin> below(List<AssociationJoins.AssocJoin> joins,
            List<AssociationJoins.AssocJoin> above) {
        Set<AssociationJoins.AssocJoin> moved = identitySet();
        moved.addAll(above);
        return joins.stream().filter(aj -> !moved.contains(aj)).toList();
    }

    /** The joins folded above {@code cut} -- the {@code moved} outermost
     * joins of {@code joined} -- rebuilt over {@code cutRows}: the same
     * joins, their left the cut rows (the ops keep the row's columns). */
    static TypedSpec rebase(TypedSpec joined, int moved, TypedSpec cut,
            TypedSpec cutRows) {
        List<TypedJoin> joins = new ArrayList<>();
        TypedSpec cur = joined;
        for (int i = 0; i < moved; i++) {
            if (!(cur instanceof TypedJoin j)) {
                throw new IllegalStateException("resolver bug: " + moved
                        + " joins above the cut, found "
                        + cur.getClass().getSimpleName());
            }
            joins.add(j);
            cur = j.left();
        }
        if (cur != cut) {
            throw new IllegalStateException(
                    "resolver bug: the moved joins do not sit on the cut rows");
        }
        Collections.reverse(joins);
        TypedSpec out = cutRows;
        for (TypedJoin j : joins) {
            out = new TypedJoin(out, j.right(), j.kind(), j.condition(),
                    j.prefix(), j.frameName(), j.info(), j.userCondition());
        }
        return out;
    }

    /** The ops' result with the joins above the cut put back over it ({@link #rebase}), then ordered again by the
     *  chain's outermost sort, {@code order} (its key {@code key}, substituted), since a join does not keep its input's
     *  order; none when the chain has no sort. */
    static TypedSpec overTheCut(TypedSpec joined, int moved, TypedSpec cut, TypedSpec cutRows,
            @Nullable TypedSortBy order, @Nullable TypedLambda key) {
        TypedSpec out = rebase(joined, moved, cut, cutRows);
        return order == null || key == null ? out
                : new TypedSortBy(out, key, order.ascending(), order.keyAlias(), out.info());
    }

    /** The sort that orders the chain's rows: its outermost. */
    static @Nullable TypedSortBy outermostSort(
            List<TypedSpec> ops) {
        for (TypedSpec op : ops) {   // ops run outermost first
            if (op instanceof TypedSortBy sb) {
                return sb;
            }
        }
        return null;
    }

    /** The index in {@code ops} (outermost first) of the positional cut nearest the class's rows, or -1: every op at a
     *  lower index runs after a cut. */
    static int innermostCut(List<TypedSpec> ops) {
        for (int i = ops.size() - 1; i >= 0; i--) {
            if (ops.get(i) instanceof TypedLimit || ops.get(i) instanceof TypedDrop
                    || ops.get(i) instanceof TypedSlice) {
                return i;
            }
        }
        return -1;
    }

    /** The terminal spreads a to-many into rows: a projected column, a grouping key or an aggregated value of many
     *  values. */
    private static boolean spreads(TypedSpec top) {
        if (!(top instanceof TypedProject) && !(top instanceof TypedGroupBy)) {
            return false;
        }
        for (TypedLambda fn : StoreResolver.terminalLambdas(top)) {
            if (fn.body().get(fn.body().size() - 1).info().multiplicity().isMany()) {
                return true;
            }
        }
        return false;
    }

    /** Why no join may move above the cut, or null: the shapes the move does not answer. */
    private static @Nullable String blocker(TypedSpec top, List<TypedSpec> ops,
            Map<String, TemporalFrame.TemporalSpec> dated) {
        if (top instanceof TypedGroupBy) {
            return "a groupBy follows the cut";
        }
        if (ops.stream().anyMatch(op -> op instanceof TypedDistinct)) {
            return "the query has a distinct";
        }
        for (var e : dated.entrySet()) {
            if (!e.getValue().sweep() && e.getValue().dates().stream().anyMatch(CutBeforeFanOut::readsNavigation)) {
                return "'" + display(List.of(e.getKey().split("\\."))) + "' is a milestoned property dated by another"
                        + " navigation's value";
            }
        }
        return null;
    }

    /** A date read off another navigation ({@code $o.orderDetails.settlementDate->toOne()}): a class-typed property
     *  read anywhere in it. */
    private static boolean readsNavigation(TypedSpec date) {
        if (date instanceof TypedPropertyAccess pa && Type.asClassType(pa.info().type()) != null) {
            return true;
        }
        for (TypedSpec c : date.children()) {
            if (readsNavigation(c)) {
                return true;
            }
        }
        return false;
    }

    private static MappingResolutionException refusal(ClassSource cs, String chain, String reason) {
        return new MappingResolutionException(cs.classFqn() + ": a positional cut (take, limit, first, drop or slice)"
                + " counts objects, and the to-many '" + chain + "' then gives a row for each of its elements; lite"
                + " answers that only where the to-many is reached through associations that no filter or sort reads,"
                + " and here " + reason + ". Collapse '" + chain + "' to one value per object (its count, or its values"
                + " joined into one string), or cut after the projection if a row for each element was meant.",
                cs.classFqn());
    }

    /** A chain as the query spells it: its synthetic heads' suffixes stripped. */
    private static String display(List<String> chain) {
        return String.join(".", chain.stream().map(SyntheticHeads::displayName).toList());
    }

    /** The hops of the chain's navigation paths, read against the model and the joins the resolver registered. */
    private record Hops(ModelContext ctx, ClassSource cs, Map<String, AssociationJoins.AssocJoin> joinsByChain,
            Set<String> mappingJoins, Map<String, TemporalFrame.TemporalSpec> dated) {

        /** Hop {@code i} of {@code path} can give an object several rows: a property of many values, a version
         *  sweep, a union of navigations. A hop the model does not declare (a generated property, a subtype
         *  dispatch column) counts as many: the rule then moves its join or refuses, never miscounts. */
        boolean many(List<String> path, int i) {
            SyntheticHeads.JoinIdentity id = SyntheticHeads.JoinIdentity.of(path.get(i));
            if (id.kind() == SyntheticHeads.JoinIdentity.Kind.UNION) {
                return true;
            }
            if (id.kind() == SyntheticHeads.JoinIdentity.Kind.POSITIONAL) {
                return false;   // the k-th element: one row
            }
            TemporalFrame.TemporalSpec spec = dated.get(String.join(".", path.subList(0, i + 1)));
            if (spec != null && spec.sweep()) {
                return true;
            }
            String owner = CastNav.classAtHop(ctx, cs, path, i);
            return owner == null || ctx.findProperty(owner, id.prop())
                    .map(p -> p.multiplicity().isMany()).orElse(true);
        }

        /** Hop {@code i} is a temporal class's generated {@code milestoning} struct: a column read on the row
         *  before it, never a further hop (as StoreResolver.registerAssociationJoins reads it). */
        boolean isMilestoningStruct(List<String> path, int i) {
            if (i == 0 || !path.get(i).equals("milestoning")) {
                return false;
            }
            String owner = CastNav.classAtHop(ctx, cs, path, i);
            return owner != null && Temporal.strategyOf(ctx, owner) != null
                    && ctx.findProperty(owner, "milestoning").isEmpty();
        }

        /** The key of the registered join that carries hop {@code i}: the longest registered prefix of the path
         *  up to it (a hop past a join's key rides that join's target), or null. */
        @Nullable String joinKey(List<String> path, int i) {
            for (int k = i; k >= 0; k--) {
                String key = String.join(".", path.subList(0, k + 1));
                if (joinsByChain.containsKey(key)) {
                    return key;
                }
            }
            return null;
        }

        /** The class mapping maps {@code head} by a join of its own: its binding reads a join slot or a navigate
         *  step of the class's pipeline. */
        boolean mappedByJoin(String head) {
            Set<String> aliases = new LinkedHashSet<>(Pipelines.slotAliases(cs.pipeline()));
            aliases.addAll(Pipelines.navSteps(cs.pipeline()).keySet());
            return readsAlias(head, aliases);
        }

        /** {@link #mappedByJoin}, by a join the root's materialization makes. */
        boolean joinedByMapping(String head) {
            return readsAlias(head, mappingJoins);
        }

        private boolean readsAlias(String head, Set<String> aliases) {
            TypedSpec binding = cs.bindings().get(SyntheticHeads.realHead(head));
            return binding != null && !aliases.isEmpty()
                    && Pipelines.referencesAliasOn(binding, cs.rowVar(), aliases);
        }

        /** An op after the cut reads a to-many through a join: a hop of many values a registered join carries or
         *  the class mapping joins. */
        boolean joinsToMany(List<String> path) {
            boolean mapped = mappedByJoin(path.get(0)) && joinedByMapping(path.get(0));
            for (int i = 0; i < path.size() && !isMilestoningStruct(path, i); i++) {
                if (many(path, i) && (mapped || joinKey(path, i) != null)) {
                    return true;
                }
            }
            return false;
        }
    }

    private static <T> Set<T> identitySet() {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }
}
