// Copyright 2026 Legend Lite contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.resolver;

import com.legend.builtin.Comparisons;
import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCBoolean;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedMissingCell;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.model.FunctionId;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * A constraint that reads a property its class requires and its set gives no line ({@link RowReads#lacks}). A
 * constraint is worked out for each object, and one that cannot be is a defect of that object, so such a read fails
 * the constraint only where the constraint comes to it: a side of {@code ||}, {@code &&} or {@code if} that is not
 * reached is not read. Which sides are reached is the rows' to say; that a read has no line is the mapping's, known
 * here. Only the constraints whose order of working out is the same everywhere are said so: the read under
 * comparisons, in the sides of those three. Any other is refused. That a constraint reads such a property is what
 * the resolver wrote while it read the constraint, not what is left in the constraint as written: a value given to
 * an object the constraint makes, and never read back, is in it no longer.
 */
final class UnlinedReads {
    private static final FunctionId AND = FunctionId.of(Pure.AND__BOOLEAN_1__BOOLEAN_1);
    private static final FunctionId OR = FunctionId.of(Pure.OR__BOOLEAN_1__BOOLEAN_1);
    private static final ExprType KNOWN_OR_NOT = new ExprType(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ZERO_ONE);

    /** The functions that work out every argument before they answer: the comparisons, as every edition writes them,
     *  and {@code !}. */
    private static final List<FunctionId> WORK_OUT_ALL = FunctionId.all(Comparisons.EQUAL, Comparisons.EQ,
            Comparisons.LESS_THAN, Comparisons.LESS_THAN_EQUAL, Comparisons.GREATER_THAN,
            Comparisons.GREATER_THAN_EQUAL, Pure.AT_BOOLEAN_NOT);

    private UnlinedReads() {
    }

    /**
     * {@code rule}, a constraint's test, with no such read left in it: null where it comes to one whatever the row,
     * else a test that has no value for the rows where it comes to one. {@code made}: each such read written while
     * the constraint was read; a rule with none is as it is. Each part of the rule is written once; a rule that this
     * cannot be said of so is refused with {@code refusal}: one that no longer holds a read made for it, so that
     * nothing here says where the constraint comes to it; one that reads two such properties; and one whose code
     * gives a value a name ({@code named}), which is worked out where the name is read.
     */
    static @com.legend.base.Nullable TypedSpec settled(TypedSpec rule, List<TypedSpec> made, boolean named,
            Supplier<RuntimeException> refusal) {
        if (made.isEmpty()) {
            return rule;
        }
        Set<TypedSpec> dropped = Collections.newSetFromMap(new IdentityHashMap<>());
        dropped.addAll(made);
        kept(rule, dropped);
        String property = RowReads.lacked(made.get(0));
        if (!dropped.isEmpty() || named || !made.stream().allMatch(r -> Objects.equals(RowReads.lacked(r), property))) {
            throw refusal.get();
        }
        return settled(rule, refusal);
    }

    /** Takes out of {@code reads} each one that {@code n} holds. */
    private static void kept(TypedSpec n, Set<TypedSpec> reads) {
        reads.remove(n);
        n.children().forEach(part -> kept(part, reads));
    }

    private static @com.legend.base.Nullable TypedSpec settled(TypedSpec rule, Supplier<RuntimeException> refusal) {
        if (RowReads.lacked(rule) == null) {
            return rule;
        }
        if (always(rule)) {
            return null;
        }
        if (rule instanceof TypedIf choice && RowReads.lacked(choice.condition()) == null) {
            return new TypedIf(choice.condition(), known(settled(choice.thenBranch(), refusal)),
                    choice.elseBranch().map(otherwise -> known(settled(otherwise, refusal))), KNOWN_OR_NOT);
        }
        if (rule instanceof TypedNativeCall call && RowReads.lacked(call.args().get(0)) == null) {
            FunctionId id = call.callee().id();
            TypedSpec later = AND.equals(id) || OR.equals(id) ? known(settled(call.args().get(1), refusal)) : null;
            if (later != null) {
                TypedSpec decided = new TypedCBoolean(OR.equals(id), ExprType.one(Type.Primitive.BOOLEAN));
                return OR.equals(id) ? new TypedIf(call.args().get(0), decided, Optional.of(later), KNOWN_OR_NOT)
                        : new TypedIf(call.args().get(0), later, Optional.of(decided), KNOWN_OR_NOT);
            }
        }
        throw refusal.get();
    }

    private static TypedSpec known(@com.legend.base.Nullable TypedSpec side) {
        return side != null ? side : new TypedMissingCell(KNOWN_OR_NOT);
    }

    /** Whether {@code n} comes to such a read whenever it is worked out, and to nothing that can fail before it: the
     *  read itself, or an argument of a function that works every argument out, after plain reads only; of a choice,
     *  what it asks first. */
    private static boolean always(TypedSpec n) {
        if (RowReads.isLacked(n)) {
            return true;
        }
        if (n instanceof TypedIf choice) {
            return always(choice.condition());
        }
        if (!(n instanceof TypedNativeCall call)) {
            return false;
        }
        if (AND.equals(call.callee().id()) || OR.equals(call.callee().id())) {
            return always(call.args().get(0));
        }
        if (!WORK_OUT_ALL.contains(call.callee().id())) {
            return false;
        }
        for (TypedSpec argument : call.args()) {
            if (always(argument)) {
                return true;
            }
            if (!isRead(argument)) {
                return false;
            }
        }
        return false;
    }

    /** Whether {@code n} is a value as written or a read of one, held to no number of values: nothing that can fail
     *  before what follows it. */
    private static boolean isRead(TypedSpec n) {
        if (n.children().isEmpty()) {
            return true;
        }
        if (!(n instanceof TypedPropertyAccess read) || !isRead(read.source())) {
            return false;
        }
        List<RowReads.Step> path = RowReads.heldAt(read.property());
        return path == null || path.stream().noneMatch(step -> step.one() || step.at() != null);
    }
}
