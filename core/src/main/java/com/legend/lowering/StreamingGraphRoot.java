// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The STREAMING graph-root form ({@code Lowerer#withStreamingGraphRoot}):
 * one {@code json_object} per JDBC row instead of a single
 * {@code json_group_array} row, ordered by the SAME keys the aggregate
 * would have used (the agg's desc flag inverts ascending) — a streaming
 * executor concatenates rows in O(one row) memory. Nested serializes keep
 * aggregating inside each row.
 */
final class StreamingGraphRoot {

    private StreamingGraphRoot() {
    }

    static SqlSelect select(SqlSelect envelope, SqlExpr obj,
            List<SqlExpr.JsonArrayAgg.Key> okeys) {
        List<SqlSelect.SortKey> order = new ArrayList<>(okeys.size());
        for (SqlExpr.JsonArrayAgg.Key k : okeys) {
            order.add(k.desc() ? SqlSelect.SortKey.desc(k.expr())
                    : SqlSelect.SortKey.asc(k.expr()));
        }
        SqlSelect s = envelope.withProjections(
                List.of(new SqlSelect.Projection(obj, "result",
                        new OutputCol("result",
                                PureSql.type(Type.Primitive.STRING),
                                false))));
        return new SqlSelect(s.projections(), s.distinct(), s.from(),
                s.where(), s.groupBy(), s.having(), s.qualify(), order,
                s.limit(), s.offset(), s.outputs());
    }

    /** One object a row, a column beside it for each of {@code keys}: null where no column of the rows is that key. */
    static SqlSelect keyed(SqlSelect envelope, SqlExpr obj, List<TypedFuncCol> keys, Map<String, SqlExpr> found,
            Function<Type, SqlType> sqlTypeOf) {
        List<SqlSelect.Projection> out = new ArrayList<>(keys.size() + 1);
        out.add(new SqlSelect.Projection(obj, "result", new OutputCol("result", SqlType.Scalar.JSON, false)));
        for (TypedFuncCol k : keys) {
            SqlType type = sqlTypeOf.apply(k.fn().functionType().result().type());
            SqlExpr key = found.get(k.name());
            out.add(new SqlSelect.Projection(key == null ? new SqlExpr.Cast(new SqlExpr.NullLit(), type,
                    SqlExpr.Reason.DECLARED) : key, k.name(), new OutputCol(k.name(), type, true)));
        }
        return envelope.withProjections(out);
    }
}
