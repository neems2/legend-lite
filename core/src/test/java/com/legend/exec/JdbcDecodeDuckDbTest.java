// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.executionplan.ExecutionPlan;
import com.legend.values.PureDateLiteral;
import com.legend.values.PureTimeLiteral;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The typed seam's decode ({@link JdbcDecodeCases}) on DuckDB: each case read through DuckDB's C library, as the
 *  product reads it, and held equal to the read of DuckDB's JDBC driver, the product's until the serving path's step 8
 *  (2026-12-14; {@link #rows}). */
class JdbcDecodeDuckDbTest {

    private static final com.legend.model.ConnectionDefinition.DatabaseType DUCKDB =
            com.legend.model.ConnectionDefinition.DatabaseType.DuckDB;

    /** {@code sql}'s rows. On a connection of DuckDB's JDBC driver, read both ways and held equal: by the driver on
     *  {@code c} (the product's read until the serving path's step 8), and by DuckDB's C library on a database of its
     *  own (the product's since) -- the C library's read answers what the driver's did, or fails as it failed; the C
     *  library's answered. On the tests' DuckDB ({@code DuckDbJdbc}), the product's read alone. */
    private static List<List<Object>> rows(Connection c, com.legend.model.ConnectionDefinition.DatabaseType type,
            String sql, List<ExecutionPlan.Column> columns) throws Exception {
        if (com.legend.testbackend.DuckDbJdbc.duckOf(c) != null) {
            return JdbcDecodeCases.rows(c, type, sql, columns);
        }
        Outcome driver = Outcome.of(() -> JdbcDecodeCases.read(new JdbcStatements(c, new SessionState()), type, sql,
                columns));
        Outcome library = Outcome.of(() -> {
            try (Sessions.Session s = DuckDbConnector.INSTANCE.privateSession(null)) {
                return JdbcDecodeCases.read(s, type, sql, columns);
            }
        });
        assertEquals(driver.said(), library.said(), "DuckDB's C library reads as its JDBC driver read: " + sql);
        return library.answer();
    }

    private static List<Object> row(Connection c, com.legend.model.ConnectionDefinition.DatabaseType type, String sql,
            List<ExecutionPlan.Column> columns) throws Exception {
        List<List<Object>> rows = rows(c, type, sql, columns);
        assertEquals(1, rows.size(), sql);
        return rows.get(0);
    }

    /** A read's answer: its rows, or what it failed with. */
    private record Outcome(@com.legend.base.Nullable List<List<Object>> rows,
            @com.legend.base.Nullable Exception failure) {
        interface Read {
            List<List<Object>> rows() throws Exception;
        }

        static Outcome of(Read read) {
            try {
                return new Outcome(read.rows(), null);
            } catch (Exception e) {
                return new Outcome(null, e);
            }
        }

        /** What it answered, comparable: its rows, or its failure's class and message. */
        Object said() {
            Exception e = failure;
            return e == null ? java.util.Objects.requireNonNull(rows) : e.getClass().getName() + ": " + e.getMessage();
        }

        List<List<Object>> answer() throws Exception {
            Exception e = failure;
            if (e != null) {
                throw e;
            }
            return java.util.Objects.requireNonNull(rows);
        }
    }

    @Test
    void theSlotDecidesTheCarrier_onDuckDb() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:duckdb:")) {
            List<Object> r = row(c, DUCKDB, "SELECT 7::BIGINT AS i, 'seven' AS s, 1.5::DOUBLE AS f, 2.50::DECIMAL(10,2) AS d,"
                    + " DATE '2024-01-02' AS day, TIMESTAMP '2024-01-02 10:30:00.123' AS ts, TIME '10:30:00' AS t,"
                    + " true AS b, NULL::INTEGER AS n, [1, 2]::BIGINT[] AS l, {'name': 'a', 'age': 1} AS st,"
                    + " '{\"k\": 1}'::JSON AS j, 170141183460469231731687303715884105727::HUGEINT AS h",
                    List.of(JdbcDecodeCases.col("i", "Integer", "BIGINT"), JdbcDecodeCases.col("s", "String", "VARCHAR"), JdbcDecodeCases.col("f", "Float", "DOUBLE"),
                            JdbcDecodeCases.col("d", "Decimal", "DECIMAL(10,2)"), JdbcDecodeCases.col("day", "StrictDate", "DATE"),
                            JdbcDecodeCases.col("ts", "DateTime", "TIMESTAMP"), JdbcDecodeCases.col("t", "Time", "TIME"), JdbcDecodeCases.col("b", "Boolean", "BOOLEAN"),
                            JdbcDecodeCases.opt("n", "Integer", "INTEGER"), JdbcDecodeCases.many("l", "Integer", "ARRAY<BIGINT>"),
                            JdbcDecodeCases.col("st", "t::P", "STRUCT<name VARCHAR, age INTEGER>"),
                            JdbcDecodeCases.col("j", "meta::pure::metamodel::variant::Variant", "JSON"),
                            JdbcDecodeCases.col("h", "Integer", "HUGEINT")));
            assertEquals(7L, r.get(0));
            assertEquals("seven", r.get(1));
            assertEquals(1.5d, r.get(2));
            assertEquals(new BigDecimal("2.50"), r.get(3));
            assertEquals(PureDateLiteral.parse("2024-01-02"), r.get(4));
            // a timestamp as the engine reads one: nine digits (PureDateLiteral.fromDatabaseTimestamp)
            assertEquals(PureDateLiteral.parse("2024-01-02T10:30:00.123000000"), r.get(5));
            assertEquals(PureTimeLiteral.parse("10:30:00"), r.get(6));
            assertEquals(true, r.get(7));
            assertNull(r.get(8));
            assertEquals(List.of(1L, 2L), r.get(9));
            assertEquals(Map.of("name", "a", "age", 1L), r.get(10));
            assertEquals("{\"k\":1}", r.get(11));
            assertEquals(new BigInteger("170141183460469231731687303715884105727"), r.get(12));
        }
    }

    /** A statement's read decides each column once (JdbcDecode.Reader, the payoff measurement, 2026-11-01): a
     *  timestamp column read as java.time from its first non-null cell on answers every row as the per-cell read does
     *  -- its nulls, the precision each value holds, a value before the first one seen -- and so does a column whose
     *  first rows are null. */
    @Test
    void aStatementsReadAnswersEveryRowAsTheCellReadDoes() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:duckdb:")) {
            String values = "SELECT ts, t FROM (VALUES (1, NULL, NULL), (2, TIMESTAMP '2024-01-02 10:30:00.123456',"
                    + " NULL), (3, NULL, TIME '10:30:00'), (4, TIMESTAMP '1999-12-31 23:59:59', TIME '23:59:59.5'),"
                    + " (5, TIMESTAMP '0044-03-15 12:00:00', NULL)) v(k, ts, t)";
            List<ExecutionPlan.Column> columns = List.of(JdbcDecodeCases.opt("ts", "DateTime", "TIMESTAMP"),
                    JdbcDecodeCases.opt("t", "Time", "TIME"));
            List<List<Object>> rows = rows(c, DUCKDB, values + " ORDER BY k", columns);
            // each row read alone: its column's first cell, so the per-cell read
            List<List<Object>> cellByCell = new ArrayList<>();
            for (int k = 1; k <= 5; k++) {
                cellByCell.add(row(c, DUCKDB, values + " WHERE k = " + k, columns));
            }
            assertEquals(cellByCell, rows);
            assertNull(rows.get(0).get(0));
            assertEquals(PureDateLiteral.parse("2024-01-02T10:30:00.123456000"), rows.get(1).get(0));
            assertNull(rows.get(2).get(0));
            assertEquals(PureDateLiteral.parse("1999-12-31T23:59:59.000000000"), rows.get(3).get(0));
            assertEquals(PureDateLiteral.parse("0044-03-15T12:00:00.000000000"), rows.get(4).get(0));
            assertEquals(PureTimeLiteral.parse("10:30:00"), rows.get(2).get(1));
        }
    }

    /** A text the database holds under a numeric slot is the column's own text unless the Pure type is numeric (the
     *  engine's test store declares an INT over a VARCHAR column; step 6's finding), and a Float the store holds as
     *  an integer is the integer the database holds. */
    @Test
    void aTextUnderANumericSlotIsTheTextUnlessThePureTypeIsNumeric() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:duckdb:")) {
            assertEquals("7", row(c, DUCKDB, "SELECT '7' AS id", List.of(JdbcDecodeCases.col("id", "String", "INTEGER"))).get(0));
            assertEquals(7L, row(c, DUCKDB, "SELECT '7' AS id", List.of(JdbcDecodeCases.col("id", "Integer", "INTEGER"))).get(0));
            assertEquals(1000000L, row(c, DUCKDB, "SELECT 1000000::INTEGER AS q", List.of(JdbcDecodeCases.col("q", "Float", "INTEGER"))).get(0));
            // a number under a text slot keeps its digits
            assertEquals("2.50", row(c, DUCKDB, "SELECT 2.50::DECIMAL(10,2) AS d", List.of(JdbcDecodeCases.col("d", "String", "VARCHAR"))).get(0));
        }
    }

    /** No slot (a late-bound grid's column): the Pure type decides, and a class or Any takes the driver's own kind. */
    @Test
    void withoutASlotThePureTypeDecides() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:duckdb:")) {
            List<Object> r = row(c, DUCKDB, "SELECT 7 AS i, 1.5 AS f, 'x' AS s, DATE '2024-01-02' AS d, 3 AS any",
                    List.of(JdbcDecodeCases.col("i", "Integer", null), JdbcDecodeCases.col("f", "Float", null), JdbcDecodeCases.col("s", "String", null),
                            JdbcDecodeCases.col("d", "Date", null), JdbcDecodeCases.col("any", "meta::pure::metamodel::type::Any", null)));
            assertEquals(7L, r.get(0));
            assertEquals(1.5d, r.get(1));
            assertEquals("x", r.get(2));
            assertEquals(PureDateLiteral.parse("2024-01-02"), r.get(3));
            assertEquals(7L, r.get(4) instanceof Long ? 7L : r.get(4));
            assertEquals(3L, r.get(4));
        }
    }

    /** A cell no rule reads is refused by name, never guessed; a statement answering other columns than the plan's
     *  is refused before a row is read. */
    @Test
    void whatNoRuleReadsIsRefusedByName() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:duckdb:")) {
            String refused = assertThrows(IllegalStateException.class,
                    () -> row(c, DUCKDB, "SELECT 'x' AS b", List.of(JdbcDecodeCases.col("b", "Boolean", "BOOLEAN")))).getMessage();
            assertTrue(refused.startsWith("column 'b' is declared Boolean in slot BOOLEAN, and the driver's value, a"
                    + " java.lang.String x, is not of that kind"), refused);
            String columns = assertThrows(IllegalStateException.class,
                    () -> row(c, DUCKDB, "SELECT 1 AS a, 2 AS b", List.of(JdbcDecodeCases.col("a", "Integer", "INTEGER")))).getMessage();
            assertEquals("the statement answers 2 columns, and the plan declares 1 [a]: a typed-rows statement"
                    + " answers the plan's columns in their order", columns);
        }
    }

    /** Every type DuckDB answers, under the slot its column would declare and under a text slot: the C library's read
     *  is the JDBC driver's, value for value, refusal for refusal (JdbcDecodeCases.rows holds the two equal). */
    @Test
    void everyTypeReadsAsTheDriverReadIt() throws Exception {
        String[][] cases = {
            {"true", "Boolean", "BOOLEAN"}, {"1::TINYINT", "Integer", "TINYINT"}, {"1::SMALLINT", "Integer", "SMALLINT"},
            {"1::INTEGER", "Integer", "INTEGER"}, {"-1::BIGINT", "Integer", "BIGINT"}, {"200::UTINYINT", "Integer", "INTEGER"},
            {"60000::USMALLINT", "Integer", "INTEGER"}, {"4000000000::UINTEGER", "Integer", "BIGINT"},
            {"18446744073709551615::UBIGINT", "Integer", "BIGINT"},
            {"-170141183460469231731687303715884105727::HUGEINT", "Integer", "BIGINT"},
            {"1.5::FLOAT", "Float", "FLOAT"}, {"1.5::DOUBLE", "Float", "DOUBLE"},
            {"-12.30::DECIMAL(4,2)", "Decimal", "DECIMAL(4,2)"}, {"12.30::DECIMAL(9,2)", "Decimal", "DECIMAL(9,2)"},
            {"12.30::DECIMAL(18,2)", "Decimal", "DECIMAL(18,2)"}, {"-12.30::DECIMAL(38,10)", "Decimal", "DECIMAL(38,10)"},
            {"'x'::VARCHAR", "String", "VARCHAR"}, {"DATE '2024-01-02'", "StrictDate", "DATE"},
            {"DATE '-0044-03-15'", "StrictDate", "DATE"}, {"TIME '04:05:06.5'", "Time", "TIME"},
            {"TIMESTAMP '2024-01-02 03:04:05.123456'", "DateTime", "TIMESTAMP"},
            {"TIMESTAMP '1969-12-31 23:59:59.999999'", "DateTime", "TIMESTAMP"},
            {"TIMESTAMP_S '2024-01-02 03:04:05'", "DateTime", "TIMESTAMP"},
            {"TIMESTAMP_MS '2024-01-02 03:04:05.123'", "DateTime", "TIMESTAMP"},
            {"TIMESTAMP_NS '2024-01-02 03:04:05.123456789'", "DateTime", "TIMESTAMP"},
            {"TIMESTAMPTZ '2024-01-02 03:04:05.5+00'", "DateTime", "TIMESTAMP"},
            {"[1, 2]::BIGINT[]", "Integer", "ARRAY<BIGINT>"}, {"['a', NULL]", "String", "ARRAY<VARCHAR>"},
            {"[TIMESTAMP '2024-01-02 03:04:05']", "DateTime", "ARRAY<TIMESTAMP>"},
            {"array_value(1, 2)", "Integer", "ARRAY<INTEGER>"},
            {"{'name': 'a', 'age': 1}", "t::P", "STRUCT<name VARCHAR, age INTEGER>"},
            {"{'name': 'a', 'tags': ['x', 'y']}", "t::P", "STRUCT<name VARCHAR, tags ARRAY<VARCHAR>>"},
            {"'{\"k\": [1, 2]}'::JSON", "meta::pure::metamodel::variant::Variant", "JSON"},
        };
        String[] texts = {"true", "1::TINYINT", "-1::BIGINT", "18446744073709551615::UBIGINT",
            "170141183460469231731687303715884105727::HUGEINT", "1.5::FLOAT", "1.5::DOUBLE", "1e300::DOUBLE",
            "-12.30::DECIMAL(4,2)", "-12.30::DECIMAL(38,10)", "DATE '2024-01-02'", "TIME '04:05:06.5'",
            "TIMESTAMP '2024-01-02 03:04:05.123456'", "TIMESTAMP '2024-01-02 03:04:05'",
            "TIMESTAMP_NS '2024-01-02 03:04:05.123456789'", "TIMESTAMPTZ '2024-01-02 03:04:05.5+00'",
            "TIMETZ '04:05:06+02'", "INTERVAL '1 year 2 months 3 days 4 hours 5 minutes 6.5 seconds'",
            "INTERVAL '-1 day'", "INTERVAL '6.25 seconds'", "INTERVAL '0 seconds'", "'ab'::BLOB",
            "'00000000-0000-0000-0000-000000000001'::UUID", "gen_random_uuid() IS NULL",
            "'b'::ENUM('a', 'b')", "'101'::BIT", "'{\"k\":1}'::JSON"};
        // the one difference: a list, a struct, a map or a union under a text slot, whose text the JDBC driver wrote
        // itself (DuckDB's for a list or a struct, Java's for a map, the member's for a union), is refused by name
        // through the C library -- a text slot reads a scalar, and a plan that wants a nested value's text casts it
        // in its SQL (the serving path's step 8, 2026-12-14)
        String[] nested = {"[1, 2]", "{'x': 1}", "MAP {'k': 1}", "union_value(n := 1)"};
        try (Connection c = DriverManager.getConnection("jdbc:duckdb:")) {
            for (String[] k : cases) {
                try {
                    row(c, DUCKDB, "SELECT " + k[0] + " AS v", List.of(JdbcDecodeCases.col("v", k[1], k[2])));
                } catch (Exception refusedAlike) {
                    // a refusal the two reads share (JdbcDecodeCases.rows holds them equal first)
                }
            }
            for (String t : texts) {
                try {
                    row(c, DUCKDB, "SELECT " + t + " AS v", List.of(JdbcDecodeCases.col("v", "String", "VARCHAR")));
                } catch (Exception refusedAlike) {
                    // a refusal the two reads share
                }
            }
        }
        for (String t : nested) {
            try (Connection c = com.legend.testbackend.DuckDbJdbc.inMemory()) {
                String refused = assertThrows(com.legend.error.NotImplementedException.class, () -> row(
                        c, DUCKDB, "SELECT " + t + " AS v", List.of(JdbcDecodeCases.col("v", "String", "VARCHAR"))))
                        .getMessage();
                assertTrue(refused.contains("is not read as text: a text slot reads a scalar"), refused);
            }
        }
    }
}
