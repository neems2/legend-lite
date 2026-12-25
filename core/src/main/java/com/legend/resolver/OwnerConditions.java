// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import static com.legend.resolver.SourceExprs.conjuncts;
import static com.legend.resolver.SourceExprs.empty;
import static com.legend.resolver.SourceExprs.over;
import static com.legend.resolver.SourceExprs.toOne;
import static com.legend.resolver.SourceExprs.typed;

import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;

/** What a condition says of the objects it is put on, and what of their owner: the first is asked of each object, the
 *  second holds of all of them or of none. */
record OwnerConditions(SourceExprs exprs, IntSupplier fresh) {

    /** {@code objects} where {@code when} holds. What it says of one object alone is asked of the object itself. */
    TypedSpec kept(TypedSpec objects, TypedSpec when) {
        TypedVariable w = new TypedVariable("_w" + fresh.getAsInt(), ExprType.one(objects.info().type()));
        List<TypedSpec> each = new ArrayList<>();
        conjuncts(when, each);
        TypedSpec holds = null;
        for (TypedSpec c : each) {
            TypedSpec ofIt = toOne(objects) ? replaced(c, objects, w) : c;
            if (ofIt instanceof TypedNativeCall n && Pure.AT_COLLECTION_IS_NOT_EMPTY.contains(n.callee().id())
                    && n.args().size() == 1 && Pipelines.unwrapToOne(n.args().get(0)).equals(w)) {
                continue;   // an object that is there is there
            }
            holds = exprs.and(holds, free(ofIt, Set.of()).equals(Set.of(w.name())) ? ofIt : c);
        }
        if (holds == null) {
            return objects;
        }
        return new TypedFilter(objects, over(w, holds), new ExprType(objects.info().type(),
                toOne(objects) ? Multiplicity.Bounded.ZERO_ONE : Multiplicity.Bounded.ZERO_MANY),
                TypedFilter.Stamp.NONE);
    }

    /** {@code n}, objects or a list read of {@code v}, with what its filters say of {@code v} alone before it: such a
     *  condition holds of all of them or of none. */
    TypedSpec conditioned(TypedSpec n, TypedVariable v) {
        List<TypedSpec> when = new ArrayList<>();
        TypedSpec rest = without(n, v, when);
        TypedSpec all = null;
        for (TypedSpec c : when) {
            all = exprs.and(all, c);
        }
        return all == null ? n : new TypedIf(all, rest, java.util.Optional.empty(), new ExprType(n.info().type(),
                toOne(n) ? Multiplicity.Bounded.ZERO_ONE : Multiplicity.Bounded.ZERO_MANY));
    }

    private TypedSpec without(TypedSpec n, TypedVariable v, List<TypedSpec> when) {
        if (n instanceof TypedVariable || n.children().isEmpty()) {
            return n;
        }
        if (n instanceof TypedIf i && (i.elseBranch().isEmpty() || empty(LiteralFolds.unthunk(i.elseBranch().get())))) {
            when.add(i.condition());
            return without(LiteralFolds.unthunk(i.thenBranch()), v, when);
        }
        TypedSpec from = without(n.children().get(0), v, when);
        if (!(n instanceof TypedFilter) && n.children().stream().skip(1).anyMatch(k -> free(k, Set.of()).contains(v.name()))) {
            throw new SourceQueries.Cannot("a list made of what its objects and their owner say together");
        }
        if (n instanceof TypedFilter f) {
            String x = f.predicate().parameters().get(0);
            List<TypedSpec> each = new ArrayList<>();
            conjuncts(f.predicate().body().get(0), each);
            TypedSpec stays = null;
            for (TypedSpec c : each) {
                Set<String> reads = free(c, Set.of());
                if (reads.equals(Set.of(v.name()))) {
                    when.add(c);
                } else if (reads.contains(v.name())) {
                    throw new SourceQueries.Cannot("objects kept by what they and their owner say together");
                } else {
                    stays = exprs.and(stays, c);
                }
            }
            return stays == null ? from : new TypedFilter(from, typed(x, from, List.of(stays)), f.info(), f.stamp());
        }
        if (from == n.children().get(0)) {
            return n;
        }
        List<TypedSpec> kids = new ArrayList<>(n.children());
        kids.set(0, from);
        return n.withChildren(kids);
    }

    /** The variables {@code n} reads that it does not bind, beside {@code bound}. */
    private static Set<String> free(TypedSpec n, Set<String> bound) {
        if (n instanceof TypedVariable v) {
            return bound.contains(v.name()) ? Set.of() : Set.of(v.name());
        }
        Set<String> in = new java.util.LinkedHashSet<>(bound);
        if (n instanceof TypedLambda l) {
            in.addAll(l.parameters());
        }
        Set<String> out = new java.util.LinkedHashSet<>();
        n.children().forEach(k -> out.addAll(free(k, in)));
        return out;
    }

    private static TypedSpec replaced(TypedSpec in, TypedSpec what, TypedSpec by) {
        TypedSpec n = Pipelines.unwrapToOne(in);
        TypedSpec object = Pipelines.unwrapToOne(what);
        return n.withInfo(object.info()).equals(object) ? by : in.mapChildren(k -> replaced(k, what, by));
    }
}
