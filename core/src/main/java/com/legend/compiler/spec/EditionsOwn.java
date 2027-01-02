package com.legend.compiler.spec;

import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.model.FunctionId;

/** The function a node holds where the code's function is one its edition has a function of its own for. */
final class EditionsOwn {

    private EditionsOwn() {
    }

    /** The function {@code a} means in the edition of {@code t}: the edition's own, chosen as any call's is, else
     *  the one the code chose. */
    static FunctionId function(Typer t, Application a) {
        TypedSpec own = t.doorsOwn(new TypedNativeCall(a.chosen(), a.args(), a.out()));
        return own instanceof TypedNativeCall call ? call.callee().id() : a.chosen().id();
    }
}
