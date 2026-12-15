// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.legend.sql.OutputCol;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlType;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * {@link NullGuards#covered}: a check an earlier arm of its CASE already decided is not written. After an arm taken
 * wherever {@code x} is 0, {@code x} is not 0: a division's check of it can never fire, and neither can the domain
 * check of a log of its absolute value, {@code abs(x) <= 0} (a product of returns, summed as logs: excess D's and
 * basket B's, 2026-12-15). A check nothing decided stays.
 */
class CoveredChecksTest {

    private static final SqlExpr X = SqlExpr.Column.of("t", "x", SqlType.Scalar.DOUBLE, true, OutputCol.Origin.DERIVED);
    private static final SqlExpr Y = SqlExpr.Column.of("t", "y", SqlType.Scalar.DOUBLE, true, OutputCol.Origin.DERIVED);
    private static final SqlExpr ZERO = new SqlExpr.IntLit(0);
    private static final SqlExpr NULL = new SqlExpr.NullLit(com.legend.sql.SqlTyping.BOTTOM);
    private static final SqlExpr RAISE =
            SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(RaiseKind.LOG_OUT_OF_DOMAIN, List.of()));
    private static final SqlExpr BY_ZERO =
            SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(RaiseKind.DIVIDE_BY_ZERO, List.of()));

    private static SqlExpr dbl(SqlExpr e) {
        return new SqlExpr.Cast(e, SqlType.Scalar.DOUBLE, SqlExpr.Reason.OPERATOR);
    }

    private static SqlExpr abs(SqlExpr e) {
        return SqlExpr.Call.of(SqlFn.ABS, e);
    }

    private static SqlExpr lnAbs(SqlExpr e) {
        return SqlExpr.Call.of(SqlFn.LN, abs(e));
    }

    private static SqlExpr.Case.When when(SqlExpr condition, SqlExpr then) {
        return new SqlExpr.Case.When(condition, then);
    }

    private static SqlExpr cases(SqlExpr otherwise, SqlExpr.Case.When... whens) {
        return new SqlExpr.Case(List.of(whens), otherwise, SqlExpr.Reason.OPERATOR);
    }

    /** {@code CAST(abs(e) AS DOUBLE) <= 0}: the domain check of {@code ln(abs(e))}. */
    private static SqlExpr notAboveZero(SqlExpr e) {
        return SqlExpr.Call.of(SqlFn.LESS_EQUAL, dbl(abs(e)), ZERO);
    }

    @Test
    void aLogsDomainCheckOfAnAbsoluteValueGoesAfterAnArmThatTookZero() {
        // CASE WHEN x = 0 THEN NULL WHEN abs(x) <= 0 THEN <raise> ELSE ln(abs(x)) END: the second arm is never taken
        SqlExpr checked = cases(lnAbs(X), when(SqlExpr.Call.of(SqlFn.EQUAL, X, ZERO), NULL),
                when(notAboveZero(X), RAISE));
        assertEquals(cases(lnAbs(X), when(SqlExpr.Call.of(SqlFn.EQUAL, X, ZERO), NULL)), NullGuards.covered(checked));
        // the same after an arm with x = 0 among its disjuncts
        SqlExpr either = SqlExpr.Call.of(SqlFn.OR, SqlExpr.Call.of(SqlFn.IS_NULL, Y),
                SqlExpr.Call.of(SqlFn.EQUAL, X, ZERO));
        assertEquals(cases(lnAbs(X), when(either, NULL)),
                NullGuards.covered(cases(lnAbs(X), when(either, NULL), when(notAboveZero(X), RAISE))));
    }

    @Test
    void anArmThatTookAnAbsoluteValueAtOrBelowZeroCoversADivision() {
        // abs(x) <= 0 is x = 0: after it, a division's own check of x can never fire
        SqlExpr division = cases(SqlExpr.Call.of(SqlFn.DIVIDE, Y, X),
                when(SqlExpr.Call.of(SqlFn.EQUAL, X, ZERO), BY_ZERO));
        assertEquals(cases(SqlExpr.Call.of(SqlFn.DIVIDE, Y, X), when(notAboveZero(X), NULL)),
                NullGuards.covered(cases(division, when(notAboveZero(X), NULL))));
    }

    @Test
    void aCheckNothingDecidedStays() {
        // the arm before took another value's zero
        SqlExpr other = cases(lnAbs(X), when(SqlExpr.Call.of(SqlFn.EQUAL, Y, ZERO), NULL), when(notAboveZero(X), RAISE));
        assertSame(other, NullGuards.covered(other));
        // the check is of the value itself, not its absolute value: x <= 0 is TRUE below 0 too
        SqlExpr signed = cases(SqlExpr.Call.of(SqlFn.LN, X), when(SqlExpr.Call.of(SqlFn.EQUAL, X, ZERO), NULL),
                when(SqlExpr.Call.of(SqlFn.LESS_EQUAL, dbl(X), ZERO), RAISE));
        assertSame(signed, NullGuards.covered(signed));
        // the bound is not zero
        SqlExpr one = cases(lnAbs(X), when(SqlExpr.Call.of(SqlFn.EQUAL, X, ZERO), NULL),
                when(SqlExpr.Call.of(SqlFn.LESS_EQUAL, dbl(abs(X)), new SqlExpr.IntLit(1)), RAISE));
        assertSame(one, NullGuards.covered(one));
    }
}
