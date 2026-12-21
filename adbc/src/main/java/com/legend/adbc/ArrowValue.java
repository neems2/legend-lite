// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import com.legend.base.Nullable;
import java.math.BigDecimal;
import java.util.List;

/** A parameter's value, as the Arrow type it is bound as ({@link AdbcStatement#bind}). */
public sealed interface ArrowValue {

    /** A value of one of the kinds a parameter takes, or null for a null of that kind. */
    record One(Type type, @Nullable Object value) implements ArrowValue {
        public One {
            if (value != null && !type.holds.isInstance(value)) {
                throw new IllegalArgumentException("a parameter bound as " + type + " is given a "
                        + value.getClass().getSimpleName());
            }
        }
    }

    /** A null of no kind: the database gives it the type its place asks for. {@code planned}: its type's name as its plan
     *  writes it, for a database that cannot tell one from the place ({@code ? IS NULL}); no driver is sent it unasked. */
    record None(String planned) implements ArrowValue {
    }

    /** A list of values of one kind, a null among them null. */
    record Many(Type element, List<? extends @Nullable Object> values) implements ArrowValue {
        public Many {
            values = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(values));
            for (Object v : values) {
                if (v != null && !element.holds.isInstance(v)) {
                    throw new IllegalArgumentException("a list of " + element + " is given a "
                            + v.getClass().getSimpleName());
                }
            }
        }
    }

    /** The kinds of a parameter, each with the Java type its value is given as. */
    enum Type {
        BOOLEAN("b", Boolean.class),
        INT64("l", Long.class),
        FLOAT64("g", Double.class),
        TEXT("u", String.class),
        /** Days since 1970-01-01. */
        DATE("tdD", Integer.class),
        /** Microseconds since 1970-01-01 00:00, of no zone. */
        TIMESTAMP("tsu:", Long.class),
        /** A 128-bit decimal of the value's own digits and scale. */
        DECIMAL("d:", BigDecimal.class);

        final String format;
        final Class<?> holds;

        Type(String format, Class<?> holds) {
            this.format = format;
            this.holds = holds;
        }
    }
}
