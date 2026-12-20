// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.adbc.ArrowField;
import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.model.ConnectionDefinition;
import com.legend.testbackend.Fixture;
import com.legend.testing.EmbeddedPostgres;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * THE ONE ROUTE OVER ANOTHER VENDOR'S DRIVER AND A REAL SERVER (2026-12-20): PostgreSQL read through Apache's ADBC driver
 * by the classes DuckDB is read through, and by nothing of its own but {@link Route} and {@link Adbc}, the whole of what
 * such a database writes. Every cell is held against today's session, through PostgreSQL's JDBC driver. Run by hand,
 * the driver's library named by {@code --test_env=ADBC_POSTGRES=FILE}: no build rule brings it yet.
 *
 * <p>The product's PostgreSQL stays JDBC's until three things are settled
 * (docs/designs/2026-12-20-any-database-through-adbc.md): this driver takes {@code $1} where a plan writes {@code ?}; it
 * reads a whole answer before its first row where the statement binds a parameter; and its library has to ship.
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

    private static String jdbcUrl;
    /** The server as libpq names it: the JDBC URL's host, port, database and user. */
    private static String uri;

    @BeforeAll
    static void theDriverIsGiven() {
        String library = System.getenv("ADBC_POSTGRES");
        assertTrue(library != null && !library.isEmpty(), "name PostgreSQL's ADBC driver's library:"
                + " --test_env=ADBC_POSTGRES=FILE");
        System.setProperty(ADBC.library(), library);
        jdbcUrl = EmbeddedPostgres.shared().jdbcUrl("postgres");
        uri = jdbcUrl.substring("jdbc:".length());
    }

    private static Sessions.Session jdbc() {
        return Sessions.pooled(jdbcUrl, PostgresConnector.INSTANCE, OPENING);
    }

    private static Sessions.Session adbc() {
        return Sessions.pooled(uri, ADBC, OPENING);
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
                new Kind("('[' || i || ', null]')::jsonb", "meta::pure::metamodel::variant::Variant", "JSON"));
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

    /** A change's count, a failure's own words and SQLSTATE, and a stop that reaches the server. */
    @Test
    void itsFailuresAreItsOwn_andAStopReachesTheServer() throws Exception {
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
}
