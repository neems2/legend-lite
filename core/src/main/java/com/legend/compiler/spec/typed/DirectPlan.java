// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.compiler.spec.typed;

import java.util.List;

/**
 * SPIKE C, not for merge: what a class query reads of its mapping, handed to the plan as facts: the class's own rows,
 * one hop for each association it reads through, and each column's value as the mapping writes it. No relation tree
 * is built of them.
 */
public final class DirectPlan {
    /** An association read through: the rows it leads to, and the mapping's condition between the two rows. */
    public record Hop(int from, TypedSpec pipeline, TypedLambda condition, boolean reverse) {
    }

    /** A column of the answer: the mapping's value for the property, over a row of {@code row} (0 the class's own). */
    public record Col(String name, int row, String rowVar, TypedSpec value) {
    }

    /** {@code filter}: the query's own condition over an object of the class, its properties read as {@code values}
     *  gives them over a row of {@code rowVar}. */
    public record ClassPlan(TypedSpec base, String rowVar, java.util.Map<String, TypedSpec> values,
            @com.legend.base.Nullable TypedLambda filter, List<Hop> hops, List<Col> cols,
            @com.legend.base.Nullable TypedSort sort, @com.legend.base.Nullable TypedLimit limit) {
    }

    private static final ThreadLocal<ClassPlan> HANDED = new ThreadLocal<>();
    public static final boolean ON = System.getProperty("legend.planroad.direct") != null;
    /** Time spent, in nanoseconds: 0 the stage as it is, 1 the facts read directly. */
    public static final long[] NANOS = new long[2];
    public static final int[] COUNT = new int[2];
    /** Time spent making the plan, in nanoseconds: 0 from the stage's tree, 1 from the facts. */
    public static final long[] LOWER = new long[2];

    private DirectPlan() {
    }

    public static void hand(@com.legend.base.Nullable ClassPlan plan) {
        if (plan == null) {
            HANDED.remove();
        } else {
            HANDED.set(plan);
        }
    }

    /** The facts handed for the statement being lowered, taken: null where there are none. */
    public static @com.legend.base.Nullable ClassPlan take() {
        ClassPlan p = HANDED.get();
        HANDED.remove();
        return p;
    }
}
