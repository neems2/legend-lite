// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.resolver;

import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedNewInstanceCast;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedVariable;
import java.util.List;

/** The small expressions that a query over the source of a set mapped in Pure is written with. */
record SourceExprs(ModelContext ctx) {

    static boolean toOne(TypedSpec n) {
        return n.info().multiplicity() instanceof Multiplicity.Bounded b && b.isToOne();
    }

    static boolean empty(TypedSpec n) {
        return n instanceof TypedCollection c && c.elements().isEmpty()
                || n instanceof com.legend.compiler.spec.typed.TypedCast cast && empty(cast.source());
    }

    static boolean reads(TypedSpec e, String name) {
        return e instanceof TypedVariable v && v.name().equals(name)
                || e.children().stream().anyMatch(k -> reads(k, name));
    }

    static boolean path(TypedSpec n) {
        return n instanceof TypedVariable || n instanceof TypedPropertyAccess pa && path(pa.source())
                || Pipelines.unwrapToOne(n) != n && path(Pipelines.unwrapToOne(n));
    }

    static boolean path(TypedSpec e, String srcVar) {
        TypedSpec n = Pipelines.unwrapToOne(e);
        return n instanceof TypedVariable v && v.name().equals(srcVar)
                || n instanceof TypedPropertyAccess pa && path(pa.source(), srcVar)
                || n instanceof TypedNewInstanceCast c && path(c.source(), srcVar);
    }

    static void conjuncts(TypedSpec n, List<TypedSpec> out) {
        if (n instanceof TypedNativeCall c && Pure.AT_BOOLEAN_AND.contains(c.callee().id())
                && c.args().size() == 2) {
            c.args().forEach(a -> conjuncts(a, out));
        } else {
            out.add(n);
        }
    }

    static TypedLambda over(TypedVariable v, TypedSpec body) {
        return new TypedLambda(List.of(v.name()), List.of(body), ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(v.info().type(), v.info().multiplicity())),
                new Type.Param(body.info().type(), body.info().multiplicity()))));
    }

    static TypedLambda typed(String name, TypedSpec base, List<TypedSpec> body) {
        return new TypedLambda(List.of(name), body, ExprType.one(new Type.FunctionType(
                List.of(new Type.Param(base.info().type(), Multiplicity.Bounded.ONE)),
                new Type.Param(Type.Primitive.BOOLEAN, Multiplicity.Bounded.ONE))));
    }

    static TypedSpec either(TypedSpec when, TypedSpec or) {
        ExprType bool = ExprType.one(Type.Primitive.BOOLEAN);
        return new TypedIf(when, new com.legend.compiler.spec.typed.TypedCBoolean(true, bool),
                java.util.Optional.of(or), bool);
    }

    static TypedSpec either(TypedSpec when, TypedSpec then, TypedSpec or) {
        return new TypedIf(when, then, java.util.Optional.of(or), ExprType.one(Type.Primitive.BOOLEAN));
    }

    /** The error of {@code size} objects where a merge makes one of them. */
    static TypedSpec notOne(String size) {
        return ChainDispatch.typeRaise(com.legend.sql.RaiseKind.SIZE_NOT_MULTIPLICITY, "[1]", size,
                ExprType.one(Type.Primitive.BOOLEAN));
    }

    @com.legend.base.Nullable TypedSpec and(@com.legend.base.Nullable TypedSpec a,
            @com.legend.base.Nullable TypedSpec b) {
        return a == null ? b : b == null ? a : new TypedNativeCall(new Callees(ctx).and(), List.of(a, b),
                ExprType.one(Type.Primitive.BOOLEAN));
    }

    TypedSpec not(TypedSpec a) {
        var fn = new Callees(ctx).bool("not");
        return new TypedNativeCall(fn, List.of(a), ExprType.one(Type.Primitive.BOOLEAN));
    }

    TypedSpec same(TypedSpec a, TypedSpec b) {
        return new TypedNativeCall(java.util.Objects.requireNonNull(new Callees(ctx).equal()), List.of(a, b),
                ExprType.one(Type.Primitive.BOOLEAN));
    }
}
