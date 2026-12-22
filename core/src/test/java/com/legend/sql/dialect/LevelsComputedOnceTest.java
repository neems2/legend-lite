// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.sql.NameQuoting;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlRewriter;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.SqlWith;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which levels a statement for Snowflake computes once ({@link LevelsComputedOnce}), and which it leaves to the
 * database. The answers are the cloud lane's: only Snowflake runs this form.
 */
class LevelsComputedOnceTest {

    private static final SqlSource.Table T = new SqlSource.Table("T", "t0", List.of(), false, Map.of(),
            NameQuoting.BARE);

    private static SqlExpr col(String table, String name) {
        return SqlExpr.Column.derived(table, name);
    }

    /** {@code e} beside {@code others} ones: {@code others + 1} nodes more. */
    private static SqlExpr greatest(SqlExpr e, int others) {
        List<SqlExpr> args = new ArrayList<>(Collections.nCopies(others, new SqlExpr.IntLit(1)));
        args.add(0, e);
        return SqlExpr.Call.of(SqlFn.GREATEST, args.toArray(new SqlExpr[0]));
    }

    private static SqlExpr squared(String table, String name) {
        return SqlExpr.Call.of(SqlFn.TIMES, col(table, name), col(table, name));
    }

    private static SqlSelect.Projection as(SqlExpr e, String name) {
        return new SqlSelect.Projection(e, name, new OutputCol(name, SqlType.Scalar.DOUBLE, true));
    }

    private static SqlSelect select(SqlSource from, SqlSelect.Projection... ps) {
        return SqlSelect.starOf(from).withProjections(List.of(ps));
    }

    private static SqlSource level(SqlQuery q, String alias) {
        return new SqlSource.Subselect(q, alias, null);
    }

    /** A level whose {@code v} is {@code nodes} nodes, {@code k} beside it. */
    private static SqlSelect computed(int nodes) {
        return select(T, as(greatest(col("t0", "X"), nodes - 2), "v"), as(col("t0", "K"), "k"));
    }

    /** The aliases of the levels {@code q} computes once. */
    private static List<String> once(SqlQuery q) {
        List<String> aliases = new ArrayList<>();
        new SqlRewriter() {
            @Override
            protected SqlSource source(SqlSource s) {
                if (s instanceof SqlSource.Unpivot up) {
                    aliases.add(up.alias());
                }
                return s;
            }
        }.rewrite(new LevelsComputedOnce().rewriteRoot(q));
        return aliases;
    }

    @Test
    void aLevelReadTwiceCarriesAConstantAndTheConstantIsUnpivoted() {
        String sql = new Snowflake().render(select(level(computed(600), "t1"), as(squared("t1", "v"), "y")));
        assertTrue(sql.startsWith("SELECT \"t1\".\"v\" * \"t1\".\"v\" AS \"y\"\nFROM (\n  SELECT 1 AS \"__d\", "), sql);
        assertTrue(sql.endsWith(" AS \"v\"\n  FROM \"T\" AS \"t0\"\n) UNPIVOT (\"__o\" FOR \"__c\" IN (\"__d\")) AS \"t1\""),
                sql);
    }

    @Test
    void aSmallStatementIsLeftAsItIs() {
        SqlSelect q = select(level(computed(300), "t1"), as(squared("t1", "v"), "y"));
        assertSame(q, new LevelsComputedOnce().rewriteRoot(q), "299 nodes more");
        assertEquals(List.of("t1"), once(select(level(computed(301), "t1"), as(squared("t1", "v"), "y"))));
    }

    @Test
    void onlyALevelThatAddsMuchIsComputedOnce() {
        assertEquals(List.of(), once(select(level(computed(600), "t1"), as(col("t1", "v"), "y"))), "read once");
        SqlSelect small = select(level(computed(10), "t1"), as(squared("t1", "v"), "w"));
        SqlSelect large = select(level(small, "t2"), as(greatest(squared("t2", "w"), 600), "u"));
        assertEquals(List.of("t3"), once(select(level(large, "t3"), as(squared("t3", "u"), "y"))));
    }

    /** What a level holds it computes: a column nobody reads was never computed, and could raise. */
    @Test
    void aColumnNobodyReadsIsNotComputed() {
        SqlSelect inner = select(T, as(greatest(col("t0", "X"), 600), "v"), as(greatest(col("t0", "X"), 7), "unread"));
        String sql = new Snowflake().render(select(level(inner, "t1"), as(squared("t1", "v"), "y")));
        assertTrue(sql.contains(") UNPIVOT ("), sql);
        assertTrue(!sql.contains("unread"), sql);
        SqlSelect distinct = new SqlSelect(inner.projections(), true, T, null, List.of(), null, null, List.of(), null,
                null, List.of());
        String kept = new Snowflake().render(select(level(distinct, "t1"), as(squared("t1", "v"), "y")));
        assertTrue(kept.contains(") UNPIVOT (") && kept.contains(" AS \"unread\""), kept);
    }

    @Test
    void anOrderedLevelAndOneReadByAStarAreLeft() {
        SqlSelect ordered = computed(600).withOrderBy(List.of(new SqlSelect.SortKey(col("t0", "K"), true, null, null)));
        assertEquals(List.of(), once(select(level(ordered, "t1"), as(squared("t1", "v"), "y"))));
        assertEquals(List.of(), once(select(level(computed(600), "t1"), as(squared("t1", "v"), "y"),
                new SqlSelect.Projection(new SqlExpr.Star("t1"), null, null))));
    }

    /** Snowflake: "Unsupported subquery type cannot be evaluated", a correlated read through an UNPIVOT. */
    @Test
    void aLevelACorrelatedReadEntersIsLeft() {
        SqlSelect inner = select(level(computed(600), "t1"), as(squared("t1", "v"), "y"));
        assertEquals(List.of(), once(select(T, as(new SqlExpr.ScalarSubquery(inner), "y"))));
        assertEquals(List.of(), once(select(new SqlSource.Join(T, level(inner, "t2"),
                SqlSource.Join.Kind.CROSS_LATERAL, null), as(squared("t2", "y"), "z"))));
    }

    /** Snowflake fails on an as-of join whose right side is itself an UNPIVOT. */
    @Test
    void bothSidesOfAJoinAreComputedOnceButAnAsOfJoinsRightSide() {
        SqlSource left = level(computed(600), "t1");
        SqlSource right = level(computed(600), "t2");
        SqlExpr on = SqlExpr.Call.of(SqlFn.EQUAL, col("t1", "k"), col("t2", "k"));
        SqlSelect.Projection y = as(squared("t1", "v"), "y");
        SqlSelect.Projection z = as(squared("t2", "v"), "z");
        assertEquals(List.of("t1", "t2"),
                once(select(new SqlSource.Join(left, right, SqlSource.Join.Kind.LEFT, on), y, z)));
        assertEquals(List.of("t1"),
                once(select(new SqlSource.Join(left, right, SqlSource.Join.Kind.ASOF_LEFT, on), y, z)));
        SqlSource above = level(select(right, as(squared("t2", "v"), "w"), as(col("t2", "k"), "k")), "t3");
        assertEquals(List.of("t1", "t2"), once(select(new SqlSource.Join(left, above, SqlSource.Join.Kind.ASOF_LEFT,
                SqlExpr.Call.of(SqlFn.EQUAL, col("t1", "k"), col("t3", "k"))), y, as(col("t3", "w"), "z"))));
    }

    @Test
    void aUnionsConstantStandsAboveIt() {
        SqlQuery union = new SqlUnion(List.of(computed(200), computed(200)), true, List.of(
                new OutputCol("v", SqlType.Scalar.DOUBLE, true), new OutputCol("k", SqlType.Scalar.DOUBLE, true)));
        SqlSelect.Projection y = as(squared("t1", "v"), "y");
        String sql = new Snowflake().render(select(level(union, "t1"), y, as(col("t1", "k"), "k")));
        assertTrue(sql.contains("SELECT 1 AS \"__d\", \"t1\".*\n"), sql);
        assertEquals(List.of(), once(select(level(union, "t1"), y)), "a column nobody reads is not computed");
    }

    /** A common table expression read twice is computed once already: its columns are written into no reader. */
    @Test
    void aCommonTableExpressionReadOnceIsWrittenIntoItsReader() {
        SqlSource c1 = cte("t1");
        SqlSelect above = select(c1, as(squared("t1", "v"), "w"));
        SqlSelect body = select(level(above, "t2"), as(squared("t2", "w"), "y"));
        SqlWith.Cte c = new SqlWith.Cte("C", computed(600), false);
        assertEquals(List.of("t2"), once(new SqlWith(List.of(c), body, false)));
        SqlSelect twice = select(new SqlSource.Join(level(above, "t2"), cte("t3"), SqlSource.Join.Kind.CROSS, null),
                as(squared("t2", "w"), "y"), as(col("t3", "k"), "k"));
        assertEquals(List.of(), once(new SqlWith(List.of(c), twice, false)));
    }

    @Test
    void aLevelARecursionsStepJoinsIsComputedOnce() {
        SqlExpr next = SqlExpr.Call.of(SqlFn.PLUS, col("t2", "i"), new SqlExpr.IntLit(1));
        SqlSource joined = new SqlSource.Join(new SqlSource.Cte("R", "t2", List.of()), level(computed(600), "t1"),
                SqlSource.Join.Kind.INNER, SqlExpr.Call.of(SqlFn.EQUAL, col("t1", "k"), col("t2", "i")));
        SqlQuery r = new SqlUnion(List.of(select(T, as(new SqlExpr.IntLit(1), "i"), as(col("t0", "X"), "s")),
                select(joined, as(next, "i"), as(squared("t1", "v"), "s"))), true, List.of());
        assertEquals(List.of("t1"), once(new SqlWith(List.of(new SqlWith.Cte("R", r, false)),
                select(new SqlSource.Cte("R", "t3", List.of()), as(col("t3", "s"), "s")), true)));
    }

    private static SqlSource cte(String alias) {
        return new SqlSource.Cte("C", alias, computed(2).outputs());
    }
}
