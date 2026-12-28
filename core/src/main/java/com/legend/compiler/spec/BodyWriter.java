// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.model.FunctionBody;

/**
 * The body of a function lite writes itself: what writes it. The type-checker runs it where it compiles the function
 * ({@link SpecCompiler#compile}), so a function nothing compiles is not written.
 */
@FunctionalInterface
public interface BodyWriter extends FunctionBody.Generated {

    /** The body, written with {@code b}. Raises what lite cannot write, and what the load met where the body reads
     *  it. */
    FunctionBody write(BodyBuilder b);
}
