// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowValue;
import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.model.ConnectionDefinition;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestSessions;
import com.legend.testing.EmbeddedPostgres;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * THE ONE ROUTE OVER ANOTHER VENDOR'S DRIVER AND A REAL SERVER (2026-12-20): PostgreSQL read through Apache's ADBC driver
 * by the classes DuckDB is read through, and by nothing of its own but {@link Route} and {@link Adbc}, the whole of what
 * such a database writes. Every cell is held against today's session, through PostgreSQL's JDBC driver. The driver is
 * the build's pinned one (tools/adbc, 2026-12-21), named as the product names it ({@link AdbcConnector#library}).
 *
 * <p>The product's PostgreSQL stays JDBC's until four things are settled
 * (docs/designs/2026-12-20-any-database-through-adbc.md): this driver takes {@code $1} where a plan writes {@code ?}; it
 * binds a Decimal without its last zeros, so its text is {@code 1.5} for {@code 1.50}; it reads a whole answer before its
 * first row where the statement binds a parameter; and its library has to ship.
 */
final class PostgresAdbcTest {

    /** What PostgreSQL adds to the one route: its driver answers a numeric as text, under its type's name. */
    static final class Route implements AdbcRoute {

        private final DatabaseConnector connector;

        Route(DatabaseConnector connector) {
            this.connector = connector;
        }

        @Override
        public DatabaseConnector connector() {
            return connector;
        }

        private static boolean numeric(ArrowField f) {
            return "numeric".equals(f.metadata().get("ADBC:postgresql:typname"));
        }

        @Override
        public Cell own(ArrowField f) {
            return numeric(f) ? (v, row) -> new BigDecimal(v.getString(row)) : null;
        }

        /** A null as the kind its plan gives it: sent with none, its server is asked for one, which {@code $1 IS NULL}
         *  does not say ("could not determine data type of parameter $1"). */
        @Override
        public ArrowValue bound(ArrowValue value) {
            return value instanceof ArrowValue.None none ? AdbcRoute.typed(none) : value;
        }

        /** The server's words, as {@code ERROR: division by zero}, its detail and hint after them: without what its driver
         *  did ("Failed to prepare query: "), the statement's line that failed, and the whole statement. */
        @Override
        public String message(AdbcException failure) {
            return AdbcRoute.super.message(failure).replaceFirst("(?s)\\s*\\nQuery was: .*$", "")
                    .replaceFirst("^(?:\\[libpq] )?(?:Failed to [^:]*|Execution error \\[\\w+])(?:: could not begin COPY)?: (?=[A-Z]+: )", "")
                    .replaceFirst("^([A-Z]+:)  ", "$1 ").replaceFirst("\\nLINE \\d+: [^\\n]*\\n *\\^", "").strip();
        }

        /** A statement whose command counts no row (a table made or dropped) answers its driver "unknown": its server's
         *  command tag carries a count for each command that changes rows ({@code PQcmdTuples}), and none for any other. It
         *  changed none, as its JDBC driver says. */
        @Override
        public long change(AdbcStatement statement) throws AdbcException {
            return Math.max(0, statement.update());
        }

        /** {@code $1}, {@code $2} in their order: what its server takes, and what its JDBC driver writes for each
         *  {@code ?} too. A {@code ?} in a string, a quoted name or a comment is no marker; as many are found as the plan
         *  binds, or the statement is refused. */
        @Override
        public String marked(String sql, int parameters) {
            if (parameters == 0) {
                return sql;
            }
            StringBuilder out = new StringBuilder(sql.length() + 2 * parameters);
            int found = 0;
            for (int i = 0; i < sql.length();) {
                int end = opaque(sql, i);
                if (end > i) {
                    out.append(sql, i, end);
                    i = end;
                } else if (sql.charAt(i) == '?') {
                    out.append('$').append(++found);
                    i++;
                } else {
                    out.append(sql.charAt(i++));
                }
            }
            if (found != parameters) {
                throw new IllegalStateException("the statement marks " + found + " parameters and binds " + parameters);
            }
            return out.toString();
        }

        /** The end of the string, quoted name or comment that starts at {@code at}; {@code at} where none does. */
        private static int opaque(String sql, int at) {
            char c = sql.charAt(at);
            if (c == '\'' || c == '"') {
                boolean escapes = c == '\'' && at > 0 && (sql.charAt(at - 1) == 'E' || sql.charAt(at - 1) == 'e')
                        && (at == 1 || !Character.isJavaIdentifierPart(sql.charAt(at - 2)));
                int i = at + 1;
                // (a doubled quote ends one run and starts the next: the same characters are passed over)
                while (i < sql.length() && sql.charAt(i) != c) {
                    i += escapes && sql.charAt(i) == '\\' ? 2 : 1;
                }
                return Math.min(i + 1, sql.length());
            }
            if (sql.startsWith("--", at)) {
                int line = sql.indexOf('\n', at);
                return line < 0 ? sql.length() : line;
            }
            if (sql.startsWith("/*", at)) {
                int depth = 1;
                int i = at + 2;
                while (i < sql.length() && depth > 0) {
                    if (sql.startsWith("/*", i) || sql.startsWith("*/", i)) {
                        depth += sql.charAt(i) == '/' ? 1 : -1;
                        i += 2;
                    } else {
                        i++;
                    }
                }
                return i;
            }
            if (c == '$' && (at == 0 || !Character.isJavaIdentifierPart(sql.charAt(at - 1)))) {
                int tag = at + 1;
                while (tag < sql.length() && sql.charAt(tag) != '$' && Character.isJavaIdentifierPart(sql.charAt(tag))) {
                    tag++;
                }
                if (tag < sql.length() && sql.charAt(tag) == '$') {
                    String quote = sql.substring(at, tag + 1);
                    int close = sql.indexOf(quote, tag + 1);
                    return close < 0 ? sql.length() : close + quote.length();
                }
            }
            return at;
        }

        @Override
        public String typeName(ArrowField f) {
            String named = f.metadata().get("ADBC:postgresql:typname");
            return switch (f.kind()) {
                case LIST -> typeName(f.children().get(0)) + "[]";
                default -> named != null ? named : f.kind().name().toLowerCase(Locale.ROOT)
                        + (f.width() == 0 ? "" : f.width());
            };
        }
    }

    /** What PostgreSQL's connector says to be read so; every other fact is the product's connector's. */
    static final class Adbc implements AdbcConnector {

        private final AdbcRoute route = new Route(this);

        @Override
        public String entryPoint() {
            return "AdbcDriverPostgresqlInit";
        }

        @Override
        public AdbcRoute route() {
            return route;
        }

        /** libpq's own names for the bounds its JDBC driver is opened with: the whole open's, and the keepalive that
         *  finds a dead network under a read. */
        @Override
        public Map<String, String> options(String url) {
            return Map.of("uri", url + (url.contains("?") ? "&" : "?") + "connect_timeout=" + OPENS_WITHIN.toSeconds()
                    + "&keepalives_idle=" + ASKED_AFTER.toSeconds() + "&keepalives_interval=" + ASKED_EVERY.toSeconds()
                    + "&keepalives_count=" + UNANSWERED);
        }

        @Override
        public DatabaseType type() {
            return DatabaseType.Postgres;
        }

        @Override
        public boolean pooled() {
            return true;
        }

        @Override
        public String jdbcProduct() {
            return PostgresConnector.INSTANCE.jdbcProduct();
        }

        @Override
        public Sessions.Opening opening(com.legend.executionplan.Connection def) {
            return DatabaseConnector.refused(def);
        }

        @Override
        public boolean inProcess() {
            return false;
        }

        @Override
        public boolean abortsTransactionOnError() {
            return PostgresConnector.INSTANCE.abortsTransactionOnError();
        }

        @Override
        public boolean takesTransactions() {
            return true;
        }
    }

    private static final Adbc ADBC = new Adbc();
    private static final ConnectionDefinition.DatabaseType POSTGRES = ConnectionDefinition.DatabaseType.Postgres;
    private static final List<PlannedSql> OPENING = PlannedSql.allFromPlan(
            com.legend.database.Databases.dialect(POSTGRES).sessionSetup());

    private static final ExecutionPlan.Target TARGET = new ExecutionPlan.Target(new ExecutionPlan.Database.Platform(
            com.legend.planner.ConnectionPlans.type(POSTGRES), null), List.of(), List.of(), null,
            com.legend.testbackend.TestBackends.settings(POSTGRES), null);

    private static String jdbcUrl;
    /** The server as libpq names it: the JDBC URL's host, port, database and user. */
    private static String uri;

    @BeforeAll
    static void theDriverIsGiven() {
        assertTrue(AdbcDatabases.named(ADBC.library()) != null, "the target gives PostgreSQL's ADBC driver's library, as -D"
                + ADBC.library() + ".rlocation (tools/adbc)");
        jdbcUrl = EmbeddedPostgres.shared().jdbcUrl("postgres");
        uri = jdbcUrl.substring("jdbc:".length());
    }

    private static Sessions.Session jdbc() {
        return Sessions.open(new Sessions.Opening.Url(jdbcUrl), PostgresConnector.INSTANCE, null, false, OPENING);
    }

    private static Sessions.Session adbc() {
        return AdbcSessions.pooled(uri, ADBC, OPENING);
    }

    private static Fixture on(Sessions.Session s) {
        return Fixture.on(s, POSTGRES);
    }

    /** Every kind of column a plan declares, its nulls among its rows, more rows than a batch. */
    @Test
    void everyCellIsTheOneItsJdbcDriverAnswers() throws Exception {
        record Kind(String sql, String type, String slot) { }
        List<Kind> kinds = List.of(new Kind("(i % 100)::int2", "Integer", "BIGINT"), new Kind("i::int4", "Integer", "BIGINT"),
                new Kind("i * 1000000007::int8", "Integer", "BIGINT"), new Kind("(i / 3.0)::float8", "Float", "DOUBLE"),
                new Kind("(i / 7.0)::numeric(18,3)", "Decimal", "DECIMAL(18,3)"),
                new Kind("-(i / 7.0)::numeric(38,10)", "Decimal", "DECIMAL(38,10)"),
                new Kind("'n' || i || 'é'", "String", "VARCHAR"), new Kind("i % 2 = 0", "Boolean", "BOOLEAN"),
                new Kind("DATE '1890-01-01' + i", "StrictDate", "DATE"),
                new Kind("TIMESTAMP '1969-12-31 00:00:00.123456' + i * INTERVAL '1 second'", "DateTime", "TIMESTAMP"),
                new Kind("('{\"a\": ' || i || '}')::json", "meta::pure::metamodel::variant::Variant", "JSON"),
                new Kind("('[' || i || ', null]')::jsonb", "meta::pure::metamodel::variant::Variant", "JSON"),
                // a map, as its dialect holds one: its entries, none of them where the map is empty
                new Kind("CASE WHEN i % 2 = 0 THEN ARRAY[]::jsonb[] ELSE ARRAY[jsonb_build_object('key', 'a', 'value', i),"
                        + " jsonb_build_object('key', 'b', 'value', NULL)] END", "meta::pure::metamodel::type::Any",
                        "MAP<VARCHAR, BIGINT>"));
        StringBuilder select = new StringBuilder("SELECT i");
        List<ExecutionPlan.Column> columns = new ArrayList<>(List.of(JdbcDecodeCases.col("i", "Integer", "BIGINT")));
        for (int k = 0; k < kinds.size(); k++) {
            select.append(", CASE WHEN i % ").append(k + 3).append(" = 0 THEN NULL ELSE ").append(kinds.get(k).sql())
                    .append(" END AS c").append(k);
            columns.add(JdbcDecodeCases.opt("c" + k, kinds.get(k).type(), kinds.get(k).slot()));
        }
        select.append(", ARRAY[i, NULL, i + 1]::int8[] AS l, ARRAY['a' || i]::text[] AS t"
                + " FROM generate_series(1, 5000) AS g(i) ORDER BY i");
        columns.add(JdbcDecodeCases.many("l", "Integer", "ARRAY<BIGINT>"));
        columns.add(JdbcDecodeCases.many("t", "String", "ARRAY<VARCHAR>"));
        for (int capacity : new int[] {3, 4096}) {
            try (Sessions.Session jdbc = jdbc(); Sessions.Session adbc = adbc()) {
                List<List<Object>> expected = JdbcDecodeCases.rows(jdbc, POSTGRES, select.toString(), columns, capacity);
                List<List<Object>> actual = JdbcDecodeCases.rows(adbc, POSTGRES, select.toString(), columns, capacity);
                assertEquals(5000, expected.size());
                for (int r = 0; r < expected.size(); r++) {
                    assertEquals(expected.get(r), actual.get(r), "row " + r + " in batches of " + capacity);
                }
            }
        }
    }

    /** Each kind a plan binds, as today's session sends it: one value, none, a list; a marker told from a {@code ?} in a
     *  string, a quoted name or a comment. */
    @Test
    void itsParametersAreBoundAsItsJdbcDriverBindsThem() throws Exception {
        java.util.function.Function<String, ExecutionPlan.Slot> one = type -> new ExecutionPlan.Slot("p",
                new ExecutionPlan.Binding.One(type, null));
        java.util.function.Function<String, ExecutionPlan.Slot> many = type -> new ExecutionPlan.Slot("p",
                new ExecutionPlan.Binding.Array(type, null));
        BigDecimal exact = new BigDecimal("12345678901234567890.123456789012345678");
        LocalDateTime late = LocalDateTime.of(9999, 12, 31, 1, 2, 3, 123456000);
        PlanParameters.None none = new PlanParameters.None();
        String among = "SELECT count(*)::text FROM generate_series(1, 9) AS g(i) WHERE ";
        record Bound(String sql, int times, ExecutionPlan.Slot slot, PlanParameters.Checked value) { }
        for (Bound b : List.of(
                new Bound("SELECT '?' || ? || \"?\" /* ? /* ? */ */ || $q$?$q$ || E'\\'?' FROM (SELECT 'c'::text AS \"?\") x -- ?",
                        1, one.apply("VARCHAR"), new PlanParameters.One("é'?")),
                new Bound("SELECT (? + ?)::text", 2, one.apply("BIGINT"), new PlanParameters.One(9_007_199_254_740_993L)),
                new Bound("SELECT (? / 2)::text", 1, one.apply("DOUBLE"), new PlanParameters.One(1.5)),
                new Bound("SELECT ?::text", 1, one.apply("DOUBLE"), new PlanParameters.One(Double.NaN)),
                new Bound("SELECT (NOT ?)::text", 1, one.apply("BOOLEAN"), new PlanParameters.One(true)),
                new Bound("SELECT (? + ?)::text", 2, one.apply("DECIMAL"), new PlanParameters.One(exact)),
                new Bound("SELECT ?::text", 1, one.apply("DECIMAL"), new PlanParameters.One(new BigDecimal("-0.000000000000000001"))),
                new Bound(among + "i::numeric(18,3) > ?", 1, one.apply("DECIMAL"), new PlanParameters.One(new BigDecimal("4.50"))),
                new Bound("SELECT ?::text", 1, one.apply("DATE"), new PlanParameters.One(LocalDate.of(2024, 1, 2))),
                new Bound("SELECT ?::text", 1, one.apply("TIMESTAMP"), new PlanParameters.One(late)),
                new Bound("SELECT CAST(? AS TIMESTAMP)::text", 1, new ExecutionPlan.Slot("p", new ExecutionPlan.Binding.One(
                        "TIMESTAMP", new ExecutionPlan.AsText())), new PlanParameters.One(late)),
                new Bound("SELECT CASE WHEN ? IS NULL THEN 'none' END", 1, one.apply("VARCHAR"), none),
                new Bound("SELECT COALESCE(?, 7)::text", 1, one.apply("BIGINT"), none),
                new Bound("SELECT COALESCE(?, 7.5)::text", 1, one.apply("DECIMAL"), none),
                new Bound("SELECT COALESCE(?, 7.5::float8)::text", 1, one.apply("DOUBLE"), none),
                new Bound("SELECT COALESCE(?, true)::text", 1, one.apply("BOOLEAN"), none),
                new Bound("SELECT COALESCE(CAST(? AS TIMESTAMP), DATE '2024-01-02')::text", 1, one.apply("TIMESTAMP"), none),
                new Bound(among + "i = ANY(?)", 1, many.apply("BIGINT"), new PlanParameters.Many(List.of(2L, 3L, 99L))),
                new Bound(among + "i = ANY(?)", 1, many.apply("BIGINT"), new PlanParameters.Many(List.of())),
                new Bound(among + "i / 2.0::float8 = ANY(?)", 1, many.apply("DOUBLE"), new PlanParameters.Many(List.of(0.5, 1.0))),
                new Bound("SELECT array_to_string(?, '|')", 1, many.apply("VARCHAR"), new PlanParameters.Many(List.of("n", "", "é,\"{}"))),
                new Bound("SELECT (true = ANY(?))::text", 1, many.apply("BOOLEAN"), new PlanParameters.Many(List.of(false, true))),
                new Bound("SELECT (DATE '2024-01-02' = ANY(?))::text", 1, many.apply("DATE"),
                        new PlanParameters.Many(List.of(LocalDate.of(2024, 1, 2)))),
                new Bound("SELECT ('" + late + "'::timestamp = ANY(?))::text", 1, many.apply("TIMESTAMP"),
                        new PlanParameters.Many(List.of(late))))) {
            List<String> today = asked(jdbc(), b.sql(), java.util.Collections.nCopies(b.times(), b.slot()),
                    java.util.Collections.nCopies(b.times(), b.value()));
            assertEquals(1, today.size(), b.sql());
            assertEquals(today, asked(adbc(), b.sql(), java.util.Collections.nCopies(b.times(), b.slot()),
                    java.util.Collections.nCopies(b.times(), b.value())), b.sql());
        }
        // its driver writes a decimal without the zeros its scale ends in: the same number, another text
        for (Sessions.Session s : List.of(jdbc(), adbc())) {
            boolean adbc = AdbcSessions.adbcOf(s) != null;
            assertEquals(List.of(adbc ? "1.5" : "1.50"), asked(s, "SELECT ?::text", List.of(one.apply("DECIMAL")),
                    List.of(new PlanParameters.One(new BigDecimal("1.50")))));
        }
        // more places than values is a statement no driver is sent
        assertThrows(IllegalStateException.class, () -> asked(adbc(), "SELECT (? + ?)::text", List.of(one.apply("BIGINT")),
                List.of(new PlanParameters.One(1L))));
    }

    /** What {@code sql} answers on {@code s}, a session checked against its database as the runner checks each. */
    private static List<String> asked(Sessions.Session s, String sql, List<ExecutionPlan.Slot> slots,
            List<PlanParameters.Checked> values) throws Exception {
        List<String> texts = new ArrayList<>();
        try (s; var run = com.legend.base.RunScope.enter()) {
            Statements st = s.statements();
            st.check(TARGET);
            st.query(PlannedSql.fromPlan(sql), slots, values, texts::add);
        }
        return texts;
    }

    /** Statements of lite's own with every kind of parameter, each planned and run through both drivers. */
    @Test
    void aPlanWithParametersAnswersAlike() throws Exception {
        String t = "#>{e::DB.t}#->";
        record Case(String query, java.util.Map<String, Object> values, int answers) { }
        for (Case c : List.of(
                new Case("{p: Decimal[1]|" + t + "filter(r|$r.amount > $p)->select(~[id, amount])}",
                        java.util.Map.of("p", new BigDecimal("40.500")), 4),
                new Case("{p: Decimal[1]|" + t + "extend(~v: r|$r.amount * $p + $p)->select(~[id, v])}",
                        java.util.Map.of("p", new BigDecimal("0.123456789")), 40),
                new Case("{p: Decimal[1]|" + t + "extend(~s: r|($r.amount * $p)->toString())->select(~[id, s])}",
                        java.util.Map.of("p", new BigDecimal("1.25")), 40),
                new Case("{p: DateTime[1]|" + t + "filter(r|$r.at >= $p)->select(~[id, at])}",
                        java.util.Map.of("p", LocalDateTime.of(2024, 2, 1, 0, 0, 0, 123456000)), 10),
                new Case("{p: StrictDate[1]|" + t + "filter(r|$r.day == $p)->select(~[id, day])}",
                        java.util.Map.of("p", LocalDate.of(2024, 1, 11)), 1),
                new Case("{p: Integer[*]|" + t + "filter(r|$r.id->in($p))->select(~[id, name])}",
                        java.util.Map.of("p", List.of(3L, 5L, 99L)), 2),
                new Case("{p: String[1], q: Float[1]|" + t + "filter(r|($r.name->toOne() != $p) && ($r.price < $q))->select(~[id, price])}",
                        java.util.Map.of("p", "n1", "q", 1.0), 2),
                new Case("{p: Boolean[1], n: Integer[1]|" + t + "filter(r|$r.live == $p)->filter(r|$r.id <= $n)->select(~[id, live])}",
                        java.util.Map.of("p", true, "n", 10L), 5))) {
            List<List<List<Object>>> answered = answers(c.query(), c.values());
            assertEquals(c.answers(), answered.get(0).size(), c.query());
            assertEquals(answered.get(0), answered.get(1), c.query());
        }
    }

    /** NOT ALIKE, to be ruled on before a connector takes this route: its driver writes a Decimal's value without the zeros
     *  its scale ends in (the display scale of a numeric's binary form), so the text of {@code 1.50} is {@code 1.5}. It
     *  binds no other Arrow type as a numeric, so nothing here can say it. */
    @Test
    void aDecimalParametersTrailingZerosAreLost() throws Exception {
        List<List<List<Object>>> answered = answers("{p: Decimal[1]|#>{e::DB.t}#->filter(r|$r.id == 1)->extend(~d: r|$p)"
                + "->extend(~s: r|$r.d->toString())->select(~[id, s])}", java.util.Map.of("p", new BigDecimal("1.50")));
        assertEquals(List.of(List.of(List.of(1L, "1.50")), List.of(List.of(1L, "1.5"))), answered);
    }

    /** What {@code query}, planned by lite, answers through its JDBC driver and through ADBC, its rows by their id. */
    private static List<List<List<Object>>> answers(String query, java.util.Map<String, Object> given) throws Exception {
        var model = com.legend.Compiler.compileModel("""
                ###Relational
                Database e::DB ( Table t ( id INTEGER NOT NULL, name VARCHAR(20), amount DECIMAL(18,3) NOT NULL,
                    price DOUBLE NOT NULL, at TIMESTAMP NOT NULL, day DATE NOT NULL, live BIT NOT NULL ) )
                ###Connection
                RelationalDatabaseConnection e::Conn { store: e::DB; type: Postgres;
                    specification: Static { name: 'postgres'; host: 'h'; port: 5432; }; auth: Test; }
                ###Runtime
                Runtime e::RT { mappings: []; connections: [ e::DB: [ c1: e::Conn ] ]; }
                """);
        String rows = "(SELECT i AS id, 'n' || i AS name, (i * 1.125)::numeric(18,3) AS amount, i / 4.0::float8 AS price,"
                + " TIMESTAMP '2024-01-01 00:00:00.123456' + i * INTERVAL '1 day' AS at, DATE '2024-01-01' + i AS day,"
                + " i % 2 = 0 AS live FROM generate_series(1, 40) AS g(i))";
        var plan = com.legend.Compiler.query(model, query).plan("e::RT");
        ExecutionPlan.Sql sql = plan.statement();
        assertTrue(sql.statement().contains("FROM t AS"), sql.statement());
        // the table's rows are the statement's own: nothing is made on the server
        PlannedSql sent = PlannedSql.fromPlan(sql.statement().replace("FROM t AS", "FROM " + rows + " AS"));
        var checked = PlanParameters.check(plan.plan().parameters(), given);
        List<PlanParameters.Checked> values = sql.slots().stream().map(slot -> checked.get(slot.parameter())).toList();
        assertTrue(!values.isEmpty(), query);
        List<List<List<Object>>> answered = new ArrayList<>();
        for (Sessions.Session s : List.of(jdbc(), adbc())) {
            List<List<Object>> read = new ArrayList<>();
            try (s; var run = com.legend.base.RunScope.enter()) {
                Statements st = s.statements();
                st.check(sql.target());
                st.batches(sent, sql.slots(), values, plan.columns(), 3, batch -> {
                    for (int r = 0; r < batch.size(); r++) {
                        read.add(new ArrayList<>(batch.row(r)));
                    }
                });
            }
            read.sort(java.util.Comparator.comparing(row -> (Long) row.get(0)));
            answered.add(read);
        }
        return answered;
    }

    /** A kept connection, its setup once, a killed one replaced, and the request's transaction ended with it. */
    @Test
    void itsConnectionsArePooledAsAnyServers() throws Exception {
        String pid;
        try (Sessions.Session s = adbc()) {
            pid = one(s, "SELECT pg_backend_pid()::text");
            assertEquals("UTC", one(s, "SELECT current_setting('TimeZone')"));
        }
        try (Sessions.Session s = adbc()) {
            assertEquals(pid, one(s, "SELECT pg_backend_pid()::text"), "the connection is kept");
            java.util.Objects.requireNonNull(AdbcSessions.adbcOf(s)).setAutoCommit(false);
            on(s).execute("CREATE TEMPORARY TABLE held(n int)");
        }
        try (Sessions.Session s = adbc()) {
            assertEquals(pid, one(s, "SELECT pg_backend_pid()::text"));
            assertEquals("0", one(s, "SELECT count(*)::text FROM pg_class WHERE relname = 'held'"), "rolled back");
        }
        try (Sessions.Session other = jdbc()) {
            assertEquals("t", one(other, "SELECT CASE WHEN pg_terminate_backend(" + pid + ") THEN 't' END"));
        }
        Thread.sleep(600);   // past the half second a connection just given back is lent unasked
        try (Sessions.Session s = adbc()) {
            assertNotEquals(pid, one(s, "SELECT pg_backend_pid()::text"), "a killed one is not lent");
        }
    }

    /** What a test does on a session it holds, one no pool hands another test: PostgreSQL's lanes open theirs so
     *  ({@code testbackend.ServerBackend}) once the product reads it through ADBC. */
    @Test
    void aTestHoldsASessionOfItsOwn() throws Exception {
        List<String> beneath = new ArrayList<>();
        try (Sessions.Session s = TestSessions.opened(AdbcTestSessions.server(ADBC, uri, () -> beneath.add("dropped")),
                POSTGRES)) {
            Fixture on = Fixture.on(s);
            String mark = "SELECT current_setting('lite.mark', true)";
            TestSessions.begin(s);
            assertTrue(TestSessions.transactionOpen(s));
            on.texts("SELECT set_config('lite.mark', 'set', true)");
            assertEquals(List.of(List.of("set")), on.texts(mark));
            TestSessions.rollback(s);
            assertEquals(List.of(List.of("")), on.texts(mark), "rolled back");
            assertEquals(List.of(List.of("{1,NULL}", "7")), on.texts("SELECT ARRAY[1, NULL], 7"));
            List<String> sent = new ArrayList<>();
            Fixture.on(TestSessions.recording(s, sent)).texts("SELECT 'recorded'");
            assertTrue(sent.contains("SELECT 'recorded'"), sent.toString());
            AtomicInteger fetched = new AtomicInteger();
            Fixture.on(TestSessions.countingRows(s, fetched)).texts("SELECT i FROM generate_series(1, 5) AS g(i)");
            assertEquals(5, fetched.get());
            assertEquals(List.of(), beneath);
        }
        assertEquals(List.of("dropped"), beneath);
    }

    /** A snapshot at {@code level}, set by the statement that sets it for one transaction. */
    private static ExecutionPlan.Keyed.Snapshot at(ExecutionPlan.Keyed.Snapshot.Level level, String named) {
        return new ExecutionPlan.Keyed.Snapshot(level, "SET TRANSACTION ISOLATION LEVEL " + named);
    }

    /** What a dynamic pivot's plan asks here: its dialect's statement ({@code PlanMakerTest} holds that a plan carries it). */
    private static final ExecutionPlan.Keyed.Snapshot PIVOTS = new ExecutionPlan.Keyed.Snapshot(
            ExecutionPlan.Keyed.Snapshot.Level.REPEATABLE_READ,
            com.legend.database.Databases.dialect(POSTGRES).keysSnapshot().statement());

    /** A snapshot at a level its plan names (a dynamic pivot's, over its keys and its rows): its transaction is at that
     *  level and sees one state of the data, whatever others commit meanwhile, and the session's next is at its own
     *  again, though the work failed. */
    @Test
    void aSnapshotIsAtItsLevel() throws Exception {
        java.util.Map<ExecutionPlan.Keyed.Snapshot, String> levels = java.util.Map.of(
                ExecutionPlan.Keyed.Snapshot.TRANSACTION, "read committed", PIVOTS, "repeatable read",
                at(ExecutionPlan.Keyed.Snapshot.Level.SERIALIZABLE, "SERIALIZABLE"), "serializable");
        String level = "SELECT current_setting('transaction_isolation')";
        for (var asked : levels.entrySet()) {
            for (Sessions.Session s : List.of(jdbc(), adbc())) {
                try (s; Sessions.Session another = jdbc(); var run = com.legend.base.RunScope.enter()) {
                    Statements st = s.statements();
                    st.check(TARGET);
                    another.statements().check(TARGET);
                    List<String> seen = new ArrayList<>();
                    st.inSnapshot(asked.getKey(), () -> {
                        seen.add(alone(st, level));
                        seen.add(alone(st, "SELECT pg_current_snapshot()::text"));
                        alone(another.statements(), "SELECT pg_current_xact_id()::text");   // another's change, committed
                        seen.add(alone(st, "SELECT pg_current_snapshot()::text"));
                    });
                    assertEquals(asked.getValue(), seen.get(0));
                    assertEquals(!asked.getKey().equals(ExecutionPlan.Keyed.Snapshot.TRANSACTION), seen.get(1).equals(seen.get(2)),
                            asked.getKey() + " sees " + seen);
                    assertEquals("read committed", alone(st, level), "its own again");
                    Error planted = new Error("the work's own");
                    assertEquals(planted, assertThrows(Error.class, () -> st.inSnapshot(asked.getKey(), () -> {
                        assertEquals(asked.getValue(), alone(st, level));
                        throw planted;
                    })));
                    assertEquals("read committed", alone(st, level), "its own again, the work failed");
                }
            }
        }
    }

    /** A snapshot leaves its pooled connection as it was lent: the same one, at the level its server's default or its
     *  caller's own {@code SET} gave it, whether the work ended, failed (as the first thing sent on a connection just
     *  opened, where DuckDB's driver begins no transaction: the design page), or was never begun, its statement refused. */
    @Test
    void aSnapshotLeavesItsConnectionAsItWas() throws Exception {
        String serializable = uri + "&options=-c%20default_transaction_isolation%3Dserializable";
        String own = "SELECT pg_backend_pid() || ' ' || current_setting('transaction_isolation')";
        String set = "SELECT set_config('lite.held', 'set', false)";
        String held = "SELECT coalesce(current_setting('lite.held', true), '')";
        List<String> lent = new ArrayList<>();
        Error planted = new Error("the work's own");
        try (Sessions.Session s = AdbcSessions.pooled(serializable, ADBC, OPENING); var run = com.legend.base.RunScope.enter()) {
            Statements st = s.statements();
            st.check(TARGET);
            assertEquals(planted, assertThrows(Error.class, () -> st.inSnapshot(PIVOTS, () -> {
                assertTrue(alone(st, own).endsWith(" repeatable read"));
                assertEquals("set", alone(st, set));
                throw planted;
            })));
            assertEquals("", alone(st, held), "rolled back");
            lent.add(alone(st, own));
        }
        try (Sessions.Session s = AdbcSessions.pooled(serializable, ADBC, OPENING); var run = com.legend.base.RunScope.enter()) {
            Statements st = s.statements();
            st.check(TARGET);
            lent.add(alone(st, own));
            st.inSnapshot(PIVOTS, () -> assertEquals("set", alone(st, set)));
            assertEquals("set", alone(st, held), "committed");
            boolean[] ran = {false};
            assertThrows(com.legend.error.DataError.class, () -> st.inSnapshot(
                    at(ExecutionPlan.Keyed.Snapshot.Level.REPEATABLE_READ, "NO SUCH"), () -> ran[0] = true));
            assertFalse(ran[0], "its statement refused: the work never ran outside its snapshot");
        }
        try (Sessions.Session s = AdbcSessions.pooled(serializable, ADBC, OPENING)) {
            lent.add(one(s, own));
        }
        assertTrue(lent.get(0).endsWith(" serializable"), lent.toString());
        assertEquals(List.of(lent.get(0), lent.get(0), lent.get(0)), lent, "the one connection, its server's own level");
        try (Sessions.Session s = adbc(); var run = com.legend.base.RunScope.enter()) {
            Statements st = s.statements();
            st.check(TARGET);
            st.execute(PlannedSql.fromPlan("SET default_transaction_isolation = 'serializable'"));
            st.inSnapshot(PIVOTS, () -> assertTrue(alone(st, own).endsWith(" repeatable read")));
            assertTrue(alone(st, own).endsWith(" serializable"), "its caller's own, kept");
        }
    }

    /** A dynamic pivot as lite plans and runs it: rows another session commits between its two reads are in neither, a new
     *  city of a year it read no more than a new year (at PostgreSQL's own level the city would answer and the year's rows
     *  be lost); the next run answers them all. */
    @Test
    void aDynamicPivotsTwoReadsSeeOneState() throws Exception {
        var plan = com.legend.Compiler.query(com.legend.Compiler.compileModel("""
                ###Relational
                Database e::DB ( Table trees ( city VARCHAR(20) NOT NULL, year INTEGER NOT NULL, planted INTEGER NOT NULL ) )
                ###Connection
                RelationalDatabaseConnection e::Conn { store: e::DB; type: Postgres;
                    specification: Static { name: 'postgres'; host: 'h'; port: 5432; }; auth: Test; }
                ###Runtime
                Runtime e::RT { mappings: []; connections: [ e::DB: [ c1: e::Conn ] ]; }
                """), "#>{e::DB.trees}#->pivot(~[year], ~['n' : x | $x.planted : y | $y->plus()])->sort(~city->ascending())")
                .executionPlan("e::RT");
        try (Sessions.Session another = jdbc()) {
            on(another).execute("CREATE TABLE trees(city, year, planted) AS VALUES ('NYC'::varchar(20), 2000, 5),"
                    + " ('NYC', 2011, 3), ('SAN', 2000, 2)");
            try {
                List<String> sent = new ArrayList<>();
                List<String> answered = new ArrayList<>();
                for (int ask = 0; ask < 2; ask++) {
                    try (Sessions.Session s = adbc(); Sessions.Session watched = AdbcTestSessions.watching(s,
                            new AdbcTestSessions.Watch() {
                                @Override
                                public void sent(String text) {
                                    if (!text.startsWith("SELECT")) {
                                        return;   // the session's own settings
                                    }
                                    sent.add(text);
                                    if (sent.size() == 2) {
                                        // committed at once, on a connection of its own
                                        another.statements().execute(com.legend.testbackend.Unplanned.sql(
                                                "INSERT INTO trees VALUES ('OSL', 2000, 9), ('NYC', 2022, 7)"));
                                    }
                                }

                                @Override
                                public void fetched(int rows) {
                                }
                            }, false)) {
                        java.io.StringWriter out = new java.io.StringWriter();
                        PlanRunner.stream(plan, java.util.Map.of(), PlanSessions.acquired(watched, plan.answerSql().target()),
                                new com.legend.result.CsvWriter(out, plan.answerShape()), java.util.UUID.randomUUID());
                        answered.add(out.toString());
                    }
                }
                assertEquals(4, sent.size(), "the keys and the body, twice: " + sent);
                assertEquals(List.of("city,2000__|__n,2011__|__n\r\nNYC,5,3\r\nSAN,2,\r\n",
                        "city,2000__|__n,2011__|__n,2022__|__n\r\nNYC,5,3,7\r\nOSL,9,,\r\nSAN,2,,\r\n"), answered);
            } finally {
                on(another).execute("DROP TABLE trees");
            }
        }
    }

    /** The one cell {@code sql} answers, in the run that asks. */
    private static String alone(Statements st, String sql) throws java.io.IOException {
        List<String> texts = new ArrayList<>();
        st.query(PlannedSql.fromPlan(sql), List.of(), List.of(), texts::add);
        assertEquals(1, texts.size(), sql);
        return texts.get(0);
    }

    /** The words and the SQLSTATE its JDBC driver tells, but where in the statement (that driver's {@code Position}). */
    @Test
    void aFailureSaysWhatItsServerSaid() {
        for (String sql : List.of("SELECT n FROM no_such_table", "SELECT 'x'::int::text", "SELECT 1 +",
                "SELECT (1 / (4 - i))::text FROM generate_series(1, 5) AS g(i)", "SELECT ('a' + 1::text)",
                "SELECT CAST(CHR(31) || ('LG#1') || CHR(31) AS INTEGER)::text")) {
            List<com.legend.error.DataError> failed = new ArrayList<>();
            for (Sessions.Session s : List.of(jdbc(), adbc())) {
                try (s) {
                    failed.add(assertThrows(com.legend.error.DataError.class, () -> on(s).texts(sql), sql));
                }
            }
            assertEquals(failed.get(0).getMessage().lines().findFirst(), failed.get(1).getMessage().lines().findFirst());
            assertEquals(failed.get(0).sqlState(), failed.get(1).sqlState(), sql);
            assertTrue(!failed.get(1).getMessage().contains("SELECT"), failed.get(1).getMessage());
        }
    }

    /** A change's count, a failure's own words and SQLSTATE, and a stop that reaches the server. */
    @Test
    void itsFailuresAreItsOwn_andAStopReachesTheServer() throws Exception {
        for (Sessions.Session s : List.of(jdbc(), adbc())) {
            try (s; var run = com.legend.base.RunScope.enter()) {
                // a table dropped is a change that counts no row
                assertEquals(0, s.statements().update(PlannedSql.fromPlan("DROP TABLE IF EXISTS no_such_table"), List.of(), List.of()));
            }
        }
        try (Sessions.Session s = adbc()) {
            com.legend.error.DataError failed = assertThrows(com.legend.error.DataError.class,
                    () -> one(s, "SELECT n FROM no_such_table"));
            assertTrue(failed.getMessage().contains("relation \"no_such_table\" does not exist"), failed.getMessage());
            assertEquals("42P01", failed.sqlState());
            com.legend.error.DataError late = assertThrows(com.legend.error.DataError.class,
                    () -> on(s).texts("SELECT (1 / (400000 - i))::text FROM generate_series(1, 500000) AS g(i)"));
            assertTrue(late.getMessage().contains("division by zero"), late.getMessage());
            assertEquals("22012", late.sqlState(), "one met while its rows are read has its SQLSTATE too");
            com.legend.base.RunControl control = new com.legend.base.RunControl();
            Thread stopper = Thread.ofPlatform().start(() -> {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                }
                control.stop(com.legend.base.RunControl.Reason.GONE);
            });
            long start = System.nanoTime();
            assertThrows(RuntimeException.class, () -> {
                try (var run = com.legend.base.RunScope.enter(java.util.UUID.randomUUID(), control)) {
                    s.statements().query(PlannedSql.fromPlan("SELECT pg_sleep(30)::text"), List.of(), List.of(), row -> { });
                }
            });
            stopper.join();
            assertTrue(System.nanoTime() - start < 10_000_000_000L, "the server was told to stop");
        }
    }

    private static String one(Sessions.Session s, String sql) {
        return on(s).texts(sql).get(0).get(0);
    }

    /** What it answers is what every database answers, and so does the product's road to it today, its JDBC driver's. */
    @Test
    void itAnswersAsEveryDatabase() throws Exception {
        try (Sessions.Session s = adbc()) {
            SameOnEveryDatabase.ask(SAME, s);
        }
        try (Sessions.Session s = jdbc()) {
            SameOnEveryDatabase.ask(SAME, s);
        }
    }

    private static final SameOnEveryDatabase.On SAME = new SameOnEveryDatabase.On("type: Postgres; specification: Static"
            + " { name: 'postgres'; host: 'h'; port: 5432; }; auth: Test;", Map.of("BIT", "BOOLEAN", "DOUBLE",
            "DOUBLE PRECISION"), Map.of(SameOnEveryDatabase.PAST_ITS_TYPE, "failed: ERROR: integer out of range",
            SameOnEveryDatabase.DOCUMENT, "value meta::pure::metamodel::variant::Variant JSON String"
                    + " [{\"value\":\"{\\\"a\\\":[1,2.50,null,\\\"x\\\"],\\\"b\\\":1}\"}]"));

    /** On a server that accepts and never answers, its open ends within the connector's bound. */
    @Test
    void itsOpenEndsOnAServerThatNeverAnswers() throws Exception {
        try (com.legend.testing.SilentNetwork network = new com.legend.testing.SilentNetwork(
                EmbeddedPostgres.shared().port())) {
            network.silence();
            String silent = uri.replace(":" + EmbeddedPostgres.shared().port() + "/", ":" + network.port() + "/");
            assertTrue(!silent.equals(uri), "the server is reached through the network");
            long asked = System.nanoTime();
            assertThrows(RuntimeException.class, () -> ADBC.connect(silent).close());
            java.time.Duration took = java.time.Duration.ofNanos(System.nanoTime() - asked);
            assertTrue(took.compareTo(DatabaseConnector.OPENS_WITHIN.multipliedBy(2)) < 0, "ended after " + took);
        }
    }

    /** A connection lost under its query is the environment's failure, told as one. */
    @Test
    void aConnectionLostUnderItsQueryIsToldAsOne() throws Exception {
        try (com.legend.testing.SilentNetwork network = new com.legend.testing.SilentNetwork(
                EmbeddedPostgres.shared().port())) {
            String through = uri.replace(":" + EmbeddedPostgres.shared().port() + "/", ":" + network.port() + "/");
            try (Sessions.Session s = ADBC.connect(through).session()) {
                Thread cut = Thread.ofPlatform().start(() -> {
                    try {
                        Thread.sleep(500);
                        network.close();
                    } catch (InterruptedException | java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                });
                com.legend.error.DataError lost = assertThrows(com.legend.error.DataError.class,
                        () -> one(s, "SELECT pg_sleep(30)"));
                cut.join();
                assertEquals(com.legend.error.ErrorKind.CONNECTION_ERROR, lost.kind(), lost.getMessage());
            }
        }
    }
}
