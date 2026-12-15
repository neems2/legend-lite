// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlType;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link KnownConditions#flagTest}: the NULL test of a flag is the flag's own condition, where that condition is TRUE
 * or FALSE on every row. The #TS rows forms mark a value's points with a flag ({@code CASE WHEN NOT ord IS NULL THEN 1
 * ELSE NULL END}) and read "is there a point" above it; a condition that can be NULL, or a flag that is no literal,
 * keeps its test.
 */
class FlagPresenceTest {

    private static final SqlExpr ORD = SqlExpr.Column.of("t", "ord", SqlType.Scalar.BIGINT, true, OutputCol.Origin.DERIVED);
    private static final SqlExpr X = SqlExpr.Column.of("t", "x", SqlType.Scalar.DOUBLE, true, OutputCol.Origin.DERIVED);
    private static final SqlExpr ONE = new SqlExpr.IntLit(1);
    private static final SqlExpr NULL = new SqlExpr.NullLit(com.legend.sql.SqlTyping.BOTTOM);

    private static SqlExpr.Call call(SqlFn fn, SqlExpr... args) {
        return (SqlExpr.Call) SqlExpr.Call.of(fn, args);
    }

    private static SqlExpr flag(SqlExpr condition, SqlExpr then, SqlExpr otherwise) {
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(condition, then)), otherwise, SqlExpr.Reason.OPERATOR);
    }

    @Test
    void aFlagsNullTestIsItsCondition() {
        SqlExpr present = call(SqlFn.NOT, call(SqlFn.IS_NULL, ORD));
        SqlExpr points = flag(present, ONE, NULL);
        // is there a point: the condition; is there none: its opposite, the NOT taken off
        assertEquals(present, KnownConditions.flagTest(call(SqlFn.IS_NOT_NULL, points)));
        assertEquals(call(SqlFn.IS_NULL, ORD), KnownConditions.flagTest(call(SqlFn.IS_NULL, points)));
        // no ELSE is ELSE NULL; a NULL test turned; parentheses read through
        SqlExpr bare = flag(call(SqlFn.IS_NOT_NULL, ORD), ONE, null);
        assertEquals(call(SqlFn.IS_NULL, ORD), KnownConditions.flagTest(call(SqlFn.IS_NULL, new SqlExpr.Group(bare))));
        // an AND of NULL tests is two-valued too: its opposite stays under a NOT
        SqlExpr both = call(SqlFn.AND, call(SqlFn.IS_NOT_NULL, ORD), call(SqlFn.IS_NOT_NULL, X));
        assertEquals(both, KnownConditions.flagTest(call(SqlFn.IS_NOT_NULL, flag(both, ONE, NULL))));
        assertEquals(call(SqlFn.NOT, new SqlExpr.Group(both)),
                KnownConditions.flagTest(call(SqlFn.IS_NULL, flag(both, ONE, NULL))));
    }

    @Test
    void whatIsNoFlagKeepsItsTest() {
        // a condition that can be NULL: where x is NULL the flag is NULL and so is x > 0, but IS NOT NULL is FALSE
        SqlExpr.Call open = call(SqlFn.IS_NOT_NULL, flag(call(SqlFn.GREATER, X, new SqlExpr.IntLit(0)), ONE, NULL));
        assertSame(open, KnownConditions.flagTest(open));
        // a value, not a literal, in the arm: NULL where the value is
        SqlExpr.Call value = call(SqlFn.IS_NOT_NULL, flag(call(SqlFn.IS_NOT_NULL, ORD), X, NULL));
        assertSame(value, KnownConditions.flagTest(value));
        // an ELSE that answers: never NULL at all
        SqlExpr.Call answered = call(SqlFn.IS_NULL, flag(call(SqlFn.IS_NOT_NULL, ORD), ONE, new SqlExpr.IntLit(0)));
        assertSame(answered, KnownConditions.flagTest(answered));
        // any other call
        SqlExpr.Call plus = call(SqlFn.PLUS, X, ONE);
        assertSame(plus, KnownConditions.flagTest(plus));
    }
}
