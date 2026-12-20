// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.SqlWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * EACH DATE-TIME THE STATEMENT ANSWERS, HELD AS ITS DATABASE ANSWERS ONE (PROPOSED 2026-12-20, awaiting the owner's
 * ruling: docs/designs/2026-12-20-any-database-through-adbc.md, "A date past 2262"). A root column whose slot is a
 * date-time is marked {@link SqlExpr.Reason#ANSWER}, which its dialect writes as the type its answers carry, behind a
 * refusal by name of a value its database holds zoned or as a date ({@code RaiseKind.ANSWER_DATE_TIME_NOT_NAIVE}: never
 * shifted between zones) and of a value with a digit of a second past it ({@code RaiseKind.ANSWER_FRACTION_NOT_KEPT}:
 * S181, refused, never cut): Snowflake's {@code CAST(CASE WHEN NOT IS_TIMESTAMP_NTZ(TO_VARIANT(x)) THEN <raise>
 * WHEN MOD(DATE_PART(NANOSECOND, CAST(x AS TIMESTAMP_NTZ)), 1000) <> 0 THEN <raise> ELSE x END
 * AS TIMESTAMP_NTZ(6))}. Every other dialect refuses the mark by name; none but Snowflake runs this pass.
 *
 * <p>Snowflake's, of six: its {@code TIMESTAMP_NTZ} is of nine digits unless it says otherwise, and its ADBC driver
 * reads one as a 64-bit count of nanoseconds, none past 2262-04-11 -- {@code 9999-12-31}, what an open row of a history
 * table holds, refused or wrapped (measured with the driver's 1.11.0, 2026-12-20). A column of six is a count of
 * microseconds, every year Snowflake holds, and a column of any other scale reaches the driver as six too (it reads a
 * scale of 1, 2, 4, 5, 7 or 8 wrong). JDBC's read is the same SQL's: it answers what the ADBC read answers.
 *
 * <p>Root-only, as {@link RootNumericTypes} is: a date-time inside the statement keeps every digit. A star at the root
 * is spelled as its columns ({@link AnsiSqlRenderer#starred}) where one of them is a date-time; one over a source that
 * declares no columns (a person's raw SQL) is left whole, its date-times as the database holds them.
 */
final class RootInstantsAsAnswered extends SqlRewriter {

    @Override
    public SqlQuery rewriteRoot(SqlQuery q) {
        return switch (q) {
            case SqlSelect s -> held(s);
            case SqlUnion u -> {
                List<SqlQuery> bs = new ArrayList<>();
                u.branches().forEach(b -> bs.add(rewriteRoot(b)));
                yield new SqlUnion(bs, u.all(), u.outputs());
            }
            case SqlWith w -> SqlWith.prepend(w.ctes(), rewriteRoot(w.body()), w.recursive());
        };
    }

    private SqlSelect held(SqlSelect s) {
        Map<String, SqlType> labels = new HashMap<>();
        s.outputs().forEach(o -> labels.put(o.name(), o.type()));
        List<SqlSelect.Projection> ps = new ArrayList<>();
        Map<SqlExpr, SqlExpr> held = new HashMap<>();
        for (SqlSelect.Projection p : s.projections()) {
            for (SqlSelect.Projection each : spelled(s, p)) {
                String name = each.alias() != null ? each.alias() : each.outputName();
                // the slot the plan declares, the statement's own output of that name or the projection's: what the
                // answer is read against (an expression's SQL type alone declares no date-time)
                SqlType label = name != null && labels.containsKey(name) ? labels.get(name)
                        : each.out() != null ? each.out().type() : null;
                // (a projection that IS a raise answers no value: its dialect types it as its column, Snowflake's
                // projectionValue)
                if (label != SqlType.Scalar.TIMESTAMP || name == null || answered(each.expr())
                        || each.expr() instanceof SqlExpr.Call call && call.fn() == SqlFn.ERROR) {
                    ps.add(each);
                    continue;
                }
                SqlExpr x = each.expr();
                SqlExpr c = new SqlExpr.Cast(x, SqlType.Scalar.TIMESTAMP, SqlExpr.Reason.ANSWER);
                ps.add(new SqlSelect.Projection(c, name, each.out()));
                held.put(x, c);
            }
        }
        if (held.isEmpty()) {
            return s;
        }
        // a DISTINCT select orders by its select list's expressions only (RootNumericTypes' rule): a key that was a held
        // column's expression is the held one now, whose order is the same (the cast changes no value it lets through)
        List<SqlSelect.SortKey> order = s.orderBy();
        if (s.distinct()) {
            order = new ArrayList<>();
            for (SqlSelect.SortKey k : s.orderBy()) {
                SqlExpr c = held.get(k.expr());
                order.add(c == null ? k : new SqlSelect.SortKey(c, k.ascending(), k.nullOrder(), k.outputName()));
            }
        }
        return new SqlSelect(ps, s.distinct(), s.from(), s.where(), s.groupBy(), s.having(), s.qualify(), order,
                s.limit(), s.offset(), s.outputs());
    }

    /** {@code p}, or the columns a star passes through where one of them is a date-time (each labeled, as the root's
     *  labels spell them later); a star over a source that declares no columns is kept whole. */
    private static List<SqlSelect.Projection> spelled(SqlSelect s, SqlSelect.Projection p) {
        List<SqlSelect.Projection> spelled = new ArrayList<>();
        boolean whole = p.expr() instanceof SqlExpr.Star st
                ? AnsiSqlRenderer.starred(s.from(), st.table(), List.of(), false, spelled)
                : p.expr() instanceof SqlExpr.StarExcept se
                        && AnsiSqlRenderer.starred(s.from(), se.table(), se.except(), false, spelled);
        if (!whole || spelled.stream().map(SqlSelect.Projection::out)
                .noneMatch(o -> o != null && o.type() == SqlType.Scalar.TIMESTAMP)) {
            return List.of(p);
        }
        return spelled;
    }

    /** Whether {@code x} is held so already. */
    private static boolean answered(SqlExpr x) {
        return x instanceof SqlExpr.Cast c && c.reason() == SqlExpr.Reason.ANSWER;
    }
}
