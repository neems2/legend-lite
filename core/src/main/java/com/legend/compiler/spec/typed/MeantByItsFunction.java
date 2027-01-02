package com.legend.compiler.spec.typed;

import com.legend.model.FunctionId;

/**
 * A step that means what the function it holds does: an edition's own function where the edition's code wrote it, and
 * Pure's own outside a store query.
 */
public sealed interface MeantByItsFunction permits TypedGroupBy, TypedProject, TypedSlice {

    /** The function this step means. */
    FunctionId function();

    /** This step, meaning {@code function}. */
    TypedSpec meaning(FunctionId function);
}
