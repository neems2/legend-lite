// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link NullMasks}: a mask is read as its parts, and anything that only looks like one is not a mask. */
class NullMasksTest {

    private static final SqlExpr A = SqlExpr.Column.derived("t", "a");
    private static final SqlExpr B = SqlExpr.Column.derived("t", "b");
    private static final SqlExpr C = SqlExpr.Column.derived("t", "c");
    private static final SqlExpr NULL = new SqlExpr.NullLit(SqlTyping.BOTTOM);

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

    private static SqlExpr group(SqlExpr e) {
        return new SqlExpr.Group(e);
    }

    @Test
    void aMasksPartsAreWhatItTestsThenItsValue() {
        assertTrue(NullMasks.is(mask(B, A)));
        assertEquals(List.of(B, A), NullMasks.parts(mask(B, A)));
        // an OR of tests, parentheses anywhere, and more than one WHEN
        SqlExpr both = when(group(SqlExpr.Call.of(SqlFn.OR, isNull(B), group(isNull(C)))), group(NULL), A);
        assertEquals(List.of(B, C, A), NullMasks.parts(group(both)));
        SqlExpr two = new SqlExpr.Case(List.of(new SqlExpr.Case.When(isNull(B), NULL),
                new SqlExpr.Case.When(isNull(C), NULL)), A, SqlExpr.Reason.OPERATOR);
        assertEquals(List.of(B, C, A), NullMasks.parts(two));
    }

    @Test
    void aMaskOfMasksIsTheirParts() {
        // a pair masked again: each side tested through the other's mask
        SqlExpr again = mask(mask(A, B), mask(B, A));
        assertEquals(List.of(A, B, B, A), NullMasks.parts(again));
    }

    @Test
    void whatIsNoMaskIsItsOwnPart() {
        SqlExpr plus = SqlExpr.Call.of(SqlFn.PLUS, A, B);
        assertFalse(NullMasks.is(plus));
        assertEquals(List.of(plus), NullMasks.parts(plus));
        // a WHEN that answers a value, a condition that is no NULL test, and a CASE with no ELSE
        for (SqlExpr no : List.of(when(isNull(B), A, C), when(SqlExpr.Call.of(SqlFn.IS_NOT_NULL, B), NULL, A),
                when(SqlExpr.Call.of(SqlFn.OR, isNull(B), SqlExpr.Call.of(SqlFn.EQUAL, C, A)), NULL, A),
                new SqlExpr.Case(List.of(new SqlExpr.Case.When(isNull(B), NULL)), null, SqlExpr.Reason.OPERATOR))) {
            assertFalse(NullMasks.is(no), no.toString());
            assertEquals(List.of(no), NullMasks.parts(no));
        }
    }

    @Test
    void oneIsNullWhereverAnotherIsWhereItsPartsHoldTheOthers() {
        SqlExpr pa = mask(B, A);
        SqlExpr pb = mask(A, B);
        // a pair's two sides: each NULL wherever the other is
        assertTrue(NullMasks.nullWherever(pa, pb));
        assertTrue(NullMasks.nullWherever(pb, pa));
        assertTrue(NullMasks.nullWherever(A, group(A)));
        assertTrue(NullMasks.nullWherever(pa, B));
        // a column is not NULL wherever another is, nor wherever its own mask is (the mask is NULL where b is, too)
        assertFalse(NullMasks.nullWherever(A, B));
        assertFalse(NullMasks.nullWherever(A, pa));
        assertFalse(NullMasks.nullWherever(pa, mask(C, A)));
    }
}
