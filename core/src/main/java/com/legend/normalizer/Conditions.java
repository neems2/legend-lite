// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.normalizer;

import com.legend.base.Nullable;
import com.legend.model.ComparisonOp;
import com.legend.model.LogicalOp;
import com.legend.model.RelationalOperation;
import com.legend.model.SetCondition;
import com.legend.protocol.spec.ValueSpecification;
import com.legend.protocol.spec.Variable;
import java.util.List;
import java.util.Map;

/**
 * A relational condition as a set's record holds it ({@link SetCondition}), where it is one: the reading
 * {@link RelOpTranslator#translate} writes as Pure, said as structure.
 */
final class Conditions {

    private Conditions() {
    }

    /**
     * {@code op} over the lambda's {@code parameters}, each table's rows in {@code scope} as the translator reads
     * them; null where the condition holds anything but equalities of a parameter's own columns and text literals.
     */
    static @Nullable SetCondition of(RelationalOperation op, Map<String, ValueSpecification> scope,
            @Nullable ValueSpecification target, @Nullable Variable rowBind, List<Variable> parameters) {
        return switch (op) {
            case RelationalOperation.Group g -> of(g.inner(), scope, target, rowBind, parameters);
            case RelationalOperation.BooleanOp bo -> {
                SetCondition left = of(bo.left(), scope, target, rowBind, parameters);
                SetCondition right = left == null ? null : of(bo.right(), scope, target, rowBind, parameters);
                yield left == null || right == null ? null
                        : bo.op() == LogicalOp.AND ? new SetCondition.And(left, right)
                                : new SetCondition.Or(left, right);
            }
            case RelationalOperation.Comparison cmp when cmp.op() == ComparisonOp.EQ -> {
                SetCondition.Value left = value(cmp.left(), scope, target, rowBind, parameters);
                SetCondition.Value right = left == null ? null
                        : value(cmp.right(), scope, target, rowBind, parameters);
                yield left == null || right == null ? null : new SetCondition.Equal(left, right);
            }
            default -> null;
        };
    }

    private static SetCondition.@Nullable Value value(RelationalOperation op, Map<String, ValueSpecification> scope,
            @Nullable ValueSpecification target, @Nullable Variable rowBind, List<Variable> parameters) {
        // a column is trusted to hold one value wherever the translator reads it as an SQL scalar
        boolean one = target == null || rowBind != null;
        return switch (op) {
            case RelationalOperation.ColumnRef ref -> {
                int of = parameter(scope.get(MappingNormalizer.canonicalTable(ref.table())), parameters);
                yield of < 0 ? null : new SetCondition.Column(of, ref.column(), one);
            }
            case RelationalOperation.TargetColumnRef ref -> {
                int of = parameter(target, parameters);
                yield of < 0 ? null : new SetCondition.Column(of, ref.column(), one);
            }
            case RelationalOperation.Literal lit when lit.value() instanceof String text ->
                    new SetCondition.Text(text);
            default -> null;
        };
    }

    /** Which parameter {@code rows} is, itself and nothing read through it; -1 for anything else. */
    private static int parameter(@Nullable ValueSpecification rows, List<Variable> parameters) {
        for (int i = 0; i < parameters.size(); i++) {
            if (parameters.get(i) == rows) {
                return i;
            }
        }
        return -1;
    }
}
