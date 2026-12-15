// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql;

import java.util.ArrayList;
import java.util.List;

/**
 * A NULL MASK, READ FROM ITS SHAPE: {@code CASE WHEN h IS NULL THEN NULL ELSE v END} is v where h is present, else
 * NULL (a pair's value: each of two columns where both have one). A mask is NULL exactly where one of its parts is,
 * what its WHENs test and its value, so whether one expression is NULL wherever another is can be read off the two's
 * parts, and a mask over a value that is NULL there already need not be written: masking a pair that is already
 * masked changes nothing. On Snowflake, which writes a value out in full at each read, each mask inside a window's
 * argument is paid for at every use of the window (lead_lag B, 2026-12-15: 1.85 s compiling with its pairs masked
 * by three layers, two deep at each read, 1.03 s with them masked once).
 *
 * <p>For the lowering, which leaves out a guard SQL already gives ({@code NullGuards}), and for a dialect that masks
 * a pair itself (Snowflake's correlation over an ordered window). This class reads where a value is NULL, never
 * what raises: a caller that leaves a test out answers for what the test read on the rows it kept away.
 */
public final class NullMasks {

    private NullMasks() {
    }

    /** Whether {@code e}, under its parentheses, is a mask: a CASE with an ELSE whose every WHEN tests operands for
     *  NULL ({@code h IS NULL}, or an OR of such) and answers NULL. */
    public static boolean is(SqlExpr e) {
        return Conditions.ungrouped(e) instanceof SqlExpr.Case c && tested(c) != null;
    }

    /** What {@code e} is NULL exactly where one of is: of a mask, what its WHENs test and its value, each read the
     *  same way (a mask of masks is their parts); of anything else, itself. */
    public static List<SqlExpr> parts(SqlExpr e) {
        List<SqlExpr> out = new ArrayList<>();
        parts(e, out);
        return out;
    }

    /** Whether {@code e} is NULL wherever {@code g} is, by the two's parts alone: each of {@code g}'s is one of
     *  {@code e}'s. */
    public static boolean nullWherever(SqlExpr e, SqlExpr g) {
        List<SqlExpr> mine = parts(e).stream().map(Conditions::ungrouped).toList();
        return parts(g).stream().map(Conditions::ungrouped).allMatch(mine::contains);
    }

    private static void parts(SqlExpr e, List<SqlExpr> out) {
        if (Conditions.ungrouped(e) instanceof SqlExpr.Case c) {
            List<SqlExpr> tested = tested(c);
            if (tested != null) {
                tested.forEach(t -> parts(t, out));
                parts(java.util.Objects.requireNonNull(c.otherwise()), out);
                return;
            }
        }
        out.add(e);
    }

    /** The operands the mask {@code c} tests for NULL; null where {@code c} is no mask. */
    private static @com.legend.base.Nullable List<SqlExpr> tested(SqlExpr.Case c) {
        if (c.whens().isEmpty() || c.otherwise() == null) {
            return null;
        }
        List<SqlExpr> tested = new ArrayList<>();
        for (SqlExpr.Case.When w : c.whens()) {
            if (!(Conditions.ungrouped(w.then()) instanceof SqlExpr.NullLit) || !nullTests(w.condition(), tested)) {
                return null;
            }
        }
        return tested;
    }

    /** Whether {@code cond} is {@code h1 IS NULL OR h2 IS NULL ...}, each {@code hi} added to {@code tested}. */
    private static boolean nullTests(SqlExpr cond, List<SqlExpr> tested) {
        SqlExpr bare = Conditions.ungrouped(cond);
        if (bare instanceof SqlExpr.Call call && call.fn() == SqlFn.OR) {
            return call.args().stream().allMatch(a -> nullTests(a, tested));
        }
        if (bare instanceof SqlExpr.Call call && call.fn() == SqlFn.IS_NULL && call.args().size() == 1) {
            tested.add(call.args().get(0));
            return true;
        }
        return false;
    }
}
