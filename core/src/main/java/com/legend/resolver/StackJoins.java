// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.base.Nullable;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedJoinSlot;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The joins on the way of a stack's navigations. An arm whose navigation goes through a chain of joins has the chain's
 * first tables joined into its own pipeline, and an arm is its set's rows: joined there, an object would come back once
 * for each joined row, whatever the query reads. A join that only the arm's navigations read stands above the stack
 * instead, where it joins for the query that navigates, as in a set that is no stack. Arms that join one table by the
 * same columns of it share the join, each giving it its own row's key.
 *
 * <p>A join the arm's own columns or filter read stays in the arm: they and the navigation read one joined row.
 */
final class StackJoins {

    /** One join above the stack: its slot there; the join and its column as the first arm has them; and what the
     *  condition reads of an arm's row, in its order, as the stack's row has it. */
    private record Upper(String alias, TypedJoinSlot slot, Type.Column armColumn, List<String> reads, Object shape) {
    }

    private final List<StackBuilder.Arm> arms;
    private final List<Type.RelationType> armRows;
    /** by arm, the joins that may leave it */
    private final List<Map<String, TypedJoinSlot>> free = new ArrayList<>();
    private final List<Map<String, Upper>> byArm = new ArrayList<>();
    private final List<Upper> uppers = new ArrayList<>();
    private final Map<String, StackBuilder.Extra> keys = new LinkedHashMap<>();
    private final Set<String> paths = new LinkedHashSet<>();
    /** by arm, the path the stack's row has a path of the arm's under */
    private final List<Map<String, String>> known = new ArrayList<>();

    /** {@code armValues}: by arm, the values its projection gives before any navigation's. */
    StackJoins(List<StackBuilder.Arm> arms, List<Type.RelationType> armRows, List<List<TypedSpec>> armValues) {
        this.arms = arms;
        this.armRows = armRows;
        for (int i = 0; i < arms.size(); i++) {
            free.add(freeJoins(arms.get(i), armValues.get(i)));
            byArm.add(new HashMap<>());
            known.add(new HashMap<>());
        }
    }

    private static Map<String, TypedJoinSlot> freeJoins(StackBuilder.Arm arm, List<TypedSpec> values) {
        Map<String, TypedJoinSlot> joins = new LinkedHashMap<>();
        Set<String> read = new LinkedHashSet<>();
        Set<String> all = Pipelines.slotAliases(arm.pipe());
        for (TypedSpec v : values) {
            CorrelatedSubselects.collectAliasReads(v, arm.src().rowVar(), all, read);
        }
        TypedSpec at = arm.pipe();
        while (true) {
            if (at instanceof TypedJoinSlot js) {
                joins.putIfAbsent(js.alias(), js);
                at = js.source();
            } else if (at instanceof TypedFilter f) {
                for (TypedSpec b : f.predicate().body()) {
                    CorrelatedSubselects.collectAliasReads(b, f.predicate().parameters().get(0), all, read);
                }
                at = f.source();
            } else {
                break;
            }
        }
        joins.keySet().removeAll(Pipelines.closeOverConditions(arm.pipe(), read));
        joins.values().removeIf(js -> js.condition().body().size() != 1);
        return joins;
    }

    /** The path the stack's row has {@code path} under, read by a navigation of {@code arm}; null where the arm
     *  projects it. */
    @Nullable String lifted(int arm, String path) {
        int dot = path.indexOf('.');
        if (dot < 0 || !free.get(arm).containsKey(path.substring(0, dot))) {
            return null;
        }
        String up = lift(arm, path.substring(0, dot)).alias() + path.substring(dot);
        paths.add(up);
        return up;
    }

    /** Whether {@code path} is a lifted join's. */
    boolean holds(String path) {
        return paths.contains(path);
    }

    private Upper lift(int arm, String alias) {
        Upper known = byArm.get(arm).get(alias);
        if (known != null) {
            return known;
        }
        TypedJoinSlot slot = java.util.Objects.requireNonNull(free.get(arm).get(alias));
        List<String> own = sourceReads(slot);
        List<@Nullable String> above = new ArrayList<>();
        for (String read : own) {
            above.add(lifted(arm, read));
        }
        Object shape = List.of(slot.target(), named(slot.condition().body().get(0), slot.condition(), own, above));
        Upper upper = uppers.stream().filter(u -> u.shape().equals(shape) && !byArm.get(arm).containsValue(u))
                .findFirst().orElse(null);
        if (upper == null) {
            String id = "__j" + uppers.size() + "_";
            List<String> reads = new ArrayList<>();
            for (int k = 0; k < own.size(); k++) {
                String up = above.get(k);
                reads.add(up != null ? up : id + k);
            }
            upper = new Upper(id + alias, slot, java.util.Objects.requireNonNull(
                    StackBuilder.columnOf(armRows.get(arm), alias)), reads, shape);
            uppers.add(upper);
        }
        byArm.get(arm).put(alias, upper);
        for (int k = 0; k < own.size(); k++) {
            if (above.get(k) == null) {
                projected(upper.reads().get(k), arm, own.get(k));
            }
        }
        return upper;
    }

    /** Makes what {@code value}, an expression over {@code arm}'s row, reads there for the stack's row to read: a lifted
     *  join's column above the stack, anything else a column the arm projects. */
    void reads(int arm, TypedSpec value) {
        List<String> all = new ArrayList<>();
        StackBuilder.collectReads(value, arms.get(arm).src().rowVar(), all);
        for (String read : all) {
            if (!known.get(arm).containsKey(read)) {
                String up = lifted(arm, read);
                known.get(arm).put(read, up != null ? up : projected("__v" + arm + "_" + known.get(arm).size(), arm, read));
            }
        }
    }

    /** {@code value}, whose {@link #reads} are made, over the stack's row. */
    TypedSpec above(int arm, TypedSpec value, TypedVariable row, Type.RelationType rowType) {
        return StackBuilder.renameReads(value, arms.get(arm).src().rowVar(), known.get(arm), row, rowType);
    }

    private String projected(String name, int arm, String read) {
        Type.RelationType own = armRows.get(arm);
        Type type = java.util.Objects.requireNonNull(StackBuilder.pathType(own, read));
        TypedVariable row = new TypedVariable(arms.get(arm).src().rowVar(), new ExprType(own, Multiplicity.Bounded.ONE));
        keys.computeIfAbsent(name, key -> new StackBuilder.Extra(key, type, new LinkedHashMap<>())).perArm()
                .put(arm, StackBuilder.pathRead(row, own, read, new ExprType(type, Multiplicity.Bounded.ZERO_ONE)));
        return name;
    }

    /** What each arm projects for the lifted joins' conditions and the lists gathered above. */
    List<StackBuilder.Extra> keys() {
        return List.copyOf(keys.values());
    }

    /** {@code stack} with the lifted joins above it, each one's column added to {@code row}. */
    TypedSpec above(TypedSpec stack, List<Type.Column> row) {
        TypedSpec out = stack;
        for (Upper u : uppers) {
            Type.RelationType before = new Type.RelationType(List.copyOf(row));
            row.add(new Type.Column(u.alias(), u.armColumn().type(), u.armColumn().multiplicity()));
            out = new TypedJoinSlot(out, u.alias(), u.slot().target(), condition(u, before), u.slot().frameName(),
                    new ExprType(Type.relation(new Type.RelationType(List.copyOf(row))), Multiplicity.Bounded.ONE));
        }
        return out;
    }

    /** What a join's condition reads of the row it leaves from, each path once, in its order. */
    private static List<String> sourceReads(TypedJoinSlot slot) {
        List<String> all = new ArrayList<>();
        StackBuilder.collectReads(slot.condition().body().get(0), slot.condition().parameters().get(0), all);
        return List.copyOf(new LinkedHashSet<>(all));
    }

    private static TypedLambda condition(Upper u, Type.RelationType row) {
        TypedLambda c = u.slot().condition();
        String s = c.parameters().get(0);
        List<String> own = sourceReads(u.slot());
        Map<String, String> reads = new HashMap<>();
        for (int k = 0; k < own.size(); k++) {
            reads.put(own.get(k), u.reads().get(k));
        }
        TypedVariable stack = new TypedVariable(s, new ExprType(row, Multiplicity.Bounded.ONE));
        TypedSpec body = StackBuilder.renameReads(c.body().get(0), s, reads, stack, row);
        Type.FunctionType was = c.functionType();
        return new TypedLambda(c.parameters(), List.of(body), new ExprType(new Type.FunctionType(
                List.of(new Type.Param(row, Multiplicity.Bounded.ONE), was.params().get(1)), was.result()),
                c.info().multiplicity()));
    }

    /** A join's condition whatever its arm calls its row and the columns it reads of it: arms alike in it spell one
     *  join. */
    private static TypedSpec named(TypedSpec n, TypedLambda condition, List<String> own, List<@Nullable String> above) {
        String read = StackBuilder.readPath(n, condition.parameters().get(0));
        if (read != null) {
            int k = own.indexOf(read);
            String up = above.get(k);
            return new TypedPropertyAccess(new TypedVariable("s", n.info()), up != null ? up : String.valueOf(k), n.info());
        }
        String target = StackBuilder.readPath(n, condition.parameters().get(1));
        if (target != null) {
            return new TypedPropertyAccess(new TypedVariable("t", n.info()), target, n.info());
        }
        List<TypedSpec> kids = n.children();
        if (kids.isEmpty()) {
            return n;
        }
        List<TypedSpec> out = kids.stream().map(k -> named(k, condition, own, above)).toList();
        return n instanceof com.legend.compiler.spec.typed.TypedNativeCall call ? call.with(out, call.info(), null)
                : n.withChildren(out);
    }
}
