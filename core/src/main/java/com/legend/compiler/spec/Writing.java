// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.model.FunctionBody;

/**
 * The body of a function the normalizer generates: what writes it, each time it is asked, given the operations to write it
 * with. The type-checker asks where it compiles the function, so a function is written and typed in one walk, and one
 * nothing compiles is not written.
 */
@FunctionalInterface
public interface Writing extends FunctionBody.Generated {

    /** The function's value, over its parameters ({@link Operations#parameter}). */
    TypedSpec written(Operations w);

    /** Raises what lite cannot write of the function, a gap of its own or the model's error; nothing is typed. */
    default void decide() {
        written(Operations.deciding());
    }
}
