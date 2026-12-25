// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import static com.legend.resolver.SourceExprs.conjuncts;
import static com.legend.resolver.SourceExprs.over;

import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** The class of an object a JSON record holds, which its {@code @type} says: a test of it, and a cast. */
final class ObjectClass {

    private final ModelContext ctx;
    private final IntSupplier fresh;
    /** What is known to hold where a value is written. */
    private final Deque<TypedSpec> known = new ArrayDeque<>();

    ObjectClass(ModelContext ctx, IntSupplier fresh) {
        this.ctx = ctx;
        this.fresh = fresh;
    }

    /** What {@code write} writes where {@code condition} holds. */
    <T> T where(TypedSpec condition, Supplier<T> write) {
        List<TypedSpec> holds = new ArrayList<>();
        conjuncts(condition, holds);
        holds.forEach(known::push);
        try {
            return write.get();
        } finally {
            holds.forEach(h -> known.pop());
        }
    }

    /** Whether {@code object} is of class {@code fqn}: what its {@code @type} says. */
    TypedSpec isA(TypedSpec object, String fqn) {
        String is = ((Type.ClassType) java.util.Objects.requireNonNull(Type.asClassType(object.info().type()))).fqn();
        ExprType bool = ExprType.one(Type.Primitive.BOOLEAN);
        if (fqn.equals(com.legend.compiler.element.type.PlatformTypes.ANY) || is.equals(fqn)
                || ctx.isSubtype(is, fqn)) {
            return new com.legend.compiler.spec.typed.TypedCBoolean(true, bool);
        }
        if (!ctx.isSubtype(fqn, is)) {
            return new com.legend.compiler.spec.typed.TypedCBoolean(false, bool);
        }
        return new TypedNativeCall(new Callees(ctx).isNotEmpty(), List.of(new TypedPropertyAccess(
                Pipelines.unwrapToOne(object), JsonSourceFrame.isA(fqn), new ExprType(Type.Primitive.STRING, Multiplicity.Bounded.ZERO_ONE))), bool);
    }

    /** {@code objects} as objects of {@code as}: one that is not raises, but where a test before says each is. */
    TypedSpec cast(TypedSpec objects, Type.ClassType as) {
        ExprType now = new ExprType(as, objects.info().multiplicity());
        TypedSpec is = isA(objects, as.fqn());
        if (is instanceof com.legend.compiler.spec.typed.TypedCBoolean b) {
            return b.value() ? objects : objects.withInfo(now);
        }
        if (known.contains(is) || Pipelines.unwrapToOne(objects) instanceof TypedFilter f && kept(f, as.fqn())) {
            return objects.withInfo(now);
        }
        TypedVariable w = new TypedVariable("_w" + fresh.getAsInt(), ExprType.one(objects.info().type()));
        ExprType bool = ExprType.one(Type.Primitive.BOOLEAN);
        TypedSpec or = ChainDispatch.typeRaise(com.legend.sql.RaiseKind.CAST_IMPOSSIBLE,
                com.legend.error.ErrorKind.COMPUTED, as.fqn().substring(as.fqn().lastIndexOf(':') + 1), bool);
        return new TypedFilter(objects, over(w, new TypedIf(isA(w, as.fqn()),
                new com.legend.compiler.spec.typed.TypedCBoolean(true, bool), java.util.Optional.of(or), bool)), now,
                TypedFilter.Stamp.NONE);
    }

    /** Whether {@code f} keeps objects of class {@code fqn} only. */
    private boolean kept(TypedFilter f, String fqn) {
        List<TypedSpec> each = new ArrayList<>();
        conjuncts(f.predicate().body().get(0), each);
        TypedVariable v = new TypedVariable(f.predicate().parameters().get(0), ExprType.one(f.source().info().type()));
        return each.contains(isA(v, fqn)) || f.source() instanceof TypedFilter g && kept(g, fqn);
    }
}
