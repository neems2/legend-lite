// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcResult;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowValue;
import com.legend.error.DataError;
import com.legend.error.NotImplementedException;
import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.model.ConnectionDefinition;
import com.legend.sql.SqlType;
import com.legend.testbackend.TestBackends;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

/**
 * THE ONE ROUTE OVER DATABRICKS (2026-12-20): a SQL warehouse read through its ADBC driver (adbc-drivers/databricks, over
 * Databricks' own Go client) by the classes DuckDB, PostgreSQL and Snowflake are read through, and by nothing of its own
 * but {@link Route} and {@link Adbc}. Each case is asked through today's JDBC driver and through ADBC, and every one that
 * differs is told, not the first alone: a run costs money. A difference known and measured is held with both its answers.
 * It reads only: no statement here makes or changes a table. Run by hand, as {@code SnowflakeAdbcTest} is.
 */
final class DatabricksAdbcTest {

    /** What Databricks adds to the one route, each a fact of its driver (go/v0.5.0). */
    static final class Route implements AdbcRoute {

        private static final String NAMED = "Spark:DataType:SqlName";

        private final DatabaseConnector connector;

        Route(DatabaseConnector connector) {
            this.connector = connector;
        }

        @Override
        public DatabaseConnector connector() {
            return connector;
        }

        /** The server's own name for a column's type, which it writes in each field of its answer. A part of a list, a
         *  struct or a map has none, and is told by Arrow's format. */
        @Override
        public String typeName(ArrowField f) {
            String named = f.metadata().get(NAMED);
            return named != null ? named : "part of Arrow format " + f.format();
        }

        /** As its JDBC driver says: its {@code TIMESTAMP}, an instant Arrow says is of the zone UTC, is a date-time, every
         *  session's zone being UTC ({@code SqlDialect.sessionSetup}); a variant, which comes as its JSON text, is none. */
        @Override
        public @com.legend.base.Nullable SqlType sqlType(ArrowField f) {
            return switch (typeName(f)) {
                case "TIMESTAMP" -> SqlType.Scalar.TIMESTAMP;
                case "VARIANT" -> null;
                default -> AdbcRoute.super.sqlType(f);
            };
        }

        /** It casts each parameter to the type Arrow says it is, so a null is given its plan's; it binds no list. */
        @Override
        public ArrowValue bound(ArrowValue value) {
            return switch (value) {
                case ArrowValue.None none -> AdbcRoute.typed(none);
                case ArrowValue.One one -> one;
                case ArrowValue.Many many -> throw new NotImplementedException("a list of " + many.element()
                        + " parameter: Databricks' ADBC driver binds none");
            };
        }

        /** The server's words alone, without what its driver and the client beneath it write before them. */
        @Override
        public String message(AdbcException failure) {
            return words(AdbcRoute.super.message(failure));
        }

        static String words(String message) {
            return message.replaceFirst("^\\[Databricks] failed to execute (query|update): databricks: execution error: "
                    + "failed to execute query: (unexpected operation state [A-Z_]+: )?", "").strip();
        }
    }

    /** What Databricks' connector says to be read so; every other fact is the product's connector's. */
    static final class Adbc implements AdbcConnector {

        private final AdbcRoute route = new Route(this);

        @Override
        public String entryPoint() {
            return "AdbcDriverDatabricksInit";
        }

        @Override
        public AdbcRoute route() {
            return route;
        }

        @Override
        public Map<String, String> options(String url) {
            return TestBackends.of(DATABRICKS).adbcOptions();
        }

        @Override
        public DatabaseType type() {
            return DatabricksConnector.INSTANCE.type();
        }

        @Override
        public String jdbcProduct() {
            return DatabricksConnector.INSTANCE.jdbcProduct();
        }

        @Override
        public Sessions.Opening opening(com.legend.executionplan.Connection def) {
            return DatabricksConnector.INSTANCE.opening(def);
        }

        @Override
        public boolean inProcess() {
            return DatabricksConnector.INSTANCE.inProcess();
        }

        @Override
        public boolean abortsTransactionOnError() {
            return DatabricksConnector.INSTANCE.abortsTransactionOnError();
        }

        /** No: its driver refuses to put auto-commit off, and offers neither a commit nor a rollback. */
        @Override
        public boolean takesTransactions() {
            return false;
        }
    }

    private static final ConnectionDefinition.DatabaseType DATABRICKS = ConnectionDefinition.DatabaseType.Databricks;
    private static final Adbc ADBC = new Adbc();
    private static final ExecutionPlan.Target TARGET = new ExecutionPlan.Target(new ExecutionPlan.Database.Platform(
            com.legend.planner.ConnectionPlans.type(DATABRICKS), null), List.of(), List.of(), null,
            TestBackends.settings(DATABRICKS), null);

    /** Each driver's one session, opened as a test first asks: a login takes seconds, a warehouse at rest minutes. */
    private static Sessions.Session jdbc;
    private static Sessions.Session adbc;

    private static List<Sessions.Session> both() {
        if (adbc == null) {
            List<PlannedSql> opening = PlannedSql.allFromPlan(
                    com.legend.database.Databases.dialect(DATABRICKS).sessionSetup());
            jdbc = TestBackends.of(DATABRICKS).openSystemSession();
            try (var run = com.legend.base.RunScope.enter()) {
                for (PlannedSql statement : opening) {
                    jdbc.statements().execute(statement);
                }
            }
            AdbcSessions.Link link = ADBC.connect("databricks:the test account");
            link.setUp(opening);
            adbc = link.session();
        }
        return List.of(jdbc, adbc);
    }

    @AfterAll
    static void bothAreClosed() {
        for (Sessions.Session s : new Sessions.Session[] {adbc, jdbc}) {
            if (s != null) {
                s.close();
            }
        }
    }

    /** One question asked of a session: what it answers, as one text. */
    private interface Asked {
        String of(Sessions.Session s) throws Exception;
    }

    /** Each case through both drivers, told as it is met, and every one that differs named at the end. */
    private static final class Compared {
        private final List<String> differ = new ArrayList<>();
        private int cases;

        private List<String> answered(Asked asked) {
            List<String> answered = new ArrayList<>();
            for (Sessions.Session s : both()) {
                String answer;
                try {
                    answer = asked.of(s);
                } catch (DataError e) {
                    answer = "failed: " + e.kind() + " | " + e.sqlState() + " | "
                            + serversWords(String.valueOf(e.getMessage()));
                } catch (Exception e) {
                    answer = "refused: " + e.getClass().getSimpleName() + " | " + e.getMessage();
                }
                answered.add(answer);
            }
            cases++;
            return answered;
        }

        /** A case not alike, both answers known: {@code jdbc} is in the one, and {@code adbc} is the other. */
        void known(String what, String jdbc, String adbc, Asked asked) {
            List<String> answered = answered(asked);
            boolean held = answered.get(0).contains(jdbc) && answered.get(1).equals(adbc);
            System.out.println((held ? "[known] " : "[DIFFER] ") + what + "\n    jdbc: " + cut(answered.get(0))
                    + "\n    adbc: " + cut(answered.get(1)));
            if (!held) {
                differ.add(what);
            }
        }

        void ask(String what, Asked asked) {
            List<String> answered = answered(asked);
            if (answered.get(0).equals(answered.get(1))) {
                System.out.println("[alike] " + what + " = " + cut(answered.get(0)));
            } else {
                int at = 0;
                while (at < Math.min(answered.get(0).length(), answered.get(1).length())
                        && answered.get(0).charAt(at) == answered.get(1).charAt(at)) {
                    at++;
                }
                int from = Math.max(0, at - 60);
                System.out.println("[DIFFER] " + what + "\n    jdbc: " + cut(answered.get(0).substring(from))
                        + "\n    adbc: " + cut(answered.get(1).substring(from)));
                differ.add(what);
            }
        }

        void told() {
            System.out.println("[TOLD] " + cases + " cases, " + differ.size() + " differ");
            assertEquals(List.of(), differ, "alike through both drivers");
        }

        private static String cut(String s) {
            return s.length() > 420 ? s.substring(0, 420) + "... (" + s.length() + ")" : s;
        }
    }

    private static String rows(Sessions.Session s, String sql, List<ExecutionPlan.Column> columns, int capacity)
            throws Exception {
        List<List<Object>> read = JdbcDecodeCases.rows(s, DATABRICKS, sql, columns, capacity);
        return read.size() + " rows: " + read;
    }

    private static String text(Sessions.Session s, String sql, List<ExecutionPlan.Slot> slots,
            List<PlanParameters.Checked> values) throws Exception {
        List<String> texts = new ArrayList<>();
        try (var run = com.legend.base.RunScope.enter()) {
            Statements st = s.statements();
            st.check(TARGET);
            st.query(PlannedSql.fromPlan(sql), slots, values, texts::add);
        }
        return texts.toString();
    }

    private static int deep(int n) {
        return n == 0 ? 0 : 1 + deep(n + 1);
    }

    /** Asked of no account: its library fills ADBC's table, a database of it opens, and its Go runtime, in this process
     *  from its first call, leaves the JVM the signals it reads a null, a full stack and a safepoint by. */
    @Test
    void itsLibraryLoadsAndLeavesTheJvmItsSignals() throws Exception {
        var driver = AdbcDatabases.driver("Databricks", java.util.Objects.requireNonNull(
                AdbcDatabases.named(ADBC.library()), "name its library: --jvmopt=-D" + ADBC.library() + "=FILE"),
                ADBC.entryPoint());
        try (var database = driver.open(Map.of("databricks.server_hostname", "localhost", "databricks.http_path", "/none",
                "databricks.access_token", "none", "databricks.auth_type", "pat"))) {
            String[] half = new String[1000];
            for (int i = 0; i < half.length; i += 2) {
                half[i] = "x";
            }
            for (int round = 0; round < 3; round++) {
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
            }
        }
        assertThrows(AdbcException.class, () -> driver.open(Map.of("databricks.no_such_option", "x")));
    }

    /** What Arrow says each of Databricks' types is, told alone; then each column as it reports itself. */
    @Test
    void itsColumnsReportThemselvesAlike() throws Exception {
        Map<String, String> types = new LinkedHashMap<>();
        types.put("c_tiny", "CAST(1 AS TINYINT)");
        types.put("c_small", "CAST(1 AS SMALLINT)");
        types.put("c_int", "CAST(1 AS INT)");
        types.put("c_big", "CAST(1 AS BIGINT)");
        types.put("c_float", "CAST(1.5 AS FLOAT)");
        types.put("c_double", "CAST(1.5 AS DOUBLE)");
        types.put("c_decimal", "CAST(1.5 AS DECIMAL(18,3))");
        types.put("c_whole", "CAST(1 AS DECIMAL(38,0))");
        types.put("c_string", "'x'");
        types.put("c_boolean", "true");
        types.put("c_binary", "CAST('x' AS BINARY)");
        types.put("c_date", "DATE'2024-01-02'");
        types.put("c_timestamp", "TIMESTAMP'2024-01-02 03:04:05.123456'");
        types.put("c_ntz", "TIMESTAMP_NTZ'2024-01-02 03:04:05.123456'");
        types.put("c_array", "array(1, 2)");
        types.put("c_struct", "named_struct('a', 1, 'b', 'x')");
        types.put("c_map", "map('k', 1)");
        types.put("c_variant", "parse_json('{\"a\": 1}')");
        types.put("c_null", "CAST(NULL AS INT)");
        List<String> each = types.entrySet().stream().map(e -> e.getValue() + " AS " + e.getKey()).toList();
        String all = "SELECT " + String.join(", ", each);
        AdbcConnection c = java.util.Objects.requireNonNull(AdbcSessions.adbcOf(both().get(1)));
        try (AdbcStatement st = c.statement()) {
            st.sql(all);
            try (AdbcResult answer = st.query()) {
                for (ArrowField f : answer.fields()) {
                    System.out.println("[arrow] " + f.name() + " " + f.format() + " " + f.kind() + " zone=" + f.zone()
                            + " nullable=" + f.nullable() + " metadata=" + f.metadata() + " children="
                            + f.children().stream().map(k -> k.name() + ":" + k.format()).toList());
                }
            }
        }
        Compared compared = new Compared();
        for (String one : each) {
            // a map is a text to JDBC, its type code a VARCHAR's; through ADBC it is a map
            if (one.endsWith("c_map")) {
                compared.known("reported " + one, "MAP<STRING, INT> VARCHAR", "[c_map MAP<STRING, INT> null]",
                        s -> reported(s, "SELECT " + one));
            } else {
                compared.ask("reported " + one, s -> reported(s, "SELECT " + one));
            }
        }
        compared.ask("reported of no row", s -> reported(s, "SELECT CAST(id AS DECIMAL(18,3)) AS d, id AS i FROM range(5)"
                + " WHERE id > 9"));
        compared.told();
    }

    /** Each column's name, the server's word for its type, and lite's; whether it may be null apart, since the JDBC driver
     *  says so of every one, where ADBC says what the server does. */
    private static String reported(Sessions.Session s, String sql) {
        try (var run = com.legend.base.RunScope.enter()) {
            return s.statements().columns(PlannedSql.fromPlan(sql)).stream()
                    .map(r -> r.name() + " " + r.driverType() + " " + r.type()).toList().toString();
        }
    }

    /** What its fields and its failures said on the account (2026-12-20), read by the route with no account. */
    @Test
    void itsRouteReadsWhatItsDriverSays() {
        record Said(String format, ArrowField.Kind kind, int width, String zone, String named, SqlType type) { }
        for (Said f : List.of(new Said("i", ArrowField.Kind.INTEGER, 32, null, "INT", SqlType.Scalar.INTEGER),
                new Said("l", ArrowField.Kind.INTEGER, 64, null, "BIGINT", SqlType.Scalar.BIGINT),
                new Said("f", ArrowField.Kind.FLOAT, 32, null, "FLOAT", SqlType.Scalar.DOUBLE),
                new Said("u", ArrowField.Kind.TEXT, 0, null, "STRING", SqlType.Scalar.VARCHAR),
                new Said("u", ArrowField.Kind.TEXT, 0, null, "VARIANT", null),
                new Said("tsu:UTC", ArrowField.Kind.TIMESTAMP, 64, "UTC", "TIMESTAMP", SqlType.Scalar.TIMESTAMP),
                new Said("tsu:", ArrowField.Kind.TIMESTAMP, 64, null, "TIMESTAMP_NTZ", SqlType.Scalar.TIMESTAMP),
                new Said("+l", ArrowField.Kind.LIST, 0, null, "ARRAY<INT>", null))) {
            Statements.Reported reported = ADBC.route().reported(new ArrowField("c", f.format(), f.kind(), f.width(), 0, 0,
                    f.kind() == ArrowField.Kind.TIMESTAMP ? ArrowField.Unit.MICROSECOND : null, f.zone(), false,
                    Map.of("Spark:DataType:SqlName", f.named()), List.of(), null));
            assertEquals(new Statements.Reported("c", f.named(), f.type(), false), reported);
        }
        String wrapped = "[Databricks] failed to execute query: databricks: execution error: failed to execute query: ";
        assertEquals("[DIVIDE_BY_ZERO] Division by zero.", Route.words(wrapped
                + "unexpected operation state ERROR_STATE: [DIVIDE_BY_ZERO] Division by zero."));
        assertEquals("[PARSE_SYNTAX_ERROR] Syntax error at or near 'SELEC'.\n^^^", Route.words(wrapped
                + "unexpected operation state ERROR_STATE: \n[PARSE_SYNTAX_ERROR] Syntax error at or near 'SELEC'.\n^^^\n"));
        assertEquals("context canceled", Route.words(wrapped + "context canceled"));
        String told = "[TABLE_OR_VIEW_NOT_FOUND] The table `t` cannot be found.";
        assertEquals(told, serversWords("Statement execution failed 01f1-6f9e -> SELECT n\nFROM t\nFAILED. Error Message: "
                + told + ", Error code: BAD_REQUEST"));
    }

    /** What the server said, in a failure as either driver tells it: its JDBC driver writes the statement and its id
     *  before the server's words, and a code after them. */
    private static String serversWords(String message) {
        return message.replaceFirst("(?s)^(.*)Statement execution failed \\S+ -> .*?\nFAILED\\. Error Message: ", "$1")
                .replaceFirst("\\s*, Error code: [A-Z_]+$", "").strip();
    }

    /** Every kind of cell a plan's column declares, its nulls among its rows. */
    @Test
    void everyCellIsTheOneItsJdbcDriverAnswers() {
        record Kind(String sql, ExecutionPlan.Column column) { }
        String variant = "meta::pure::metamodel::variant::Variant";
        List<Kind> kinds = List.of(
                new Kind("CAST(mod(id, 100) - 50 AS INT)", JdbcDecodeCases.opt("v", "Integer", "BIGINT")),
                new Kind("id * -1000000007", JdbcDecodeCases.opt("v", "Integer", "BIGINT")),
                new Kind("CAST(9223372036854775707 + CAST(id AS DECIMAL(38,0)) AS DECIMAL(38,0))",
                        JdbcDecodeCases.opt("v", "Integer", "BIGINT")),
                new Kind("id / 3.0E0", JdbcDecodeCases.opt("v", "Float", "DOUBLE")),
                new Kind("CAST('NaN' AS DOUBLE)", JdbcDecodeCases.opt("v", "Float", "DOUBLE")),
                new Kind("CAST(id / 7.0 AS DECIMAL(18,3))", JdbcDecodeCases.opt("v", "Decimal", "DECIMAL(18,3)")),
                new Kind("CAST(id / -7.0 AS DECIMAL(38,10))", JdbcDecodeCases.opt("v", "Decimal", "DECIMAL(38,10)")),
                new Kind("concat('n', id, 'é😀')", JdbcDecodeCases.opt("v", "String", "VARCHAR")),
                new Kind("mod(id, 2) = 0", JdbcDecodeCases.opt("v", "Boolean", "BOOLEAN")),
                new Kind("date_add(DATE'1890-01-01', CAST(id * 300 AS INT))", JdbcDecodeCases.opt("v", "StrictDate", "DATE")),
                new Kind("TIMESTAMP'1969-12-31 23:59:00.123456' + make_interval(0, 0, 0, 0, 0, 0, id)",
                        JdbcDecodeCases.opt("v", "DateTime", "TIMESTAMP")),
                new Kind("TIMESTAMP'9999-12-31 23:59:59.999999' - make_interval(0, 0, 0, CAST(id AS INT))",
                        JdbcDecodeCases.opt("v", "DateTime", "TIMESTAMP")),
                new Kind("TIMESTAMP'0001-01-01 00:00:00.000001' + make_interval(0, 0, 0, CAST(id AS INT))",
                        JdbcDecodeCases.opt("v", "DateTime", "TIMESTAMP")),
                new Kind("TIMESTAMP_NTZ'1969-12-31 23:59:00.123456' + make_interval(0, 0, 0, 0, 0, 0, id)",
                        JdbcDecodeCases.opt("v", "DateTime", "TIMESTAMP")),
                new Kind("parse_json(concat('{\"b\": ', id, ', \"a\": [1.50, null, \"x\"]}'))",
                        JdbcDecodeCases.opt("v", variant, "JSON")),
                new Kind("to_json(parse_json(concat('{\"b\": ', id, ', \"a\": [1.50, null]}')))",
                        JdbcDecodeCases.opt("v", variant, "JSON")),
                new Kind("array(id, id + 1, NULL)", JdbcDecodeCases.many("v", "Integer", "ARRAY<BIGINT>")),
                new Kind("array(concat('a\"', id), 'b')", JdbcDecodeCases.many("v", "String", "ARRAY<VARCHAR>")),
                new Kind("array(CAST(id AS DOUBLE) / 4)", JdbcDecodeCases.many("v", "Float", "ARRAY<DOUBLE>")),
                new Kind("array(CAST(id AS DECIMAL(18,3)))", JdbcDecodeCases.many("v", "Decimal", "ARRAY<DECIMAL(18,3)>")));
        Compared compared = new Compared();
        compared.ask("the session's zone", s -> text(s, "SELECT current_timezone()", List.of(), List.of()));
        ExecutionPlan.Column id = JdbcDecodeCases.col("i", "Integer", "BIGINT");
        // a date in a list its JDBC driver answers as a count of days
        compared.known("array(DATE'2024-01-01')", "[[[19723]]]", "1 rows: [[[2024-01-01]]]", s -> rows(s,
                "SELECT array(DATE'2024-01-01') AS v", List.of(JdbcDecodeCases.many("v", "StrictDate", "ARRAY<DATE>")), 1));
        for (Kind k : kinds) {
            String sql = "SELECT id AS i, CASE WHEN mod(id, 5) = 3 THEN NULL ELSE " + k.sql() + " END AS v FROM range(200)"
                    + " ORDER BY id";
            compared.ask(k.sql() + " as " + k.column().slot(), s -> rows(s, sql, List.of(id, k.column()), 4096));
        }
        for (int capacity : new int[] {3, 4096}) {
            compared.ask("no row, in batches of " + capacity, s -> rows(s, "SELECT id AS i FROM range(5) WHERE id > 9",
                    List.of(id), capacity));
            compared.ask("5000 rows, in batches of " + capacity, s -> rows(s, "SELECT id AS i, concat('n', id) AS v FROM"
                    + " range(5000) ORDER BY id", List.of(id, kinds.get(7).column()), capacity));
        }
        compared.told();
    }

    /** Each value a plan binds, and the type Databricks takes it for. */
    @Test
    void itsParametersAreBoundAsItsJdbcDriverBindsThem() {
        java.util.function.Function<String, ExecutionPlan.Slot> one = type -> new ExecutionPlan.Slot("p",
                new ExecutionPlan.Binding.One(type, null));
        ExecutionPlan.Slot dated = new ExecutionPlan.Slot("p", new ExecutionPlan.Binding.One("TIMESTAMP",
                new ExecutionPlan.AsText()));
        record Bound(String type, Object value) { }
        Compared compared = new Compared();
        for (Bound b : List.of(new Bound("VARCHAR", "é'\\\"😀"), new Bound("VARCHAR", ""),
                new Bound("BIGINT", 9_007_199_254_740_993L), new Bound("DOUBLE", 1.5), new Bound("DOUBLE", 1.0E300))) {
            List<ExecutionPlan.Slot> slot = List.of(one.apply(b.type()));
            List<PlanParameters.Checked> value = List.of(new PlanParameters.One(b.value()));
            compared.ask("typeof " + b, s -> text(s, "SELECT typeof(?)", slot, value));
            compared.ask("the text of " + b, s -> text(s, "SELECT CAST(? AS STRING)", slot, value));
        }
        // a Boolean and a Decimal its JDBC driver binds none of; through ADBC a Decimal is its own digits and scale
        String unbound = "Not supported object type";
        compared.known("a Boolean", unbound, "[true boolean]", s -> text(s, "SELECT concat(CAST(? AS STRING), ' boolean')",
                List.of(one.apply("BOOLEAN")), List.of(new PlanParameters.One(true))));
        record Exact(String value, String type, String times, String plus, String over, String sum) { }
        for (Exact e : List.of(
                new Exact("1.50", "decimal(3,2)", "3.75000 decimal(22,5)", "4.000 decimal(19,3)", "0.500000 decimal(7,6)",
                        "1.50 decimal(13,2)"),
                new Exact("0.123456789", "decimal(9,9)", "0.308641972500 decimal(28,12)", "2.623456789 decimal(25,9)",
                        "0.04115226300 decimal(11,11)", "0.123456789 decimal(19,9)"),
                new Exact("-12345678901234567890.12", "decimal(22,2)", "-30864197253086419725.30000 decimal(38,5)",
                        "-12345678901234567887.620 decimal(24,3)", "-4115226300411522630.040000 decimal(26,6)",
                        "-12345678901234567890.12 decimal(32,2)"),
                new Exact("100", "decimal(3,0)", "250.000 decimal(22,3)", "102.500 decimal(19,3)",
                        "33.333333 decimal(9,6)", "100 decimal(13,0)"))) {
            Map<String, String> asked = new LinkedHashMap<>();
            asked.put("?", e.value() + " " + e.type());
            asked.put("? * CAST(2.5 AS DECIMAL(18,3))", e.times());
            asked.put("? + CAST(2.5 AS DECIMAL(18,3))", e.plus());
            asked.put("? / 3", e.over());
            asked.put("sum(?)", e.sum());
            asked.forEach((math, answer) -> compared.known(math + " of " + e.value(), unbound, "[" + answer + "]",
                    s -> text(s, "SELECT concat(CAST(" + math + " AS STRING), ' ', typeof(" + math + "))",
                            java.util.Collections.nCopies(2, one.apply("DECIMAL")),
                            java.util.Collections.nCopies(2, new PlanParameters.One(new BigDecimal(e.value()))))));
        }
        for (String type : List.of("VARCHAR", "BIGINT", "DOUBLE", "BOOLEAN", "DECIMAL")) {
            compared.ask("a null " + type, s -> text(s, "SELECT CAST(coalesce(CAST(? AS STRING), 'none') AS STRING)",
                    List.of(one.apply(type)), List.of(new PlanParameters.None())));
        }
        compared.ask("a date-time's text", s -> text(s, "SELECT CAST(CAST(? AS TIMESTAMP) AS STRING)", List.of(dated),
                List.of(new PlanParameters.One(LocalDateTime.of(9999, 12, 31, 1, 2, 3, 123456000)))));
        for (String marked : List.of("SELECT concat('?', ?, 'a:b')", "SELECT concat(?, `x:y?`) FROM (SELECT 'z' AS `x:y?`)",
                "SELECT concat(?, 'it\\'s ? :p') -- is it? :q", "SELECT concat(?, CAST(1::int AS STRING))",
                "SELECT concat(?, CAST(parse_json('{\"a\": 7}'):a AS STRING))")) {
            compared.ask("markers in " + marked, s -> text(s, marked, List.of(one.apply("VARCHAR")),
                    List.of(new PlanParameters.One("v"))));
        }
        compared.told();
    }

    /** Statements of lite's own, planned and run through both drivers: Decimal arithmetic, and every kind of parameter. */
    @Test
    void aPlanAnswersAlike() {
        String t = "#>{e::DB.t}#->";
        Map<String, Map<String, Object>> plans = new LinkedHashMap<>();
        for (String query : List.of("extend(~v: r|$r.amount * $r.rate)->select(~[id, v])",
                "extend(~v: r|$r.amount / $r.rate)->select(~[id, v])", "extend(~v: r|$r.amount + $r.rate)->select(~[id, v])",
                "extend(~v: r|$r.amount->round(1))->select(~[id, v])",
                "groupBy(~[live], ~v: x|$x.amount: y|$y->sum())->select(~[live, v])",
                "groupBy(~[live], ~v: x|$x.amount * $x.rate: y|$y->sum())->select(~[live, v])",
                "groupBy(~[live], ~v: x|$x.amount: y|$y->average())->select(~[live, v])",
                "extend(~v: r|$r.at->adjust(3, DurationUnit.DAYS))->select(~[id, at, v])")) {
            plans.put("|" + t + query, Map.of());
        }
        plans.put("{p: DateTime[1]|" + t + "filter(r|$r.at >= $p)->select(~[id, at])}",
                Map.of("p", LocalDateTime.of(2024, 2, 1, 0, 0, 0, 123456000)));
        plans.put("{p: StrictDate[1]|" + t + "filter(r|$r.day == $p)->select(~[id, day])}",
                Map.of("p", LocalDate.of(2024, 1, 11)));
        plans.put("{p: String[1], q: Float[1]|" + t + "filter(r|($r.name->toOne() != $p) && ($r.price < $q))"
                + "->select(~[id, price])}", Map.of("p", "n1", "q", 1.0));
        Compared compared = new Compared();
        plans.forEach((query, given) -> compared.ask(query, s -> planned(s, query, given)));
        String unbound = "Not supported object type";
        compared.known("a Decimal compared", unbound, "4 rows: [[37, 41.625], [38, 42.750], [39, 43.875], [40, 45.000]]",
                s -> planned(s, "{p: Decimal[1]|" + t + "filter(r|$r.amount > $p)->select(~[id, amount])}",
                        Map.of("p", new BigDecimal("40.500"))));
        compared.known("a Decimal's math", unbound, "2 rows: [[1, 0.262345676625], [2, 0.401234564250]]",
                s -> planned(s, "{p: Decimal[1]|" + t + "filter(r|$r.id <= 2)->extend(~v: r|$r.amount * $p + $p)"
                        + "->select(~[id, v])}", Map.of("p", new BigDecimal("0.123456789"))));
        compared.known("a Decimal's text", unbound, "1 rows: [[1, 1.50]]", s -> planned(s, "{p: Decimal[1]|" + t
                + "filter(r|$r.id == 1)->extend(~d: r|$p)->extend(~s: r|$r.d->toString())->select(~[id, s])}",
                Map.of("p", new BigDecimal("1.50"))));
        compared.known("a Boolean", unbound, "5 rows: [[10, true], [2, true], [4, true], [6, true], [8, true]]",
                s -> planned(s, "{p: Boolean[1], n: Integer[1]|" + t + "filter(r|$r.live == $p)->filter(r|$r.id <= $n)"
                        + "->select(~[id, live])}", Map.of("p", true, "n", 10L)));
        // a list its driver binds none of: refused by name before anything is sent
        String list = "{p: Integer[*]|" + t + "filter(r|$r.id->in($p))->select(~[id, name])}";
        System.out.println("[list] adbc: " + assertThrows(NotImplementedException.class,
                () -> planned(both().get(1), list, Map.of("p", List.of(3L, 5L)))).getMessage());
        compared.told();
    }

    private static String planned(Sessions.Session s, String query, Map<String, Object> given) throws Exception {
        var model = com.legend.Compiler.compileModel("""
                ###Relational
                Database e::DB ( Table t ( id INTEGER NOT NULL, name VARCHAR(20), amount DECIMAL(18,3) NOT NULL,
                    rate DECIMAL(10,2) NOT NULL, price DOUBLE NOT NULL, at TIMESTAMP NOT NULL, day DATE NOT NULL,
                    live BIT NOT NULL ) )
                ###Connection
                RelationalDatabaseConnection e::Conn { store: e::DB; type: Databricks;
                    specification: Databricks { hostname: 'h'; port: '443'; protocol: 'https'; httpPath: 'p'; };
                    auth: ApiToken { apiToken: 't'; }; }
                ###Runtime
                Runtime e::RT { mappings: []; connections: [ e::DB: [ c1: e::Conn ] ]; }
                """);
        String rows = "(SELECT id, concat('n', id) AS name, CAST(id * 1.125 AS DECIMAL(18,3)) AS amount,"
                + " CAST(id * 0.07 AS DECIMAL(10,2)) AS rate, CAST(id AS DOUBLE) / 4 AS price,"
                + " TIMESTAMP'2024-01-01 00:00:00.123456' + make_interval(0, 0, 0, CAST(id AS INT)) AS at,"
                + " date_add(DATE'2024-01-01', CAST(id AS INT)) AS day, mod(id, 2) = 0 AS live FROM range(1, 41))";
        var plan = com.legend.Compiler.query(model, query).plan("e::RT");
        ExecutionPlan.Sql sql = plan.statement();
        assertTrue(sql.statement().contains("FROM `t` AS"), sql.statement());
        // the table's rows are the statement's own: nothing is made on the account
        PlannedSql sent = PlannedSql.fromPlan(sql.statement().replace("FROM `t` AS", "FROM " + rows + " AS"));
        var checked = PlanParameters.check(plan.plan().parameters(), given);
        List<PlanParameters.Checked> values = sql.slots().stream().map(slot -> checked.get(slot.parameter())).toList();
        List<String> read = new ArrayList<>();
        try (var run = com.legend.base.RunScope.enter()) {
            Statements st = s.statements();
            st.check(TARGET);
            st.batches(sent, sql.slots(), values, plan.columns(), 4096, batch -> {
                for (int r = 0; r < batch.size(); r++) {
                    read.add(String.valueOf(batch.row(r)));
                }
            });
        }
        read.sort(null);
        return read.size() + " rows: " + read;
    }

    /** A failure's kind, SQLSTATE and words, one met as a statement is sent and one as its rows are read. */
    @Test
    void itsFailuresAreTheOnesItsJdbcDriverTells() {
        char mark = '\u001F';
        Compared compared = new Compared();
        for (String failing : List.of("SELECT n FROM lite_no_such_table", "SELEC 1", "SELECT 1 / 0", "SELECT CAST('x' AS INT)",
                "SELECT CAST(1 / (900000 - id) AS STRING) FROM range(1000000)",
                "SELECT raise_error('" + mark + "lite: \"said\" so" + mark + "')")) {
            compared.ask(failing.replace(mark, '#'), s -> text(s, failing, List.of(), List.of()));
        }
        compared.told();
    }

    /** An answer past what the server hands over in its reply (its driver fetches the rest from cloud storage), read a
     *  batch at a time through each driver: as many rows, the same sum of their hashes, and how long each took. */
    @Test
    void aLargeAnswerIsWhole() {
        List<ExecutionPlan.Column> columns = List.of(JdbcDecodeCases.col("i", "Integer", "BIGINT"),
                JdbcDecodeCases.col("v", "String", "VARCHAR"));
        Compared compared = new Compared();
        compared.ask("1,000,000 rows of 72 bytes", s -> {
            long[] seen = new long[2];
            long start = System.nanoTime();
            try (var run = com.legend.base.RunScope.enter()) {
                Statements st = s.statements();
                st.check(TARGET);
                st.batches(PlannedSql.fromPlan("SELECT id AS i, sha2(CAST(id AS STRING), 256) AS v FROM range(1000000)"),
                        List.of(), List.of(), columns, 4096, batch -> {
                            for (int r = 0; r < batch.size(); r++) {
                                seen[0]++;
                                seen[1] += ((Number) java.util.Objects.requireNonNull(batch.get(r, 0))).longValue() * 31
                                        + String.valueOf(batch.get(r, 1)).hashCode();
                            }
                        });
            }
            System.out.println("[time] " + (AdbcSessions.adbcOf(s) == null ? "jdbc " : "adbc ")
                    + (System.nanoTime() - start) / 1_000_000 + " ms");
            return seen[0] + " rows, " + seen[1];
        });
        compared.told();
    }

    /** A stop before the first row and between two, the connection good for the next statement. The server ends the
     *  first by itself within a minute, were the stop never to reach it. */
    @Test
    void aStopEndsAStatement() throws Exception {
        Sessions.Session s = both().get(1);
        try (var run = com.legend.base.RunScope.enter()) {
            s.statements().execute(PlannedSql.fromPlan("SET STATEMENT_TIMEOUT = 60"));
        }
        com.legend.base.RunControl control = new com.legend.base.RunControl();
        Thread stopper = Thread.ofPlatform().start(() -> {
            try {
                Thread.sleep(3_000);
            } catch (InterruptedException e) {
                return;
            }
            control.stop(com.legend.base.RunControl.Reason.GONE);
        });
        long start = System.nanoTime();
        RuntimeException stopped = assertThrows(RuntimeException.class, () -> {
            try (var run = com.legend.base.RunScope.enter(java.util.UUID.randomUUID(), control)) {
                s.statements().query(PlannedSql.fromPlan("SELECT CAST(sum(sqrt(a.id * b.id)) AS STRING) FROM"
                        + " range(1000000) a CROSS JOIN range(1000000) b"), List.of(), List.of(), row -> { });
            }
        });
        stopper.join();
        long took = (System.nanoTime() - start) / 1_000_000;
        System.out.println("[stop] before a row: " + took + " ms, " + stopped);
        assertEquals("[1]", text(s, "SELECT '1'", List.of(), List.of()), "and its connection serves the next");

        com.legend.base.RunControl later = new com.legend.base.RunControl();
        int[] read = new int[1];
        RuntimeException between = assertThrows(RuntimeException.class, () -> {
            try (var run = com.legend.base.RunScope.enter(java.util.UUID.randomUUID(), later)) {
                s.statements().query(PlannedSql.fromPlan("SELECT sha2(CAST(id AS STRING), 256) FROM range(1000000)"),
                        List.of(), List.of(), row -> {
                            if (++read[0] == 10) {
                                later.stop(com.legend.base.RunControl.Reason.GONE);
                            }
                        });
            }
        });
        System.out.println("[stop] between rows: after " + read[0] + ", " + between);
        assertEquals("[1]", text(s, "SELECT '1'", List.of(), List.of()));
        assertTrue(read[0] < 100, "no row after the stop: " + read[0]);
        assertTrue(took < 30_000, "stopped before the server's own limit: " + took + " ms");
    }

    /** What it takes for a pool to ask whether a connection is alive: a question its driver sends the server. */
    @Test
    void itsConnectionSaysItIsAlive() throws Exception {
        AdbcConnection c = java.util.Objects.requireNonNull(AdbcSessions.adbcOf(both().get(1)));
        long start = System.nanoTime();
        ADBC.route().ask(c);
        System.out.println("[alive] " + c.currentSchema().length() + " characters, " + (System.nanoTime() - start) / 2_000_000
                + " ms each");
        assertTrue(assertThrows(AdbcException.class, () -> c.setAutoCommit(false)).notOffered());
        assertTrue(c.autoCommit());
    }

    /** What it answers is what every database answers ({@link SameOnEveryDatabase}), but an average's digits, which lite
     *  asks of a decimal and Databricks averages to 5 of them, and a sum of BIGINTs, which is one there. */
    @Test
    void itAnswersAsEveryDatabase() throws Exception {
        SameOnEveryDatabase.ask(new SameOnEveryDatabase.On("type: Databricks; specification: Databricks { hostname: 'h';"
                + " port: '443'; protocol: 'https'; httpPath: 'p'; }; auth: ApiToken { apiToken: 't'; };",
                Map.of("BIT", "BOOLEAN"),
                Map.of(SameOnEveryDatabase.AVERAGE, SameOnEveryDatabase.averaged("4.66667"),
                        SameOnEveryDatabase.PAST_A_LONG, "failed: [ARITHMETIC_OVERFLOW]",
                        // lite's dialect gives it no type for a time: an error, in words its server has not been asked for
                        SameOnEveryDatabase.TIME, "failed: ")), adbc);
    }
}
