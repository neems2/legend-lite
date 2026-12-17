// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.error;

/**
 * A call to a function nothing defines: no function of its name in the native or user catalog, at any arity. In code
 * the user wrote as Pure it is a compile error like any other the typer raises. In a mapping's or a store's code it is
 * refused where a query uses it, as not supported, never when the model is compiled, since it may be a function lite
 * lacks ({@code transpose}, in legend-engine's own mappings): the user's ruling of 2026-12-17, "Agree with six as
 * recommended" (register relational-mapping-type-at-compile; the normalizer on demand, step 2b).
 */
public final class UnknownFunctionException extends TypeInferenceException {

    public UnknownFunctionException(String message) {
        super(message);
    }

    /** Whether {@code error}, or an error it frames, is a call to a function nothing defines. */
    public static boolean in(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof UnknownFunctionException) {
                return true;
            }
        }
        return false;
    }
}
