// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.model;

import java.util.Objects;

/**
 * A condition of a relational set's rows as its record holds it, where it compares columns and literals by equality
 * and joins such comparisons by {@code and} and {@code or}: what the type-checker types without reading the
 * condition's Pure. Any other condition has no record and is typed from its Pure.
 */
public sealed interface SetCondition {

    /** A value a comparison reads. */
    sealed interface Value {
    }

    /** The column {@code name} of the condition's parameter at {@code of}; {@code one}: trusted to hold one value. */
    record Column(int of, String name, boolean one) implements Value {
        public Column {
            Objects.requireNonNull(name, "name");
        }
    }

    /** A text literal. */
    record Text(String value) implements Value {
        public Text {
            Objects.requireNonNull(value, "value");
        }
    }

    record Equal(Value left, Value right) implements SetCondition {
    }

    record And(SetCondition left, SetCondition right) implements SetCondition {
    }

    record Or(SetCondition left, SetCondition right) implements SetCondition {
    }
}
