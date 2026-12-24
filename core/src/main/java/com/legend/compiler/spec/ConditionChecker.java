// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.builtin.Pure;
import com.legend.compiler.element.TypedFunction;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Multiplicity;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCString;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.model.NativeFunctionDefinition;
import com.legend.model.SetCondition;
import java.util.List;

/**
 * A condition of a relational set's rows typed from the set's record ({@link SetCondition}): the calls the general
 * typing reaches for the condition's Pure, each made as the generic call makes it ({@link Overloads#applied}), with
 * no reading of that Pure. Null wherever the record's reading is not the whole of it (a parameter that is not one
 * row of a relation, a column its row does not declare): the Pure is typed then.
 */
final class ConditionChecker {

    private ConditionChecker() {
    }

    static @Nullable TypedSpec check(Typer t, Overloads calls, SetCondition condition, List<String> names,
            List<Type.Param> parameters, Env env) {
        return switch (condition) {
            case SetCondition.Equal equal -> {
                TypedSpec left = value(t, equal.left(), names, parameters);
                TypedSpec right = left == null ? null : value(t, equal.right(), names, parameters);
                yield left == null || right == null ? null
                        : call(t, calls, Pure.EQUAL__ANY_MANY__ANY_MANY, left, right, env);
            }
            case SetCondition.And and -> both(t, calls, Pure.AND__BOOLEAN_1__BOOLEAN_1, and.left(), and.right(),
                    names, parameters, env);
            case SetCondition.Or or -> both(t, calls, Pure.OR__BOOLEAN_1__BOOLEAN_1, or.left(), or.right(),
                    names, parameters, env);
        };
    }

    private static @Nullable TypedSpec both(Typer t, Overloads calls, NativeFunctionDefinition function,
            SetCondition left, SetCondition right, List<String> names, List<Type.Param> parameters, Env env) {
        TypedSpec first = check(t, calls, left, names, parameters, env);
        TypedSpec second = first == null ? null : check(t, calls, right, names, parameters, env);
        return first == null || second == null ? null : call(t, calls, function, first, second, env);
    }

    private static TypedSpec call(Typer t, Overloads calls, NativeFunctionDefinition function, TypedSpec left,
            TypedSpec right, Env env) {
        TypedFunction chosen = CallNodes.platformFunction(t.model(), function);
        return calls.applied(chosen, List.of(left, right),
                new ExprType(chosen.returnType(), chosen.returnMultiplicity()), null, env);
    }

    private static @Nullable TypedSpec value(Typer t, SetCondition.Value value, List<String> names,
            List<Type.Param> parameters) {
        return switch (value) {
            case SetCondition.Column column -> {
                Type.Param of = parameters.get(column.of());
                yield of.type() instanceof Type.RelationType row && Multiplicity.Bounded.ONE.equals(of.multiplicity())
                        ? t.declaredColumn(names.get(column.of()), row, column.name(), column.one()) : null;
            }
            case SetCondition.Text text -> new TypedCString(text.value(), ExprType.one(Type.Primitive.STRING));
        };
    }
}
