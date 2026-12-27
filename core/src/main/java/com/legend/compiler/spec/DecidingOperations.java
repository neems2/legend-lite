// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCBoolean;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.protocol.spec.ValueSpecification;

import java.util.List;
import java.util.Map;

/** The operations that type nothing ({@link Operations#deciding()}): every value is one placeholder, and a construction's
 *  properties are all written. */
final class DecidingOperations extends Operations {

    static final DecidingOperations ONE = new DecidingOperations();

    /** What stands for every value; nothing reads it. */
    private static final TypedSpec SOME = new TypedCBoolean(true, ExprType.one(Type.Primitive.BOOLEAN));

    private DecidingOperations() {
    }

    @Override
    public TypedSpec text(String value) {
        return SOME;
    }

    @Override
    public TypedSpec whole(Number value) {
        return SOME;
    }

    @Override
    public TypedSpec real(double value) {
        return SOME;
    }

    @Override
    public TypedSpec truth(boolean value) {
        return SOME;
    }

    @Override
    public TypedSpec enumValue(String enumeration, String value) {
        return SOME;
    }

    @Override
    public TypedSpec many(List<TypedSpec> values) {
        return SOME;
    }

    @Override
    public TypedSpec classOf(String classFqn) {
        return SOME;
    }

    @Override
    public TypedSpec type(String name) {
        return SOME;
    }

    @Override
    public TypedSpec written(ValueSpecification code, List<TypedSpec> variables) {
        return SOME;
    }

    @Override
    public TypedSpec standing(ValueSpecification code, Map<String, Standing> names) {
        return SOME;
    }

    @Override
    public TypedSpec parameter(String name) {
        return SOME;
    }

    @Override
    public TypedSpec oneOf(String name, TypedSpec values) {
        return SOME;
    }

    @Override
    public TypedSpec groupOf(String name, TypedSpec value) {
        return SOME;
    }

    @Override
    public TypedSpec read(TypedSpec of, String name) {
        return SOME;
    }

    @Override
    public TypedSpec trusted(TypedSpec value) {
        return SOME;
    }

    @Override
    public TypedSpec call(String function, List<String> referents, List<TypedSpec> args) {
        return SOME;
    }

    @Override
    public TypedSpec handed(String className, TypedSpec value, String setId, @Nullable Handoff handoff) {
        return SOME;
    }

    @Override
    public TypedSpec either(TypedSpec condition, TypedSpec then, TypedSpec otherwise) {
        return SOME;
    }

    @Override
    public TypedSpec after(List<TypedSpec> failures, TypedSpec value) {
        return SOME;
    }

    @Override
    public TypedSpec table(String store, String table) {
        return SOME;
    }

    @Override
    public TypedSpec filter(TypedSpec rows, Function condition) {
        return SOME;
    }

    @Override
    public TypedSpec map(TypedSpec values, Function each) {
        return SOME;
    }

    @Override
    public TypedSpec project(TypedSpec rows, List<Column> columns) {
        return SOME;
    }

    @Override
    public TypedSpec extend(TypedSpec rows, List<Column> columns) {
        return SOME;
    }

    @Override
    public TypedSpec select(TypedSpec rows, List<String> columns) {
        return SOME;
    }

    @Override
    public TypedSpec distinct(TypedSpec rows) {
        return SOME;
    }

    @Override
    public TypedSpec distinct(TypedSpec rows, List<String> columns) {
        return SOME;
    }

    @Override
    public TypedSpec groupBy(TypedSpec rows, List<Column> keys, List<Column> aggregates) {
        return SOME;
    }

    @Override
    public TypedSpec aggregate(TypedSpec rows, List<Column> aggregates) {
        return SOME;
    }

    @Override
    public TypedSpec joinSlot(TypedSpec rows, String slot, @Nullable String frame, TypedSpec target,
            Function condition) {
        return SOME;
    }

    @Override
    public TypedSpec navigate(TypedSpec rows, String slot, @Nullable String frame, TypedSpec extent, TypedSpec target,
            Function condition, @Nullable String setId) {
        return SOME;
    }

    @Override
    public TypedSpec navigate(TypedSpec rows, String slot, @Nullable String frame, TypedSpec extent,
            List<Route> routes) {
        return SOME;
    }

    @Override
    public TypedSpec associated(TypedSpec source, TypedSpec target, TypedSpec sourceRows, TypedSpec targetRows,
            Function condition) {
        return SOME;
    }

    @Override
    public TypedSpec instance(String classFqn, List<Line> lines) {
        for (Line line : lines) {
            if (line.value() != null) {
                line.value().written();
            }
        }
        return SOME;
    }

    @Override
    public TypedSpec instances(TypedSpec rows, TypedSpec row, String classFqn, List<Line> lines) {
        return instance(classFqn, lines);
    }
}
