// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.Compiler;
import com.legend.database.Databases;
import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.sql.NameQuoting;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.testbackend.StorelessRuntime;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Which looked-up values Snowflake and Databricks are given as aggregates ({@link RowLookupsAsAggregates}). The answers are theirs to give. */
class RowLookupsAsAggregatesTest {

    private static final String PRICES = "#TDS{k:Integer[1], x:Float[1], s:String[1]\n1, 0.1, a\n2, 0.2, b}#";
    private static final String ROWS = "|#TDS{id:Integer[1], y:Float[1]\n1, 0.5\n2, 0.2}#";

    private static String planned(DatabaseType type, String query) {
        String model = StorelessRuntime.declaring("", type, "specification: LocalH2 { };\n  auth: DefaultH2");
        return Compiler.query(Compiler.compileModel(model), query).executionPlan(StorelessRuntime.RUNTIME).answerSql()
                .statement();
    }

    private static String lookup(String rows, String column) {
        return PRICES + "->filter(p|" + rows + ")->map(p|$p." + column + ")->toOne()";
    }

    /** How many of {@code type}'s values for {@code query} count their rows. */
    private static int counted(DatabaseType type, String query) {
        return planned(type, query).split("CASE WHEN COUNT\\(\\*\\) > 1L? THEN ", -1).length - 1;
    }

    @Test
    void aValueLookedUpForEachRowIs() {
        String price = lookup("$p.k == $r.id", "x");
        for (String query : List.of(
                ROWS + "->extend(~v: r|" + price + ")",
                ROWS + "->extend(~v: r|" + lookup("$p.k == $r.id", "s") + ")",
                ROWS + "->extend(~v: r|$r.y * " + price + ")",
                ROWS + "->filter(r|$r.y > " + price + ")",
                ROWS + "->groupBy(~[id], ~[v: r|$r.y * " + price + " : y|$y->sum()])")) {
            assertEquals(1, counted(DatabaseType.Snowflake, query), query);
            assertEquals(1, counted(DatabaseType.Databricks, query), query);
        }
        String sql = planned(DatabaseType.Snowflake, ROWS + "->extend(~v: r|" + price + ")");
        assertTrue(sql.contains("ELSE ANY_VALUE(\"_tds1\".\"x\") END"), sql);
    }

    /** Snowflake takes a key's rows for none where an aggregate of theirs is empty. */
    @Test
    void onSnowflakeAValueThatMayBeEmptyIsInAListOfItsOwn() {
        String sql = planned(DatabaseType.Snowflake, ROWS + "->extend(~v: r|" + lookup("$p.k == $r.id", "x").replace("x:Float[1]",
                "x:Float[0..1]").replace("0.1, a", "null, a") + ")");
        assertTrue(sql.contains("ELSE CAST(GET(ANY_VALUE(ARRAY_CONSTRUCT(\"_tds1\".\"x\")), 1 - 1) AS DOUBLE) END"), sql);
    }

    /** Databricks raises for a key no row has where the subquery raises, so it raises outside. */
    @Test
    void onDatabricksWhatRaisesStandsOutsideTheSubquery() {
        String sql = planned(DatabaseType.Databricks, ROWS + "->extend(~v: r|" + lookup("$p.k == $r.id", "x") + ")")
                .replaceAll("\\s+", " ");
        assertTrue(sql.matches(".*\\(coalesce\\(\\(SELECT CASE WHEN COUNT\\(\\*\\) > 1L THEN NULL ELSE named_struct\\('value', ANY_VALUE\\(.*"
                + " AS `t0`\\), raise_error\\([^`]*\\).`value` AS `v` FROM .*"), sql);
    }

    private static SqlSelect select(String table, SqlExpr value) {
        return SqlSelect.starOf(new SqlSource.Table(table, table, List.of(), false, Map.of(), NameQuoting.BARE)).withProjections(
                List.of(new SqlSelect.Projection(value, "x", new OutputCol("x", SqlType.Scalar.DOUBLE, true))));
    }

    @Test
    void anEmptyValueIsOneOfTheDistinctOnes() {
        SqlSelect found = select("R", SqlExpr.Column.derived("R", "x")).withDistinct().withWhere(SqlExpr.Call.of(SqlFn.EQUAL,
                SqlExpr.Column.derived("R", "k"), SqlExpr.Column.derived("T", "k")));
        String sql = new Snowflake().render(select("T", new SqlExpr.ScalarSubquery(found)));
        assertTrue(sql.contains("CASE WHEN COUNT(DISTINCT \"R\".\"x\") > 1 OR COUNT(DISTINCT \"R\".\"x\" IS NULL) > 1 THEN "), sql);
    }

    @Test
    void anyOtherValueIsReadAsItIs() {
        for (String query : List.of(
                // for the whole statement
                ROWS + "->extend(~v: r|" + lookup("$p.k == 2", "x") + ")",
                // an aggregate already
                ROWS + "->extend(~v: r|" + PRICES + "->filter(p|$p.k == $r.id)->size())",
                ROWS + "->extend(~v: r|" + PRICES + "->filter(p|$p.k == $r.id)->map(p|$p.x)->max())",
                // one row, without a table
                ROWS + "->extend(~v: r|erf($r.y))",
                // refused by Snowflake as an aggregate too
                ROWS + "->extend(~v: r|" + PRICES + "->filter(p|$p.k == $r.id)->map(p|$p.x * $r.y)->toOne())")) {
            assertEquals(0, counted(DatabaseType.Snowflake, query), query);
        }
    }

    @Test
    void noOtherDatabaseNeedsIt() {
        for (DatabaseType type : Databases.relational()) {
            int expected = type == DatabaseType.Snowflake || type == DatabaseType.Databricks ? 1 : 0;
            assertEquals(expected, counted(type, ROWS + "->extend(~v: r|" + lookup("$p.k == $r.id", "x") + ")"), type.name());
        }
    }
}
