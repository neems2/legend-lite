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
 * {@link NullGuards#lean} over masks ({@link com.legend.sql.NullMasks}): a mask is NULL exactly where one of its
 * parts is, so a guard that tests a mask tests its parts, and a value that is a mask is NULL wherever a part of it is.
 * A pair masked again is the pair masked once (lead_lag's, 2026-12-15); a guard that still decides something, or
 * whose value could raise on the rows it kept away, stays.
 */
class NullGuardsTest {

    private static SqlExpr num(String name) {
        return SqlExpr.Column.of("t", name, SqlType.Scalar.DOUBLE, true, OutputCol.Origin.DERIVED);
    }

    private static final SqlExpr A = num("a");
    private static final SqlExpr B = num("b");
    private static final SqlExpr C = num("c");
    private static final SqlExpr NULL = new SqlExpr.NullLit(com.legend.sql.SqlTyping.BOTTOM);

    private static SqlExpr isNull(SqlExpr e) {
        return SqlExpr.Call.of(SqlFn.IS_NULL, e);
    }

    private static SqlExpr when(SqlExpr condition, SqlExpr then, SqlExpr otherwise) {
        return new SqlExpr.Case(List.of(new SqlExpr.Case.When(condition, then)), otherwise, SqlExpr.Reason.OPERATOR);
    }

    /** {@code CASE WHEN h IS NULL THEN NULL ELSE v END}. */
    private static SqlExpr mask(SqlExpr h, SqlExpr v) {
        return when(isNull(h), NULL, v);
    }

    @Test
    void aPairMaskedAgainIsThePairMaskedOnce() {
        SqlExpr pa = mask(B, A);
        SqlExpr pb = mask(A, B);
        // the library's pairs of a pair: pa where pb has a value, and pb where pa has
        assertEquals(pa, NullGuards.lean(mask(pb, pa)));
        assertEquals(pb, NullGuards.lean(mask(pa, pb)));
        // and a column masked by its own mask's other side: a where b has a value, masked by b again
        assertEquals(pa, NullGuards.lean(mask(B, pa)));
    }

    @Test
    void aGuardOverAMaskIsLeftOutOfAStrictValueOfIt() {
        SqlExpr pa = mask(B, A);
        SqlExpr twice = SqlExpr.Call.of(SqlFn.TIMES, pa, new SqlExpr.IntLit(2));
        assertEquals(twice, NullGuards.lean(mask(pa, twice)));
        assertEquals(twice, NullGuards.lean(mask(A, twice)));
    }

    @Test
    void aGuardThatStillDecidesSomethingStays() {
        SqlExpr pa = mask(B, A);
        // c is no part of the pair: where c is NULL and a and b are not, the guard answers NULL and the pair a value
        SqlExpr byC = mask(C, pa);
        assertSame(byC, NullGuards.lean(byC));
        // a is not NULL wherever its mask is: the mask is NULL where b is, too
        SqlExpr plain = mask(pa, A);
        assertSame(plain, NullGuards.lean(plain));
    }

    @Test
    void aMaskWhosePartCouldRaiseKeepsItsGuard() {
        // the mask's value holds a check that raises: the guard kept it from the rows where b is NULL
        SqlExpr checked = when(SqlExpr.Call.of(SqlFn.LESS, A, new SqlExpr.IntLit(0)),
                SqlExpr.Call.of(SqlFn.ERROR, new SqlExpr.RaiseText(RaiseKind.SQRT_OF_NEGATIVE, List.of())), A);
        SqlExpr raising = mask(B, mask(B, checked));
        assertSame(raising, NullGuards.lean(raising));
    }
}
