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

    /** What Snowflake adds to the one route, each a fact of its driver (v1.17.0) measured on an account, 2026-12-20. */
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
         *  where they come as JSON (an answer of no rows, a change's, a description); an array's says JSON alone. */
        private static String type(ArrowField f) {
            if (json(f)) {
                return "ARRAY";
            }
            String named = f.metadata().get("logicalType");
            return String.valueOf(named != null ? named : f.metadata().get("SNOWFLAKE_TYPE")).toUpperCase(Locale.ROOT);
        }

        /** Whether a column is an array, the one type its driver says is JSON, in place of Snowflake's name for it. */
        private static boolean json(ArrowField f) {
            return "arrow.json".equals(f.extension());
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
                // (an array its driver says is JSON, and a null of no type one it says is a UUID: a text, as JDBC's says)
                case "TEXT", "ARRAY" -> SqlType.Scalar.VARCHAR;
                case "TIMESTAMP_NTZ" -> SqlType.Scalar.TIMESTAMP;
                case "TIMESTAMP_LTZ", "TIMESTAMP_TZ" -> SqlType.Scalar.TIMESTAMPTZ;
                case "VECTOR" -> null;
                default -> AdbcRoute.super.sqlType(f);
            };
        }

        /** A time whose count its driver hands on under the wrong unit: the unit is the scale divided by three, the count
         *  the scale's own (adbc-drivers/snowflake#255). Refused by name. A date-time's count it scales itself since its
         *  v1.14.0 (its #196): one before reads a {@code TIMESTAMP_NTZ(4)} of 2024 as 2510, and under microseconds its
         *  schema does not tell it apart, so the library given is v1.14.0's or a later one's. */
        @Override
        public Cell own(ArrowField f) {
            if (json(f)) {
                // an array's text, as its JDBC driver answers one: the slot's rule reads the list from it
                return (v, row) -> v.getString(row);
            }
            String scale = f.metadata().get("scale");
            if (scale == null || f.kind() != ArrowField.Kind.TIME) {
                return null;
            }
            boolean exact = switch (scale) {
                case "0", "3", "6", "9" -> true;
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
         *  answer of a JDBC session, loses the row without a word. A Decimal it binds as a text (v1.17.0), where JDBC's
         *  driver binds a number: exact beside a number, a Float's sum beside another such text, so none is bound. */
        @Override
        public ArrowValue bound(ArrowValue value) {
            return switch (value) {
                case ArrowValue.None none -> new ArrowValue.One(ArrowValue.Type.TEXT, null);
                case ArrowValue.One one when one.value() == null -> new ArrowValue.One(ArrowValue.Type.TEXT, null);
                case ArrowValue.One one when one.type() == ArrowValue.Type.TEXT || one.type() == ArrowValue.Type.INT64
                        || one.type() == ArrowValue.Type.FLOAT64 || one.type() == ArrowValue.Type.BOOLEAN -> one;
                case ArrowValue.One one when one.type() == ArrowValue.Type.DECIMAL -> throw new NotImplementedException(
                        "a DECIMAL parameter: Snowflake's ADBC driver binds one as a text, not as a number");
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

        /** Without the driver's own name, Snowflake's error number and the SQLSTATE written before its words, and the
         *  query's id written after them. */
        @Override
        public String message(AdbcException failure) {
            return AdbcRoute.super.message(failure).replaceFirst("^\\[snowflake] \\d{6} \\([^)]*\\): ", "")
                    .replaceFirst(" \\(query ID: [0-9a-f-]+\\)$", "");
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

        /** A date-time in microseconds, which hold every year Snowflake does: a digit past them is cut by the driver, with
         *  no word (PROPOSED, 2026-12-20: S181, refused and never cut, is the owner's to amend). */
        @Override
        public Map<String, String> options(String url) {
            Map<String, String> options = new LinkedHashMap<>(TestBackends.of(SNOWFLAKE).adbcOptions());
            options.put("adbc.snowflake.sql.client_option.max_timestamp_precision", "microseconds");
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

    /** The process's pool, back in its place at the end. */
    private static ConnectionPool processes;

    @BeforeAll
    static void bothAreOpened() {
        processes = ConnectionPool.use(new ConnectionPool(ConnectionPool.Settings.DEFAULT));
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
        ConnectionPool own = ConnectionPool.use(processes);
        own.close();
        if (jdbc != null) {
            jdbc.close();
        }
        assertEquals(0, own.open(AdbcSessions.CONNECTIONS, ACCOUNT) + own.open(AdbcSessions.CONNECTIONS, NOWHERE),
                "no session left on the account");
    }

    private static Sessions.Session adbc() {
        return AdbcSessions.pooled(ACCOUNT, ADBC, OPENING);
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

    /** A row of the table {@link #decimalMathIsWhatItsJdbcDriverAnswers} plans over, in the statement itself. */
    private static String row(int k, String a, String b, String w, double f, String n) {
        return "SELECT " + k + " AS \"K\", '" + a + "'::DECIMAL(18,3) AS \"A\", '" + b + "'::DECIMAL(10,2) AS \"B\", '" + w
                + "'::DECIMAL(38,10) AS \"W\", " + f + "::DOUBLE AS \"F\", " + (n == null ? "NULL" : "'" + n + "'")
                + "::DECIMAL(18,3) AS \"N\"";
    }

    /** What {@code sql} answers, in no order: its rows, or its failure's words. */
    private static List<String> answered(Sessions.Session s, String sql, List<ExecutionPlan.Column> columns)
            throws Exception {
        try {
            return rows(s, sql, columns, 4096).stream().map(String::valueOf).sorted().toList();
        } catch (DataError | IllegalStateException e) {
            return List.of("failed: " + e.getMessage());
        }
    }

    /** Arithmetic over Decimal columns, as lite plans it. Two answers here are limits of the statement, the same through
     *  both drivers (the design page's "Snowflake on the product path", 9 and 10): the large product fails at lite's own
     *  cast to {@code DECIMAL(18,5)}, and one of more than twelve decimals has lost the rest in Snowflake. */
    @Test
    void decimalMathIsWhatItsJdbcDriverAnswers() throws Exception {
        var model = com.legend.Compiler.compileModel("""
                ###Relational
                Database e::DB ( Table T ( K INTEGER NOT NULL, A DECIMAL(18,3) NOT NULL, B DECIMAL(10,2) NOT NULL,
                    W DECIMAL(38,10) NOT NULL, F DOUBLE NOT NULL, N DECIMAL(18,3) ) )
                ###Connection
                RelationalDatabaseConnection e::Conn { store: e::DB; type: Snowflake;
                    specification: Snowflake { name: 'D'; account: 'acct'; warehouse: 'wh'; region: 'us-east-1'; };
                    auth: SnowflakePublic { publicUserName: 'u'; privateKeyVaultReference: 'vault/k';
                        passPhraseVaultReference: 'vault/pp'; }; }
                ###Runtime
                Runtime e::RT { mappings: []; connections: [ e::DB: [ c1: e::Conn ] ]; }
                """);
        String usual = String.join(" UNION ALL ", row(1, "1234.567", "89.01", "1.1234567891", 1.5, "1.000"),
                row(1, "-0.001", "0.01", "-2.5000000001", -0.1, null),
                row(2, "99999999.999", "12345.67", "3.3333333333", 2.5, "2.500"),
                row(2, "0.250", "4.00", "0.0000000001", 0.0, null));
        String large = row(1, "100000000.000", "1000000.00", "1", 1.0, "1");
        String under = row(1, "9999999.999", "999999.99", "1", 1.0, "1");
        String wide = String.join(" UNION ALL ",
                row(1, "999999999999999.999", "1", "9999999999999999999999999999.9999999999", 1.0, "1"),
                row(2, "-999999999999999.999", "1", "-9999999999999999999999999999.9999999999", 1.0, "1"));
        String zero = row(1, "1.000", "0.00", "1", 1.0, "1");
        Map<String, List<String>> cases = new LinkedHashMap<>();
        cases.put(usual, List.of("extend(~V: r|$r.A + $r.B)->select(~[V])", "extend(~V: r|$r.A - $r.B)->select(~[V])",
                "extend(~V: r|$r.A * $r.B)->select(~[V])", "extend(~V: r|$r.A * 2)->select(~[V])",
                "extend(~V: r|$r.A * 1.5D)->select(~[V])", "extend(~V: r|$r.A * 1.5)->select(~[V])",
                "extend(~V: r|$r.A / $r.B)->select(~[V])", "extend(~V: r|$r.A->divide($r.B, 4))->select(~[V])",
                "extend(~V: r|$r.A->round(1))->select(~[V])", "extend(~V: r|$r.A->abs())->select(~[V])",
                "extend(~V: r|$r.A * $r.F)->select(~[V])", "extend(~V: r|$r.W * $r.W)->select(~[V])",
                "extend(~V: r|$r.W * $r.A)->select(~[V])", "groupBy(~[K], ~V: x|$x.A: y|$y->sum())->select(~[V])",
                "groupBy(~[K], ~V: x|$x.A * $x.B: y|$y->sum())->select(~[V])",
                "groupBy(~[K], ~V: x|$x.N: y|$y->sum())->select(~[V])",
                "groupBy(~[K], ~V: x|$x.A: y|$y->average())->select(~[V])",
                "groupBy(~[K], ~V: x|$x.N: y|$y->max())->select(~[V])",
                "groupBy(~[K], ~V: x|$x.A: y|$y->stdDevSample())->select(~[V])",
                "filter(r|$r.A * $r.B > 100.25D)->select(~[A, N])"));
        cases.put(large, List.of("extend(~V: r|$r.A * $r.B)->select(~[V])",
                "groupBy(~[K], ~V: x|$x.A * $x.B: y|$y->sum())->select(~[V])",
                "filter(r|$r.A * $r.B > 100.25D)->select(~[A])"));
        cases.put(under, List.of("extend(~V: r|$r.A * $r.B)->select(~[V])"));
        cases.put(wide, List.of("select(~[A, W])", "extend(~V: r|$r.W->abs())->select(~[V])",
                "extend(~V: r|$r.A + $r.A)->select(~[V])", "groupBy(~[K], ~V: x|$x.W: y|$y->sum())->select(~[V])",
                "extend(~V: r|$r.W * $r.W)->select(~[V])"));
        cases.put(zero, List.of("extend(~V: r|$r.A / $r.B)->select(~[V])"));
        for (Map.Entry<String, List<String>> of : cases.entrySet()) {
            for (String query : of.getValue()) {
                var plan = com.legend.Compiler.query(model, "#>{e::DB.T}#->" + query).plan("e::RT");
                assertTrue(plan.sql().contains("FROM \"T\" AS"), plan.sql());
                // the table's rows are the statement's own: nothing is made on the account
                String sql = plan.sql().replace("FROM \"T\" AS", "FROM (" + of.getKey() + ") AS");
                try (Sessions.Session adbc = adbc()) {
                    assertEquals(answered(jdbc, sql, plan.columns()), answered(adbc, sql, plan.columns()), sql);
                }
            }
        }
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
                new Kind("DATEADD(second, i, '1969-12-31 23:30:00.123456'::TIMESTAMP_NTZ)::TIMESTAMP_NTZ(9)",
                        "DateTime", "TIMESTAMP"),
                new Kind("DATEADD(day, i, '9980-12-31 23:30:00.123456'::TIMESTAMP_NTZ)::TIMESTAMP_NTZ(9)",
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

    /** A date-time of every scale and any year, to the microsecond: a digit past it is cut, as Snowflake's own cast to six
     *  digits cuts one, where JDBC's read keeps it. */
    @Test
    void aDateTimeOfAnyScaleIsReadToTheMicrosecond() throws Exception {
        StringBuilder whole = new StringBuilder("SELECT ");
        StringBuilder six = new StringBuilder("SELECT ");
        List<ExecutionPlan.Column> columns = new ArrayList<>();
        for (int scale = 0; scale <= 9; scale++) {
            String x = (scale == 0 ? "" : ", ") + "x::TIMESTAMP_NTZ(" + scale + ")";
            whole.append(x).append(" AS c").append(scale);
            six.append(x).append("::TIMESTAMP_NTZ(").append(Math.min(scale, 6)).append(") AS c").append(scale);
            columns.add(JdbcDecodeCases.opt("c" + scale, "DateTime", "TIMESTAMP"));
        }
        String from = " FROM (SELECT column1::TIMESTAMP_NTZ(9) AS x FROM VALUES ('2024-01-02 10:30:00.123456789'),"
                + " ('1969-12-31 23:59:59.987654321'), ('9999-12-31 23:59:59.123456789'),"
                + " ('1600-01-01 00:00:00.000000001'), (NULL)) ORDER BY x";
        try (Sessions.Session adbc = adbc()) {
            List<List<Object>> read = rows(adbc, whole + from, columns, 3);
            assertEquals(5, read.size());
            assertEquals(rows(jdbc, six + from, columns, 3), read);
            assertNotEquals(rows(jdbc, whole + from, columns, 3), read);
        }
    }

    /** A time its driver gives another value for: refused, not answered. */
    @Test
    void whatItsDriverGetsWrongIsRefusedByName() throws Exception {
        try (Sessions.Session adbc = adbc()) {
            List<ExecutionPlan.Column> at = List.of(JdbcDecodeCases.opt("x", "StrictTime", "TIME"));
            for (int scale : new int[] {1, 2, 4, 7, 8}) {
                String refused = assertThrows(NotImplementedException.class, () -> rows(adbc,
                        "SELECT '10:30:00.123456789'::TIME(" + scale + ") AS x", at, 3)).getMessage();
                assertEquals("Snowflake's TIME(" + scale + ") cell is not read: its ADBC driver answers another value for"
                        + " one; cast it in the SQL to TIME(9)", refused);
            }
        }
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
            assertEquals("a DECIMAL parameter: Snowflake's ADBC driver binds one as a text, not as a number",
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
        try (Sessions.Session s = AdbcSessions.pooled(NOWHERE, nowhere, OPENING)) {
            first = one(s, "SELECT CURRENT_SESSION()");
        }
        Thread.sleep(600);
        try (Sessions.Session s = AdbcSessions.pooled(NOWHERE, nowhere, OPENING)) {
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

    /** What it answers is what every database answers ({@link SameOnEveryDatabase}), but an average's digits (lite asks
     *  it of a decimal, which Snowflake averages to 7 of them) and a Float literal's type, a decimal here (the register's
     *  S20). */
    @Test
    void itAnswersAsEveryDatabase() throws Exception {
        try (Sessions.Session s = adbc()) {
            SameOnEveryDatabase.ask(new SameOnEveryDatabase.On("type: Snowflake; specification: Snowflake { name: 'D';"
                    + " account: 'acct'; warehouse: 'wh'; region: 'us-east-1'; }; auth: SnowflakePublic { publicUserName: 'u';"
                    + " privateKeyVaultReference: 'vault/k'; passPhraseVaultReference: 'vault/pp'; };",
                    Map.of("BIT", "BOOLEAN"), false,
                    Map.of(SameOnEveryDatabase.AVERAGE, SameOnEveryDatabase.averaged("4.6666667"),
                            SameOnEveryDatabase.WHOLE_OR_FLOAT, "ID Integer BIGINT Long, N Number DECIMAL(20,1) BigDecimal"
                                    + " [{\"ID\":1,\"N\":1.0},{\"ID\":2,\"N\":2.5}]")), s);
        }
    }
}
