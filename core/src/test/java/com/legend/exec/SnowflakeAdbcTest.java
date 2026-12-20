// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcException;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowValue;
import com.legend.error.DataError;
import com.legend.error.NotImplementedException;
import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.model.ConnectionDefinition;
import com.legend.sql.SqlType;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackends;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * THE ONE ROUTE OVER A CLOUD DATABASE (2026-12-20): Snowflake read through its ADBC driver (Apache's, over Snowflake's
 * own Go client) on a real account by the classes DuckDB and PostgreSQL are read through, and by nothing of its own but
 * {@link Route} and {@link Adbc}. What it answers is held against today's session, through Snowflake's JDBC driver:
 * each cell, each column's reported type, a failure's words and SQLSTATE, a change's count. Run by hand: the account's
 * file is named as every cloud lane names it ({@code testbackend.CloudBackend}) and the driver's library as the product
 * names it ({@link AdbcConnector#library}).
 *
 * <p>The product opens no Snowflake connection yet, through either driver: who holds its credential is a design of its
 * own (docs/designs/2026-12-14-serving-path-end-to-end.md). This test is the host that holds one.
 */
final class SnowflakeAdbcTest {

    /** What Snowflake adds to the one route, each a fact of its driver (1.11.0) measured on an account, 2026-12-20. */
    static final class Route implements AdbcRoute {

        private final DatabaseConnector connector;

        Route(DatabaseConnector connector) {
            this.connector = connector;
        }

        @Override
        public DatabaseConnector connector() {
            return connector;
        }

        /** Snowflake's type of a column: the server's own name where its rows come as Arrow, the driver's name for it
         *  where they come as JSON (an answer of no rows, a change's, a description). */
        private static String type(ArrowField f) {
            String named = f.metadata().get("logicalType");
            return String.valueOf(named != null ? named : f.metadata().get("SNOWFLAKE_TYPE")).toUpperCase(Locale.ROOT);
        }

        /** As its JDBC driver names them. (A geography's column says OBJECT: what it is, nothing here tells.) */
        @Override
        public String typeName(ArrowField f) {
            String type = type(f);
            return switch (type) {
                case "FIXED" -> "NUMBER";
                case "REAL" -> "DOUBLE";
                case "TEXT" -> "VARCHAR";
                case "TIMESTAMP_NTZ", "TIMESTAMP_LTZ", "TIMESTAMP_TZ" -> type.replace("_", "");
                case "BOOLEAN", "DATE", "TIME", "BINARY", "VARIANT", "ARRAY", "OBJECT", "VECTOR" -> type;
                default -> throw new NotImplementedException("Snowflake answers column '" + f.name() + "' as a " + type
                        + ", which its route has no name for");
            };
        }

        /** A NUMBER of no places is a whole number, as its JDBC driver reports one; a date-time is what Snowflake's type
         *  says it is (a description gives every one a zone). */
        @Override
        public SqlType sqlType(ArrowField f) {
            return switch (type(f)) {
                case "FIXED" -> f.scale() == 0 ? SqlType.Scalar.BIGINT : new SqlType.Decimal(f.precision(), f.scale());
                case "TIMESTAMP_NTZ" -> SqlType.Scalar.TIMESTAMP;
                case "TIMESTAMP_LTZ", "TIMESTAMP_TZ" -> SqlType.Scalar.TIMESTAMPTZ;
                case "VECTOR" -> null;
                default -> AdbcRoute.super.sqlType(f);
            };
        }

        /** A time or a date-time whose count its driver hands on under the wrong unit: the unit is the scale divided by
         *  three, the count the scale's own, so a {@code TIMESTAMP_NTZ(4)} of 2024 reads as 2510, a digit past the unit
         *  is dropped, and a {@code TIMESTAMP_TZ(3)}, sent as milliseconds, is read as seconds. Refused by name. */
        @Override
        public Cell own(ArrowField f) {
            String scale = f.metadata().get("scale");
            if (scale == null || f.kind() != ArrowField.Kind.TIME && f.kind() != ArrowField.Kind.TIMESTAMP) {
                return null;
            }
            boolean exact = switch (scale) {
                case "0", "6", "9" -> true;
                case "3" -> !type(f).equals("TIMESTAMP_TZ");
                default -> false;
            };
            return exact ? null : (v, row) -> {
                throw new NotImplementedException("Snowflake's " + type(f) + "(" + scale + ") cell is not read: its ADBC"
                        + " driver answers another value for one; cast it in the SQL to " + type(f) + "(9)");
            };
        }

        /** It reads every chunk of an answer ahead of its reader, a hundred batches of each held: one, so that an answer
         *  of 3,000,000 rows behind a reader that waits adds nothing, where it added 218 MB. */
        @Override
        public Map<String, String> statementOptions() {
            return Map.of("adbc.rpc.result_queue_size", "1");
        }

        /** It counts them, and answers none, saying nothing, where the server gave it rows in no form it reads
         *  (record_reader.go's "empty batches" never asks the count). It counts none where a parameter is bound. */
        @Override
        public boolean countsItsRows() {
            return true;
        }

        /** It binds a Boolean, an integer, a float and a text alone; a date is a text already, by the plan. Every null
         *  is a text's, as today's JDBC session sends one: a whole number's null, where Snowflake answers from the cached
         *  answer of a JDBC session, loses the row without a word. */
        @Override
        public ArrowValue bound(ArrowValue value) {
            return switch (value) {
                case ArrowValue.None none -> new ArrowValue.One(ArrowValue.Type.TEXT, null);
                case ArrowValue.One one when one.value() == null -> new ArrowValue.One(ArrowValue.Type.TEXT, null);
                case ArrowValue.One one when one.type() == ArrowValue.Type.TEXT || one.type() == ArrowValue.Type.INT64
                        || one.type() == ArrowValue.Type.FLOAT64 || one.type() == ArrowValue.Type.BOOLEAN -> one;
                case ArrowValue.One one -> throw unbound(one.type().toString());
                case ArrowValue.Many many -> throw unbound("list of " + many.element());
            };
        }

        private static NotImplementedException unbound(String kind) {
            return new NotImplementedException("a " + kind + " parameter: Snowflake's ADBC driver binds none");
        }

        /** Auto-commit set on as it is, which its driver sends the server and any live session answers: a session of no
         *  current schema fails to say which it is in as a dead one does. */
        @Override
        public void ask(AdbcConnection connection) throws AdbcException {
            connection.option("adbc.connection.autocommit", "true");
        }

        /** Without the driver's own name, Snowflake's error number and the SQLSTATE written before its words. */
        @Override
        public String message(AdbcException failure) {
            return AdbcRoute.super.message(failure).replaceFirst("^\\[Snowflake] \\d{6} \\([^)]*\\): ", "");
        }

        /** A change answers one row of its counts, and a statement of no answer one row of its {@code status}, never as
         *  Arrow, as a query's rows are. */
        @Override
        public boolean answeredRows(List<ArrowField> fields, long rows) {
            return rows != 1 || fields.stream().anyMatch(f -> !f.metadata().containsKey("SNOWFLAKE_TYPE")
                    || !f.name().startsWith("number of ") && !(fields.size() == 1 && f.name().equals("status")));
        }
    }

    /** What Snowflake's connector says to be read so; every other fact is the product's connector's. The test is the host
     *  that holds the credential: its URL names the account to the pool, and no part of a secret. */
    static class Adbc implements AdbcConnector {

        private final AdbcRoute route = new Route(this);

        @Override
        public String entryPoint() {
            return "AdbcDriverSnowflakeInit";
        }

        @Override
        public AdbcRoute route() {
            return route;
        }

        /** (a far date-time refused, where by itself the driver answers one that overflowed 64 bits of nanoseconds) */
        @Override
        public Map<String, String> options(String url) {
            Map<String, String> options = new LinkedHashMap<>(TestBackends.of(SNOWFLAKE).adbcOptions());
            options.put("adbc.snowflake.sql.client_option.max_timestamp_precision", "nanoseconds_error_on_overflow");
            options.put("adbc.snowflake.sql.client_option.disable_telemetry", "true");
            return options;
        }

        @Override
        public DatabaseType type() {
            return SnowflakeConnector.INSTANCE.type();
        }

        @Override
        public boolean pooled() {
            return true;
        }

        @Override
        public String jdbcProduct() {
            return SnowflakeConnector.INSTANCE.jdbcProduct();
        }

        @Override
        public Sessions.Opening opening(com.legend.executionplan.Connection def) {
            return SnowflakeConnector.INSTANCE.opening(def);
        }

        @Override
        public boolean inProcess() {
            return SnowflakeConnector.INSTANCE.inProcess();
        }

        @Override
        public boolean abortsTransactionOnError() {
            return SnowflakeConnector.INSTANCE.abortsTransactionOnError();
        }

        @Override
        public boolean takesTransactions() {
            return SnowflakeConnector.INSTANCE.takesTransactions();
        }
    }

    private static final ConnectionDefinition.DatabaseType SNOWFLAKE = ConnectionDefinition.DatabaseType.Snowflake;
    private static final Adbc ADBC = new Adbc();
    private static final List<PlannedSql> OPENING = PlannedSql.allFromPlan(
            com.legend.database.Databases.dialect(SNOWFLAKE).sessionSetup());

    /** What the pool knows a connection's database by. */
    private static final String ACCOUNT = "snowflake:the test account";
    private static final String NOWHERE = "snowflake:the test account, in no schema";

    /** Today's session, one for every test: a login of its driver's takes seconds. */
    private static Sessions.Session jdbc;

    @BeforeAll
    static void bothAreOpened() {
        assertTrue(AdbcDatabases.named(ADBC.library()) != null, "name Snowflake's ADBC driver's library: --jvmopt=-D"
                + ADBC.library() + "=FILE");
        jdbc = TestBackends.of(SNOWFLAKE).openSystemSession();
        for (PlannedSql statement : OPENING) {
            on(jdbc).execute(statement.text());
        }
    }

    /** The pool's connections closed too, which is their sessions' logout: a process that ends without it leaves each
     *  on the server, with its temporary tables, until the server finds it idle. */
    @AfterAll
    static void bothAreClosed() {
        Keeper.Limits was = Keeper.limits();
        Keeper.limits(new Keeper.Limits(java.time.Duration.ZERO, was.most(), was.connections(), was.lifetime()));
        Keeper.sweep();
        Keeper.limits(was);
        if (jdbc != null) {
            jdbc.close();
        }
        assertEquals(0, Keeper.pooled(ACCOUNT) + Keeper.pooled(NOWHERE), "no session left on the account");
    }

    private static Sessions.Session adbc() {
        return Sessions.pooled(ACCOUNT, ADBC, OPENING);
    }

    private static Fixture on(Sessions.Session s) {
        return Fixture.on(s, SNOWFLAKE);
    }

    private static String one(Sessions.Session s, String sql) {
        return on(s).texts(sql).get(0).get(0);
    }

    private static List<List<Object>> rows(Sessions.Session s, String sql, List<ExecutionPlan.Column> columns,
            int capacity) throws Exception {
        return JdbcDecodeCases.rows(s, SNOWFLAKE, sql, columns, capacity);
    }

    /** Every kind of column a plan declares, its nulls among its rows. */
    @Test
    void everyCellIsTheOneItsJdbcDriverAnswers() throws Exception {
        record Kind(String sql, String type, String slot) { }
        String variant = "meta::pure::metamodel::variant::Variant";
        List<Kind> kinds = List.of(new Kind("(MOD(i, 100) - 50)::NUMBER(3,0)", "Integer", "BIGINT"),
                new Kind("(i * -1000000007)::NUMBER(38,0)", "Integer", "BIGINT"),
                // in 64 bits, and past them, one column
                new Kind("(9223372036854775000 + i)::NUMBER(38,0)", "Integer", "BIGINT"),
                new Kind("(i / 3.0)::FLOAT", "Float", "DOUBLE"),
                new Kind("(i / 7.0)::NUMBER(18,3)", "Decimal", "DECIMAL(18,3)"),
                new Kind("(i / -7.0)::NUMBER(38,10)", "Decimal", "DECIMAL(38,10)"),
                new Kind("'n' || i || 'é'", "String", "VARCHAR"), new Kind("MOD(i, 2) = 0", "Boolean", "BOOLEAN"),
                new Kind("DATEADD(day, i, '1890-01-01'::DATE)", "StrictDate", "DATE"),
                new Kind("DATEADD(second, i, '1969-12-31 23:30:00'::TIMESTAMP_NTZ)::TIMESTAMP_NTZ(0)",
                        "DateTime", "TIMESTAMP"),
                new Kind("DATEADD(second, i, '1969-12-31 23:30:00.123'::TIMESTAMP_NTZ)::TIMESTAMP_NTZ(3)",
                        "DateTime", "TIMESTAMP"),
                new Kind("DATEADD(day, i, '9980-12-31 23:30:00.123456'::TIMESTAMP_NTZ)::TIMESTAMP_NTZ(6)",
                        "DateTime", "TIMESTAMP"),
                new Kind("DATEADD(second, i, '1969-12-31 23:30:00.123456789'::TIMESTAMP_NTZ)::TIMESTAMP_NTZ(9)",
                        "DateTime", "TIMESTAMP"),
                new Kind("PARSE_JSON('{\"b\": ' || i || ', \"a\": [1.50, null]}')", variant, "JSON"),
                new Kind("OBJECT_CONSTRUCT('k', i)", variant, "JSON"));
        StringBuilder select = new StringBuilder("SELECT i");
        List<ExecutionPlan.Column> columns = new ArrayList<>(List.of(JdbcDecodeCases.col("i", "Integer", "BIGINT")));
        for (int k = 0; k < kinds.size(); k++) {
            select.append(", CASE WHEN MOD(i, ").append(k + 3).append(") = 0 THEN NULL ELSE ").append(kinds.get(k).sql())
                    .append(" END AS c").append(k);
            columns.add(JdbcDecodeCases.opt("c" + k, kinds.get(k).type(), kinds.get(k).slot()));
        }
        select.append(", ARRAY_CONSTRUCT(i, i + 1) AS l, ARRAY_CONSTRUCT('a' || i) AS t FROM (SELECT ROW_NUMBER() OVER"
                + " (ORDER BY SEQ4()) AS i FROM TABLE(GENERATOR(ROWCOUNT => 5000))) ORDER BY i");
        columns.add(JdbcDecodeCases.many("l", "Integer", "ARRAY<BIGINT>"));
        columns.add(JdbcDecodeCases.many("t", "String", "ARRAY<VARCHAR>"));
        for (int capacity : new int[] {3, 4096}) {
            try (Sessions.Session adbc = adbc()) {
                List<List<Object>> expected = rows(jdbc, select.toString(), columns, capacity);
                List<List<Object>> actual = rows(adbc, select.toString(), columns, capacity);
                assertEquals(5000, expected.size());
                assertEquals(5000, actual.size());
                for (int r = 0; r < expected.size(); r++) {
                    assertEquals(expected.get(r), actual.get(r), "row " + r + " in batches of " + capacity);
                }
            }
        }
    }

    /** Columns of nulls alone, whose rows are rows: one, several, and beside a column that has a value. */
    @Test
    void aColumnOfNullsAloneKeepsItsRows() throws Exception {
        record Kind(String sql, String type, String slot) { }
        for (Kind kind : List.of(new Kind("NUMBER(9,0)", "Integer", "BIGINT"),
                new Kind("NUMBER(38,0)", "Integer", "BIGINT"),
                new Kind("NUMBER(18,3)", "Decimal", "DECIMAL(18,3)"), new Kind("FLOAT", "Float", "DOUBLE"),
                new Kind("VARCHAR", "String", "VARCHAR"), new Kind("BOOLEAN", "Boolean", "BOOLEAN"),
                new Kind("DATE", "StrictDate", "DATE"), new Kind("TIMESTAMP_NTZ(9)", "DateTime", "TIMESTAMP"))) {
            ExecutionPlan.Column x = JdbcDecodeCases.opt("x", kind.type(), kind.slot());
            String nulls = "SELECT NULL::" + kind.sql() + " AS x";
            try (Sessions.Session adbc = adbc()) {
                for (String from : List.of("", " FROM TABLE(GENERATOR(ROWCOUNT => 5))")) {
                    List<List<Object>> expected = rows(jdbc, nulls + from, List.of(x), 3);
                    assertEquals(from.isEmpty() ? 1 : 5, expected.size(), nulls + from);
                    assertEquals(expected, rows(adbc, nulls + from, List.of(x), 3), nulls + from);
                }
                List<ExecutionPlan.Column> both = List.of(x, JdbcDecodeCases.opt("t", "String", "VARCHAR"));
                String beside = nulls + ", SYSTEM$TYPEOF(x) AS t";
                assertEquals(rows(jdbc, beside, both, 3), rows(adbc, beside, both, 3), beside);
            }
        }
    }

    /** An answer of many chunks, which the driver reads several of at once: every row, in its order. */
    @Test
    void anAnswerOfManyChunksComesInItsOrder() throws Exception {
        int rows = 1_000_000;
        List<ExecutionPlan.Column> columns = List.of(JdbcDecodeCases.col("n", "Integer", "BIGINT"),
                JdbcDecodeCases.col("s", "String", "VARCHAR"));
        List<List<Object>> actual;
        try (Sessions.Session adbc = adbc()) {
            actual = rows(adbc, "SELECT n, SHA1(n::VARCHAR) AS s FROM (SELECT ROW_NUMBER() OVER (ORDER BY SEQ4()) AS n"
                    + " FROM TABLE(GENERATOR(ROWCOUNT => " + rows + "))) ORDER BY n", columns, 4096);
        }
        assertEquals(rows, actual.size());
        java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-1");
        for (int r = 0; r < rows; r++) {
            String text = java.util.HexFormat.of().formatHex(sha.digest(Integer.toString(r + 1).getBytes(
                    java.nio.charset.StandardCharsets.UTF_8)));
            assertEquals(List.of((long) r + 1, text), actual.get(r), "row " + r);
        }
    }

    private static final String TYPES = "SELECT 7::NUMBER(38,0) AS n38, 7::NUMBER(3,0) AS n3, 1.5::NUMBER(18,3) AS d18,"
            + " 1.25::FLOAT AS f, TRUE AS b, 'a' AS s, '2024-01-02'::DATE AS d, '10:30:00'::TIME(9) AS t,"
            + " '2024-01-02'::TIMESTAMP_NTZ(9) AS n9, '2024-01-02'::TIMESTAMP_NTZ(3) AS nt3,"
            + " PARSE_JSON('1') AS v, ARRAY_CONSTRUCT(1) AS a, OBJECT_CONSTRUCT('k', 1) AS o, TO_BINARY('AB', 'HEX') AS x,"
            + " [1.5]::VECTOR(FLOAT, 1) AS vec, NULL AS nothing, COUNT(*) AS c";

    /** A column's reported name, type and nullability, from an answer's rows, an answer of none, and a description. */
    @Test
    void itsColumnsAreReportedAsItsJdbcDriverReportsThem() throws Exception {
        for (String sql : List.of(TYPES, TYPES + " HAVING COUNT(*) > 1")) {
            PlannedSql statement = PlannedSql.fromPlan(sql);
            try (Sessions.Session adbc = adbc(); var run = com.legend.base.RunScope.enter()) {
                List<Statements.Reported> expected = jdbc.statements().columns(statement);
                assertEquals(expected, adbc.statements().columns(statement));
                assertEquals(expected, adbc.statements().describe(statement));
            }
        }
        // a zoned date-time is refused by either in the same words
        for (String zoned : List.of("TIMESTAMP_LTZ(9)", "TIMESTAMP_TZ(9)")) {
            PlannedSql statement = PlannedSql.fromPlan("SELECT '2024-01-02'::" + zoned + " AS z");
            try (Sessions.Session adbc = adbc(); var run = com.legend.base.RunScope.enter()) {
                List<String> refused = new ArrayList<>();
                for (Sessions.Session s : List.of(jdbc, adbc)) {
                    refused.add(assertThrows(NotImplementedException.class,
                            () -> WireTypes.column(s.statements().columns(statement).get(0))).getMessage());
                }
                assertEquals(refused.get(0), refused.get(1));
            }
        }
    }

    /** A time its driver gives another value for, and a date-time past 64 bits of nanoseconds: refused, not answered. */
    @Test
    void whatItsDriverGetsWrongIsRefusedByName() throws Exception {
        try (Sessions.Session adbc = adbc()) {
            List<ExecutionPlan.Column> at = List.of(JdbcDecodeCases.opt("x", "DateTime", "TIMESTAMP"));
            for (int scale : new int[] {1, 2, 4, 5, 7, 8}) {
                String refused = assertThrows(NotImplementedException.class, () -> rows(adbc,
                        "SELECT '2024-01-02 10:30:00.123456789'::TIMESTAMP_NTZ(" + scale + ") AS x", at, 3)).getMessage();
                assertEquals("Snowflake's TIMESTAMP_NTZ(" + scale + ") cell is not read: its ADBC driver answers another"
                        + " value for one; cast it in the SQL to TIMESTAMP_NTZ(9)", refused);
            }
            for (String far : List.of("9999-12-31", "1600-01-01")) {
                String refused = assertThrows(DataError.class,
                        () -> rows(adbc, "SELECT '" + far + "'::TIMESTAMP_NTZ(9) AS x", at, 3)).getMessage();
                assertTrue(String.valueOf(refused).contains("overflows when converted to nanoseconds"), refused);
                String micros = "SELECT '" + far + "'::TIMESTAMP_NTZ(6) AS x";
                assertEquals(rows(jdbc, micros, at, 3), rows(adbc, micros, at, 3));
            }
        }
    }

    /** A date-time a plan answers, held to the microsecond by its dialect (RootInstantsAsAnswered, PROPOSED
     *  2026-12-20), read from a table each session makes for itself: every year Snowflake holds, a scale its driver reads
     *  wrong, a NULL and 5,000 rows past one chunk read by both drivers alike; a value with a digit past the sixth, every
     *  row's or one row's among thousands, refused by both by name, never cut; a value held zoned or as a date refused
     *  by both by name, never shifted; a bound date-time, written and bound three times, read alike at six digits and
     *  refused alike at nine. */
    @Test
    void aDateTimeAPlanAnswersIsHeldToTheMicrosecond() throws Exception {
        List<ExecutionPlan.Column> at = List.of(JdbcDecodeCases.opt("x", "DateTime", "TIMESTAMP"));
        String numbered = " FROM (SELECT ROW_NUMBER() OVER (ORDER BY SEQ4()) AS n FROM TABLE(GENERATOR(ROWCOUNT => 5000)))";
        try (Sessions.Session adbc = adbc()) {
            // each session's own (a temporary table is its session's), of the types a store's columns are that no model's
            // data makes: a scale of 4, a zoned date-time and a date under a date-time slot
            for (Sessions.Session s : List.of(jdbc, adbc)) {
                on(s).execute("CREATE OR REPLACE TEMPORARY TABLE LITE_ADBC_HELD AS"
                        + " SELECT 1 AS K, '9999-12-31 00:00:00'::TIMESTAMP_NTZ(9) AS X9, NULL::TIMESTAMP_NTZ(4) AS X4"
                        + " UNION ALL SELECT 2, '9999-12-31 23:59:59.999999'::TIMESTAMP_NTZ(9), NULL::TIMESTAMP_NTZ(4)"
                        + " UNION ALL SELECT 3, '1600-01-01 12:00:00.123456'::TIMESTAMP_NTZ(9), NULL::TIMESTAMP_NTZ(4)"
                        + " UNION ALL SELECT 4, NULL::TIMESTAMP_NTZ(9), '2024-01-02 10:30:00.1234'::TIMESTAMP_NTZ(4)"
                        + " UNION ALL SELECT 100 + n, DATEADD(microsecond, n * 7, '9999-12-30 00:00:00'::TIMESTAMP_NTZ(9)),"
                        + " DATEADD(microsecond, n * 100, '2024-01-02 10:30:00.1234'::TIMESTAMP_NTZ(9))::TIMESTAMP_NTZ(4)"
                        + numbered);
                on(s).execute("CREATE OR REPLACE TEMPORARY TABLE LITE_ADBC_CUT AS SELECT n AS K,"
                        + " '2024-01-02 10:30:00.123456789'::TIMESTAMP_NTZ(9) AS A, DATEADD(nanosecond, IFF(n = 4321, 1, 0),"
                        + " '9999-12-30 00:00:00'::TIMESTAMP_NTZ(9)) AS B" + numbered);
                on(s).execute("CREATE OR REPLACE TEMPORARY TABLE LITE_ADBC_ZONED AS SELECT 1 AS K,"
                        + " '2024-01-02 10:30:00.123456 +05:00'::TIMESTAMP_TZ(9) AS TZ,"
                        + " '2024-01-02 10:30:00.123456 +05:00'::TIMESTAMP_TZ(9)::TIMESTAMP_LTZ(9) AS LTZ,"
                        + " '2024-01-02'::DATE AS D");
            }
            for (String column : List.of("X9", "X4")) {
                PlannedSql statement = answered("LITE_ADBC_HELD", column);
                List<List<Object>> read = rows(jdbc, statement, List.of(), List.of(), at);
                assertEquals(5004, read.size(), column);
                assertEquals(read, rows(adbc, statement, List.of(), List.of(), at), column);
            }
            for (String column : List.of("A", "B")) {
                PlannedSql statement = answered("LITE_ADBC_CUT", column);
                for (Sessions.Session s : List.of(jdbc, adbc)) {
                    assertEquals(com.legend.sql.RaiseKind.ANSWER_FRACTION_NOT_KEPT, kindOf(assertThrows(Exception.class,
                            () -> rows(s, statement, List.of(), List.of(), at))), column);
                }
            }
            // held zoned or as a date: refused, never made a wall clock (a TIMESTAMP_TZ's offset dropped, a
            // TIMESTAMP_LTZ's at the session's zone, measured 2026-12-20, before this refusal)
            for (String column : List.of("TZ", "LTZ", "D")) {
                PlannedSql statement = answered("LITE_ADBC_ZONED", column);
                for (Sessions.Session s : List.of(jdbc, adbc)) {
                    assertEquals(com.legend.sql.RaiseKind.ANSWER_DATE_TIME_NOT_NAIVE, kindOf(assertThrows(Exception.class,
                            () -> rows(s, statement, List.of(), List.of(), at))), column);
                }
            }
            // a bound date-time, written three times and bound three times
            com.legend.sql.OutputCol x = new com.legend.sql.OutputCol("x", SqlType.Scalar.TIMESTAMP, true);
            com.legend.sql.dialect.RenderedStatement bound = new com.legend.sql.dialect.Snowflake().renderStatement(
                    new com.legend.sql.SqlSelect(List.of(new com.legend.sql.SqlSelect.Projection(
                            new com.legend.sql.SqlExpr.PlanParam("d", com.legend.sql.SqlExpr.PlanParam.ValueType.DATETIME,
                                    false, new com.legend.sql.TypeFact.Typed(SqlType.Scalar.TIMESTAMP, true),
                                    com.legend.sql.DeclaredKind.DATE_TIME), "x", x)), false,
                            new com.legend.sql.SqlSource.Dual(), null, List.of(), null, null, List.of(), null, null,
                            List.of(x)));
            PlannedSql statement = PlannedSql.fromPlan(bound.sql(), com.legend.planner.PlanMaker.sites(bound.sites()));
            List<ExecutionPlan.Slot> slots = java.util.Collections.nCopies(bound.binds().size(),
                    new ExecutionPlan.Slot("d", new ExecutionPlan.Binding.One("TIMESTAMP", new ExecutionPlan.AsText())));
            assertEquals(3, slots.size(), bound.sql());
            List<PlanParameters.Checked> held = java.util.Collections.nCopies(slots.size(),
                    new PlanParameters.One(java.time.LocalDateTime.of(9999, 12, 31, 1, 2, 3, 123456000)));
            assertEquals(rows(jdbc, statement, slots, held, at), rows(adbc, statement, slots, held, at));
            List<PlanParameters.Checked> cut = java.util.Collections.nCopies(slots.size(),
                    new PlanParameters.One(java.time.LocalDateTime.of(9999, 12, 31, 1, 2, 3, 123456789)));
            for (Sessions.Session s : List.of(jdbc, adbc)) {
                assertEquals(com.legend.sql.RaiseKind.ANSWER_FRACTION_NOT_KEPT, kindOf(assertThrows(Exception.class,
                        () -> rows(s, statement, slots, cut, at))));
            }
        }
    }

    /** The statement Snowflake's dialect writes for a plan that answers {@code table}'s date-time {@code column} in
     *  its {@code K}'s order, with the raise sites it wrote. */
    private static PlannedSql answered(String table, String column) {
        com.legend.sql.OutputCol k = new com.legend.sql.OutputCol("k", SqlType.Scalar.INTEGER, true);
        com.legend.sql.OutputCol c = new com.legend.sql.OutputCol(column.toLowerCase(Locale.ROOT), SqlType.Scalar.TIMESTAMP,
                true);
        com.legend.sql.OutputCol x = new com.legend.sql.OutputCol("x", SqlType.Scalar.TIMESTAMP, true);
        com.legend.sql.SqlSource t = new com.legend.sql.SqlSource.Table(table.toLowerCase(Locale.ROOT), "t", List.of(k, c),
                false, Map.of(), com.legend.sql.NameQuoting.BARE);
        com.legend.sql.dialect.RenderedStatement r = new com.legend.sql.dialect.Snowflake().renderStatement(
                new com.legend.sql.SqlSelect(List.of(new com.legend.sql.SqlSelect.Projection(com.legend.sql.SqlExpr.Column.of(
                        "t", c.name(), SqlType.Scalar.TIMESTAMP, true, com.legend.sql.OutputCol.Origin.PHYSICAL), "x", x)),
                        false, t, null, List.of(), null, null, List.of(new com.legend.sql.SqlSelect.SortKey(
                                com.legend.sql.SqlExpr.Column.of("t", "k", SqlType.Scalar.INTEGER, true,
                                        com.legend.sql.OutputCol.Origin.PHYSICAL), true, null, null)),
                        null, null, List.of(x)));
        assertTrue(r.sql().contains("NOT IS_TIMESTAMP_NTZ(TO_VARIANT(\"t\".\"" + column + "\"))"), r.sql());
        return PlannedSql.fromPlan(r.sql(), com.legend.planner.PlanMaker.sites(r.sites()));
    }

    private static List<List<Object>> rows(Sessions.Session s, PlannedSql statement, List<ExecutionPlan.Slot> slots,
            List<PlanParameters.Checked> values, List<ExecutionPlan.Column> columns) throws Exception {
        return JdbcDecodeCases.rows(s, SNOWFLAKE, statement, slots, values, columns, 1000);
    }

    /** The kind of the plan's raise site {@code failure} carries, wherever in its causes. */
    private static com.legend.sql.RaiseKind kindOf(Throwable failure) {
        for (Throwable c = failure; c != null; c = c.getCause()) {
            if (c instanceof ExecutionPlan.RaisedAtSite r && r.site() != null) {
                return r.site().kind();
            }
        }
        throw new AssertionError("no raise site: " + failure, failure);
    }

    /** Each value a plan binds, as today's session sends it; the kinds the driver binds none of, refused by name. */
    @Test
    void itsParametersAreBound() throws Exception {
        try (Sessions.Session adbc = adbc()) {
            ExecutionPlan.Slot plain = new ExecutionPlan.Slot("p", new ExecutionPlan.Binding.One("VARCHAR", null));
            ExecutionPlan.Slot dated = new ExecutionPlan.Slot("p", new ExecutionPlan.Binding.One("TIMESTAMP",
                    new ExecutionPlan.AsText()));
            record Bound(String sql, ExecutionPlan.Slot slot, PlanParameters.Checked value) { }
            for (Bound b : List.of(new Bound("SELECT ? || SYSTEM$TYPEOF(?)", plain, new PlanParameters.One("é")),
                    new Bound("SELECT (? + 1)::VARCHAR", plain, new PlanParameters.One(9_007_199_254_740_993L)),
                    new Bound("SELECT (? / 2)::VARCHAR", plain, new PlanParameters.One(1.5)),
                    new Bound("SELECT (NOT ?)::VARCHAR", plain, new PlanParameters.One(true)),
                    new Bound("SELECT COALESCE(?, 7)::VARCHAR", plain, new PlanParameters.None()),
                    // (an aggregate's one row, JDBC's answer cached first: where a whole number's null loses it)
                    new Bound("SELECT COUNT(*) || COALESCE(MAX(?), '-') FROM TABLE(GENERATOR(ROWCOUNT => 10))", plain,
                            new PlanParameters.None()),
                    new Bound("SELECT TO_VARCHAR(CAST(? AS TIMESTAMP_NTZ(9)), 'YYYY-MM-DD HH24:MI:SS.FF9')", dated,
                            new PlanParameters.One(java.time.LocalDateTime.of(9999, 12, 31, 1, 2, 3, 123456789))))) {
                int slots = (int) b.sql().chars().filter(c -> c == '?').count();
                List<List<String>> answered = new ArrayList<>();
                for (Sessions.Session s : List.of(jdbc, adbc)) {
                    List<String> texts = new ArrayList<>();
                    try (var run = com.legend.base.RunScope.enter()) {
                        s.statements().query(PlannedSql.fromPlan(b.sql()), java.util.Collections.nCopies(slots, b.slot()),
                                java.util.Collections.nCopies(slots, b.value()), texts::add);
                    }
                    answered.add(texts);
                }
                assertEquals(answered.get(0), answered.get(1), b.sql());
            }
            assertEquals("a DECIMAL parameter: Snowflake's ADBC driver binds none",
                    assertThrows(NotImplementedException.class, () -> {
                        try (var run = com.legend.base.RunScope.enter()) {
                            adbc.statements().query(PlannedSql.fromPlan("SELECT ?::VARCHAR"), List.of(plain),
                                    List.of(new PlanParameters.One(new java.math.BigDecimal("1.50"))), row -> { });
                        }
                    }).getMessage());
        }
    }

    /** A change's count and what answers rows, a failure's words and SQLSTATE, and lite's own raise. */
    @Test
    void itsChangesAndItsFailuresAreTheOnesItsJdbcDriverTells() throws Exception {
        try (Sessions.Session adbc = adbc()) {
            record Effect(String sql, boolean change) { }
            List<Effect> effects = List.of(new Effect("CREATE OR REPLACE TEMPORARY TABLE LITE_ADBC_T(N INT, S VARCHAR)",
                            false),
                    new Effect("INSERT INTO LITE_ADBC_T VALUES (1, 'a'), (2, 'b')", true),
                    new Effect("UPDATE LITE_ADBC_T SET S = 'z' WHERE N = 1", true),
                    new Effect("UPDATE LITE_ADBC_T SET S = 'z' WHERE N = 99", true),
                    new Effect("DELETE FROM LITE_ADBC_T", true), new Effect("SELECT N FROM LITE_ADBC_T", false),
                    new Effect("SELECT 'x' AS \"status\"", false), new Effect("SELECT 1; SELECT 2, 3", false));
            List<List<Object>> told = new ArrayList<>();
            for (Sessions.Session s : List.of(jdbc, adbc)) {
                List<Object> each = new ArrayList<>();
                try (var run = com.legend.base.RunScope.enter()) {
                    for (Effect e : effects) {
                        PlannedSql statement = PlannedSql.fromPlan(e.sql());
                        each.add(s.statements().execute(statement));
                        if (e.change()) {
                            each.add(s.statements().update(statement, List.of(), List.of()));
                        }
                    }
                }
                told.add(each);
            }
            assertEquals(told.get(0), told.get(1));
            assertEquals("0", one(adbc, "SELECT COUNT(*)::VARCHAR FROM LITE_ADBC_T"));

            char mark = '\u001F';
            for (String failing : List.of("SELECT n FROM lite_no_such_table", "SELEC 1", "SELECT 1 / 0", "SELECT 'x'::INT",
                    "SELECT (1 / (900000 - SEQ4()))::VARCHAR FROM TABLE(GENERATOR(ROWCOUNT => 1000000))",
                    "SELECT CAST('" + mark + "lite: ''said'' so" + mark + "' AS INT)")) {
                List<DataError> met = new ArrayList<>();
                for (Sessions.Session s : List.of(jdbc, adbc)) {
                    met.add(assertThrows(DataError.class, () -> on(s).texts(failing), failing));
                }
                assertEquals(met.get(0).getMessage(), met.get(1).getMessage(), failing);
                assertEquals(met.get(0).sqlState(), met.get(1).sqlState(), failing);
                assertEquals(met.get(0).kind(), met.get(1).kind(), failing);
            }
        }
    }

    /** A kept connection, its setup once; the request's transaction ended with it; a killed one replaced; and one of a
     *  session in no schema as alive as any. */
    @Test
    void itsConnectionsArePooledAsAnyServers() throws Exception {
        String id;
        try (Sessions.Session s = adbc()) {
            id = one(s, "SELECT CURRENT_SESSION()");
            on(s).execute("CREATE OR REPLACE TEMPORARY TABLE LITE_ADBC_HELD(N INT)");
        }
        try (Sessions.Session s = adbc()) {
            assertEquals(id, one(s, "SELECT CURRENT_SESSION()"), "the connection is kept");
            java.util.Objects.requireNonNull(AdbcSessions.adbcOf(s)).setAutoCommit(false);
            on(s).execute("INSERT INTO LITE_ADBC_HELD VALUES (1)");
        }
        try (Sessions.Session s = adbc()) {
            assertEquals(id, one(s, "SELECT CURRENT_SESSION()"));
            assertEquals("0", one(s, "SELECT COUNT(*)::VARCHAR FROM LITE_ADBC_HELD"), "rolled back");
        }
        one(jdbc, "SELECT SYSTEM$ABORT_SESSION(" + id + ")");
        Thread.sleep(600);   // past the half second a connection just given back is lent unasked
        try (Sessions.Session s = adbc()) {
            assertNotEquals(id, one(s, "SELECT CURRENT_SESSION()"), "a killed one is not lent");
        }
        Adbc nowhere = new Adbc() {
            @Override
            public Map<String, String> options(String url) {
                Map<String, String> options = super.options(url);
                options.remove("adbc.snowflake.sql.schema");
                return options;
            }
        };
        String first;
        try (Sessions.Session s = Sessions.pooled(NOWHERE, nowhere, OPENING)) {
            first = one(s, "SELECT CURRENT_SESSION()");
        }
        Thread.sleep(600);
        try (Sessions.Session s = Sessions.pooled(NOWHERE, nowhere, OPENING)) {
            assertEquals(first, one(s, "SELECT CURRENT_SESSION()"), "kept, whatever schema it is in");
        }
    }

    /** A stop reaches the server, before the first row and between two. */
    @Test
    void aStopReachesTheServer() throws Exception {
        try (Sessions.Session s = adbc()) {
            com.legend.base.RunControl control = new com.legend.base.RunControl();
            Thread stopper = Thread.ofPlatform().start(() -> {
                try {
                    Thread.sleep(2_000);
                } catch (InterruptedException e) {
                    return;
                }
                control.stop(com.legend.base.RunControl.Reason.GONE);
            });
            long start = System.nanoTime();
            assertThrows(RuntimeException.class, () -> {
                try (var run = com.legend.base.RunScope.enter(java.util.UUID.randomUUID(), control)) {
                    s.statements().query(PlannedSql.fromPlan("SELECT SYSTEM$WAIT(60)"), List.of(), List.of(), row -> { });
                }
            });
            stopper.join();
            assertTrue(System.nanoTime() - start < 30_000_000_000L, "the server was told to stop");
            assertEquals("1", one(s, "SELECT '1'"), "and its connection serves the next");

            com.legend.base.RunControl later = new com.legend.base.RunControl();
            int[] read = new int[1];
            assertThrows(RuntimeException.class, () -> {
                try (var run = com.legend.base.RunScope.enter(java.util.UUID.randomUUID(), later)) {
                    s.statements().query(PlannedSql.fromPlan("SELECT RANDSTR(20, RANDOM()) FROM TABLE(GENERATOR(ROWCOUNT =>"
                            + " 1000000))"), List.of(), List.of(), row -> {
                        if (++read[0] == 10) {
                            later.stop(com.legend.base.RunControl.Reason.GONE);
                        }
                    });
                }
            });
            assertTrue(read[0] < 100, "no row after the stop: " + read[0]);
            assertEquals("1", one(s, "SELECT '1'"));
        }
    }

    private static int deep(int n) {
        return n == 0 ? 0 : 1 + deep(n + 1);
    }

    /** The driver is a Go library: its runtime, in this process from its first call, handles the signals the JVM reads a
     *  null dereference, a full stack and a safepoint by, and hands the JVM its own. */
    @Test
    void itsGoRuntimeLeavesTheJvmItsSignals() throws Exception {
        try (Sessions.Session s = adbc()) {
            String[] half = new String[1000];
            for (int i = 0; i < half.length; i += 2) {
                half[i] = "x";
            }
            for (int round = 0; round < 5; round++) {
                int missed = 0;
                for (int i = 0; i < 20_000_000; i++) {   // compiled, its null check a signal
                    try {
                        missed += half[i % half.length].length() - 1;
                    } catch (NullPointerException e) {
                        missed++;
                    }
                }
                assertEquals(10_000_000, missed);
                assertThrows(StackOverflowError.class, () -> deep(1));
                System.gc();
                assertEquals("1", one(s, "SELECT '1'"));
            }
        }
    }
}
