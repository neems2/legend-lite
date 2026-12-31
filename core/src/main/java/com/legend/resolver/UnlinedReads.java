// Copyright 2026 Legend Lite contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.resolver;

import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCBoolean;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedMissingCell;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.model.FunctionId;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * A constraint that reads a property its class requires and its set gives no line ({@link RowReads#lacks}). A
 * constraint is worked out for each object, and one that cannot be is a defect of that object, so such a read fails
 * the constraint only where the constraint comes to it: a side of {@code ||}, {@code &&} or {@code if} that is not
 * reached is not read. Which sides are reached is the rows' to say; that a read has no line is the mapping's, known
 * here.
 */
final class UnlinedReads {
    private static final FunctionId AND = FunctionId.of(Pure.AND__BOOLEAN_1__BOOLEAN_1);
    private static final FunctionId OR = FunctionId.of(Pure.OR__BOOLEAN_1__BOOLEAN_1);
    private static final ExprType KNOWN_OR_NOT = new ExprType(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ZERO_ONE);

    private UnlinedReads() {
    }

    /**
     * {@code rule}, a constraint's test, with no such read left in it: null where it comes to one whatever the row,
     * else a test that has no value for the rows where it comes to one. Each part of the rule is written once; a
     * rule that this cannot be said of so is refused with {@code refusal}.
     */
    static @com.legend.base.Nullable TypedSpec settled(TypedSpec rule, Supplier<RuntimeException> refusal) {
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

    /** Whether {@code n} comes to such a read whenever it is worked out: one that is in no side that may be passed
     *  over, and in no function that may not be called. */
    private static boolean always(TypedSpec n) {
        if (n instanceof TypedLambda) {
            return false;
        }
        if (n instanceof TypedIf choice) {
            return always(choice.condition());
        }
        if (n instanceof TypedNativeCall call && (AND.equals(call.callee().id()) || OR.equals(call.callee().id()))) {
            return always(call.args().get(0));
        }
        return RowReads.isLacked(n) || n.children().stream().anyMatch(UnlinedReads::always);
    }
}
