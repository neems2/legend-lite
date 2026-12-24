package com.legend.compiler.spec;

import com.legend.builtin.Pure;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.protocol.spec.AppliedFunction;
import java.util.List;

/** SCRATCH SPIKE, never committed: a call of a few natives typed without the probes and the search for an overload. */
@SuppressWarnings("NullAway")
final class SpikeFast {
    static final Multiplicity ONE = Multiplicity.Bounded.ONE;
    static final ExprType BOOL = new ExprType(Type.Primitive.BOOLEAN, ONE);

    final Typer t;
    final ModelContext ctx;
    final TypedFunction trustOne, equal, and, or, not, typeAs;

    SpikeFast(Typer t, ModelContext ctx) {
        this.t = t;
        this.ctx = ctx;
        trustOne = SpikeDirect.fn(ctx, Pure.Lite.TRUST_ONE, 1);
        equal = SpikeDirect.fn(ctx, SpikeDirect.EQUAL, 2);
        and = SpikeDirect.fn(ctx, SpikeDirect.AND, 2);
        or = SpikeDirect.fn(ctx, SpikeDirect.OR, 2);
        not = SpikeDirect.fn(ctx, SpikeDirect.NOT, 1);
        typeAs = SpikeDirect.fn(ctx, Pure.Lite.TYPE_AS_DECLARED, 2);
    }

    TypedSpec call(AppliedFunction af, Env env) {
        String f = af.function();
        int n = af.parameters().size();
        if (n == 1 && f.equals(Pure.Lite.TRUST_ONE)) {
            TypedSpec x = t.synth(af.parameters().get(0), env);
            return new TypedNativeCall(trustOne, List.of(x), new ExprType(x.info().type(), ONE), af.pos());
        }
        if (n == 2 && f.equals(SpikeDirect.EQUAL)) {
            List<TypedSpec> args = List.of(t.synth(af.parameters().get(0), env), t.synth(af.parameters().get(1), env));
            TypedSpec call = CallNodes.mint(ctx.implementations(), equal, args, BOOL, af.pos());
            return t.compared(call, equal, args, af.pos());
        }
        if (n == 3 && f.equals(SpikeDirect.IF)) {
            return IfChecker.check(t, af, env);
        }
        if (n == 2 && f.equals(Pure.Lite.TYPE_AS_DECLARED)) {
            TypedSpec x = t.synth(af.parameters().get(0), env);
            if (t.synth(af.parameters().get(1), env) instanceof TypedTypeRef tr) {
                return new TypedNativeCall(typeAs, List.of(x), new ExprType(tr.target(), x.info().multiplicity()));
            }
        }
        return null;
    }
}
