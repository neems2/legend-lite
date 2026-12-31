// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.sql.OuterReads;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlType;
import com.legend.sql.ValuesFirst;

import java.util.Collections;
import java.util.Set;

/**
 * AN AGGREGATE OVER A JSON MEMBER OF ITS OWN ROWS AND A VALUE OF A ROW AROUND THEM, ITS VALUES FIRST. DuckDB tries
 * {@code ->} as a lambda's arrow before it reads it as a JSON member. An aggregate whose arguments hold one over its
 * own select's rows, beside a column of a row around that select, is then bound to the query around: the statement is
 * refused ("Referenced table not found", or an aggregate nested in another). The select's values become columns of a
 * select of the same rows ({@link ValuesFirst}), where no aggregate holds the arrow. A member read as text is written
 * {@code ->>}, which is no lambda's, and does not count.
 */
final class ArrowsInAggregates extends SqlRewriter {

    private final int[] written = {0};

    @Override
    protected SqlQuery select(SqlSelect s) {
        Set<String> own = OuterReads.aliases(s.from());
        boolean bound = s.projections().stream().anyMatch(p -> boundAround(p.expr(), own))
                || s.having() != null && boundAround(s.having(), own)
                || s.orderBy().stream().anyMatch(k -> boundAround(k.expr(), own));
        if (!bound) {
            return s;
        }
        SqlSelect first = ValuesFirst.of(s, own, "__a" + written[0]);
        if (first == null) {
            return s;
        }
        written[0]++;
        return first;
    }

    /** Whether an aggregate of the select in {@code e} reads a row around the select and holds an arrow over the
     *  select's {@code own} rows. */
    private static boolean boundAround(SqlExpr e, Set<String> own) {
        if (ValuesFirst.ofOtherRows(e)) {
            return false;
        }
        if (ValuesFirst.aggregate(e)) {
            return OuterReads.of(e).stream().anyMatch(a -> !a.equals(OuterReads.UNNAMED) && !own.contains(a))
                    && arrow(e, own);
        }
        return e.children().stream().anyMatch(c -> boundAround(c, own));
    }

    /** Whether {@code e} holds a member read of {@code own} that is written with the one arrow. */
    private static boolean arrow(SqlExpr e, Set<String> own) {
        if (e instanceof SqlExpr.Cast c && !(c.target() instanceof SqlType.Array)
                && c.value() instanceof SqlExpr.Call text && text.fn() == SqlFn.VARIANT_GET) {
            return text.args().stream().anyMatch(a -> arrow(a, own));
        }
        if (e instanceof SqlExpr.Call member && member.fn() == SqlFn.VARIANT_GET
                && !Collections.disjoint(OuterReads.of(member), own)) {
            return true;
        }
        return e.children().stream().anyMatch(c -> arrow(c, own));
    }
}
