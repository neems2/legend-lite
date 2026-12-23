// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.sql.OuterReads;
import com.legend.sql.OutputCol;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlAgg;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlTyping;
import com.legend.sql.TypeFact;

import java.util.List;

/**
 * A VALUE LOOKED UP FOR THE ROW AROUND IT, as an aggregate. Snowflake and Databricks answer a subquery that reads the row
 * around it only where an aggregate makes it one row ("Unsupported subquery type cannot be evaluated"; "Correlated scalar
 * subqueries must be aggregated to return at most one row"). So the subquery counts its rows: it is the one row's value,
 * and a second row raises, as it does in a subquery that reads no row around it.
 *
 * <p>What no row looks up raises nothing, however many rows it has. Snowflake judges the count once the answers have met
 * their rows. Databricks may work an answer out for a key no row has, so there the subquery only says that it has no one
 * value, and what raises stands outside it.
 *
 * <p>Left as they are, and refused as before: a value itself worked out from the row around it, whose aggregate Snowflake
 * fails on, and rows grouped, sorted or cut.
 */
final class RowLookupsAsAggregates extends SqlRewriter {

    private static final String VALUE = "value";

    /** Whether the database works an answer out only for a row that asks. */
    private final boolean onlyAsked;

    RowLookupsAsAggregates(boolean onlyAsked) {
        this.onlyAsked = onlyAsked;
    }

    @Override
    protected SqlExpr expr(SqlExpr e) {
        if (!(e instanceof SqlExpr.ScalarSubquery one) || !(one.type() instanceof TypeFact.Typed t)
                || !(one.subquery() instanceof SqlSelect s) || oneRow(s) || !valueOfEachRow(s) || !OuterReads.in(s)) {
            return e;
        }
        SqlExpr value = s.projections().getFirst().expr();
        SqlExpr count = aggregate(SqlAgg.Fn.COUNT, s.distinct() ? List.of(value) : List.of(), s.distinct());
        SqlExpr several = aboveOne(count);
        if (s.distinct()) {
            // an empty value is one of the distinct ones, and COUNT passes over it
            several = SqlExpr.Call.of(SqlFn.OR, several, aboveOne(aggregate(SqlAgg.Fn.COUNT,
                    List.of(SqlExpr.Call.of(SqlFn.IS_NULL, value)), true)));
        }
        if (onlyAsked) {
            return over(s, either(several, raise(count), kept(value)), t.type());
        }
        // inside a struct, for the one value may be empty too
        SqlExpr held = new SqlExpr.StructLit(List.of(new SqlExpr.StructLit.Field(VALUE, any(value), t.type())));
        SqlType struct = new SqlType.Struct(List.of(new SqlType.Struct.Field(VALUE, t.type())));
        // how many rows there are is not asked again: the lookups inside this one would double at each level
        SqlExpr notAsked = new SqlExpr.Cast(new SqlExpr.NullLit(), SqlType.Scalar.BIGINT, SqlExpr.Reason.RAISE);
        return new SqlExpr.StructGet(SqlExpr.Call.of(SqlFn.COALESCE, over(s, either(several, new SqlExpr.NullLit(), held),
                struct), raise(notAsked)), VALUE);
    }

    /** The one row's {@code value}. Snowflake takes a key's rows for none where any aggregate of theirs is empty, so a value
     *  that may be empty is held in a list of its own, which is not. */
    private static SqlExpr kept(SqlExpr value) {
        return value.type() instanceof TypeFact.Typed v && !v.nullable() ? any(value)
                : SqlExpr.Call.of(SqlFn.LIST_AT, any(new SqlExpr.ArrayLit(List.of(value))), new SqlExpr.IntLit(1));
    }

    private static SqlExpr any(SqlExpr value) {
        return aggregate(SqlAgg.Fn.ANY_VALUE, List.of(value), false);
    }

    /** {@code e}, an aggregate of the rows {@code s} keeps. */
    private static SqlExpr over(SqlSelect s, SqlExpr e, SqlType type) {
        return new SqlExpr.ScalarSubquery(new SqlSelect(
                List.of(new SqlSelect.Projection(e, VALUE, new OutputCol(VALUE, type, true))), false, s.from(), s.where(),
                List.of(), null, null, List.of(), null, null, List.of()));
    }

    private static SqlExpr either(SqlExpr when, SqlExpr then, SqlExpr otherwise) {
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(when, then)), otherwise, SqlExpr.Reason.RAISE);
    }

    private static SqlExpr raise(SqlExpr size) {
        return SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(RaiseKind.SIZE_NOT_MULTIPLICITY,
                List.of(new SqlExpr.StringLit("[1]"), size)));
    }

    private static SqlExpr aggregate(SqlAgg.Fn fn, List<SqlExpr> args, boolean distinct) {
        return new SqlAgg.Reducer(fn, args, distinct, List.of());
    }

    private static SqlExpr aboveOne(SqlExpr count) {
        return SqlExpr.Call.of(SqlFn.GREATER, count, new SqlExpr.IntLit(1));
    }

    /** Whether {@code q} is one row whatever it reads: an aggregate, or a value of no rows. */
    private static boolean oneRow(SqlQuery q) {
        return SqlTyping.oneRowAggregate(q) || q instanceof SqlSelect s && s.where() == null
                && (s.from() instanceof SqlSource.Dual
                        || s.from() instanceof SqlSource.Subselect below && oneRow(below.inner()));
    }

    /** Whether {@code s} answers a value of each row it keeps, worked out from that row alone. */
    private static boolean valueOfEachRow(SqlSelect s) {
        if (s.projections().size() != 1 || !s.groupBy().isEmpty() || s.having() != null || s.qualify() != null
                || !s.orderBy().isEmpty() || s.limit() != null || s.offset() != null) {
            return false;
        }
        SqlExpr value = s.projections().getFirst().expr();
        return !(value instanceof SqlExpr.Star) && !(value instanceof SqlExpr.StarExcept)
                && !SelectMerge.levelled(value) && !OuterReads.in(value, s.from());
    }
}
