// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.ArrowValue;
import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.model.ConnectionDefinition;
import com.legend.testbackend.Fixture;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * WHAT A NEW DATABASE WRITES, AND WHAT IT GETS (2026-12-20): a server database read through its ADBC driver is one
 * {@link AdbcConnector}, and its sessions, their pool, their setup, their transactions and the reading of their rows are
 * every such database's. The stand-in server here is DuckDB's library, entered as any driver is, its one in-memory
 * database named by a URL; {@code PostgresAdbcTest} holds the same over another vendor's driver and a real server.
 */
final class AdbcConnectorDuckDbTest {

    /** All that a new database says. */
    private static class StandIn implements AdbcConnector {

        @Override
        public DatabaseType type() {
            return DatabaseType.DuckDB;
        }

        @Override
        public String entryPoint() {
            return DuckDbRoute.ENTRY_POINT;
        }

        @Override
        public AdbcRoute route() {
            return DuckDbRoute.INSTANCE;
        }

        /** (a server's is its own, {@code legend.adbc.<type>}; here the file the tests are given) */
        @Override
        public String library() {
            return DuckDbConnector.LIBRARY;
        }

        /** (a server's is its URL; here a database in memory, whichever URL names it) */
        @Override
        public Map<String, String> options(String url) {
            return Map.of("path", ":memory:", DuckDbRoute.LOSSLESS, "true");
        }

        @Override
        public boolean pooled() {
            return true;
        }

        @Override
        public String jdbcProduct() {
            return "DuckDB";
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
            return true;
        }

        @Override
        public boolean takesTransactions() {
            return true;
        }
    }

    private static final StandIn SERVER = new StandIn();
    private static final List<PlannedSql> OPENING = PlannedSql.allFromPlan(List.of("SET TimeZone = 'Asia/Tokyo'"));

    private static String url(String name) {
        return "AdbcConnectorDuckDbTest's " + name + " " + System.nanoTime();
    }

    private static Sessions.Session borrow(String url) {
        return Sessions.open(new Sessions.Opening.Url(url), SERVER, null, false, OPENING);
    }

    /** How many connections the pool holds to {@code url}, lent and idle. */
    private static int kept(String url) {
        return ConnectionPool.inUse().open(AdbcSessions.CONNECTIONS, url);
    }

    private static Fixture on(Sessions.Session s) {
        return Fixture.on(s, ConnectionDefinition.DatabaseType.DuckDB);
    }

    private static AdbcConnection connection(Sessions.Session s) {
        return java.util.Objects.requireNonNull(AdbcSessions.adbcOf(s));
    }

    private static String one(Sessions.Session s, String sql) {
        return on(s).texts(sql).get(0).get(0);
    }

    @Test
    void itsConnectionsAreSetUpOnce_keptBetweenRequests_andShareOneDatabase() {
        String url = url("pool");
        AdbcConnection first;
        try (Sessions.Session a = borrow(url)) {
            first = connection(a);
            assertEquals("Asia/Tokyo", one(a, "SELECT current_setting('TimeZone')"), "set up as it opened");
            on(a).execute("CREATE TABLE t AS SELECT 7 AS n");
            try (Sessions.Session b = borrow(url)) {
                assertNotSame(first, connection(b), "two requests at once, a connection each");
                assertEquals("7", one(b, "SELECT n FROM t"), "to one database");
            }
            assertEquals(2, kept(url));
        }
        try (Sessions.Session again = borrow(url)) {
            assertSame(first, connection(again), "the one given back last is lent first");
            assertEquals("Asia/Tokyo", one(again, "SELECT current_setting('TimeZone')"), "set up for its life");
        }
        assertEquals(2, kept(url), "both kept");
    }

    @Test
    void aRequestsTransactionEndsWithIt() throws Exception {
        String url = url("transaction");
        AdbcConnection c;
        try (Sessions.Session s = borrow(url)) {
            c = connection(s);
            on(s).execute("CREATE TABLE t(n INTEGER)");
            c.setAutoCommit(false);
            on(s).execute("INSERT INTO t VALUES (1)");
        }
        try (Sessions.Session s = borrow(url)) {
            assertSame(c, connection(s));
            assertTrue(c.autoCommit());
            assertEquals("0", one(s, "SELECT count(*) FROM t"), "rolled back");
        }
    }

    @Test
    void aDeadConnectionIsReplaced_andTheDatabaseGoesWithItsLast() throws Exception {
        String url = url("dead");
        ConnectionPool.Settings settings = ConnectionPool.Settings.DEFAULT;
        ConnectionPool was = ConnectionPool.use(new ConnectionPool(new ConnectionPool.Settings(settings.connections(),
                java.time.Duration.ofMillis(1), settings.lifetime(), java.time.Duration.ZERO, settings.most())));
        try {
            AdbcConnection dead;
            try (Sessions.Session held = borrow(url)) {
                on(held).execute("CREATE TABLE t AS SELECT 1 AS n");
                try (Sessions.Session s = borrow(url)) {
                    dead = connection(s);
                }
                dead.close();          // behind the pool's back, as a connection killed
                Thread.sleep(600);     // past the half second a connection just given back is lent unasked
                try (Sessions.Session s = borrow(url)) {
                    assertNotSame(dead, connection(s));
                    assertEquals("1", one(s, "SELECT n FROM t"));
                }
            }
            Thread.sleep(10);
            ConnectionPool.inUse().evict();     // each idle longer than the pool keeps one: closed
            assertEquals(0, kept(url));
            try (Sessions.Session s = borrow(url)) {
                assertThrows(com.legend.error.DataError.class, () -> one(s, "SELECT n FROM t"), "a database opened anew");
            }
        } finally {
            ConnectionPool.use(was).close();
        }
    }

    /** DuckDB's route as a driver's that differs would say it: an option each statement is told, the values it takes a
     *  parameter as, and another question to tell whether a connection is alive. */
    private static final class Differs implements AdbcRoute {
        private final Map<String, String> told;
        private final java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();

        Differs(Map<String, String> told) {
            this.told = told;
        }

        @Override
        public DatabaseConnector connector() {
            return DuckDbConnector.INSTANCE;
        }

        @Override
        public String typeName(com.legend.adbc.ArrowField field) {
            return DuckDbRoute.INSTANCE.typeName(field);
        }

        @Override
        public Map<String, String> statementOptions() {
            return told;
        }

        @Override
        public ArrowValue bound(ArrowValue value) {
            return value instanceof ArrowValue.None ? new ArrowValue.One(ArrowValue.Type.TEXT, "none") : value;
        }

        @Override
        public boolean countsItsRows() {
            return true;
        }

        @Override
        public void ask(AdbcConnection connection) throws com.legend.adbc.AdbcException {
            asked.incrementAndGet();
            connection.currentSchema();
        }
    }

    private static Sessions.Session borrow(String url, AdbcRoute route) {
        return Sessions.open(new Sessions.Opening.Url(url), new StandIn() {
            @Override
            public AdbcRoute route() {
                return route;
            }
        }, null, false, OPENING);
    }

    @Test
    void whatItsDriverTakesOtherwiseItsRouteSays() throws Exception {
        Differs route = new Differs(Map.of("adbc.ingest.mode", "adbc.ingest.mode.append"));
        String url = url("differs");
        try (Sessions.Session s = borrow(url, route)) {
            assertEquals(1, route.asked.get(), "asked as it was opened");
            List<String> answered = new java.util.ArrayList<>();
            var slot = new com.legend.executionplan.ExecutionPlan.Slot("p",
                    new com.legend.executionplan.ExecutionPlan.Binding.One("VARCHAR", null));
            try (var run = com.legend.base.RunScope.enter()) {
                s.statements().query(PlannedSql.fromPlan("SELECT ? || '/' || ?"), List.of(slot, slot),
                        List.of(new PlanParameters.None(), new PlanParameters.One("b")), answered::add);
            }
            assertEquals(List.of("none/b"), answered, "each value as its driver takes it");
            // DuckDB counts a change's rows, and answers one row that says how many: an answer short of its count
            try (var run = com.legend.base.RunScope.enter()) {
                s.statements().execute(PlannedSql.fromPlan("CREATE OR REPLACE TABLE short_of(n INT)"));
                PlannedSql three = PlannedSql.fromPlan("INSERT INTO short_of VALUES (1), (2), (3)");
                assertEquals("the driver counted 3 rows in its answer and gave 1",
                        assertThrows(com.legend.error.DataError.class, () -> s.statements().query(three, List.of(), List.of(),
                                row -> { })).getMessage());
            }
        }
        Thread.sleep(600);     // past the half second a connection just given back is lent unasked
        try (Sessions.Session s = borrow(url, route)) {
            assertEquals(2, route.asked.get(), "and before an idle one is lent");
        }
        com.legend.error.DataError refused = assertThrows(com.legend.error.DataError.class,
                () -> borrow(url("told"), new Differs(Map.of("adbc.ingest.mode", "sideways"))));
        assertTrue(String.valueOf(refused.getMessage()).contains("Invalid ingestion mode"), "each statement is told its"
                + " options, the setup's first: " + refused.getMessage());
    }

    /** A snapshot at a level its plan has no statement for is refused by name, before its transaction opens, and the
     *  session goes on. */
    @Test
    void aSnapshotAtALevelNoStatementSetsIsRefusedByName() throws Exception {
        try (Sessions.Session s = borrow(url("level"))) {
            try (var run = com.legend.base.RunScope.enter()) {
                Statements st = s.statements();
                boolean[] ran = {false};
                com.legend.error.NotImplementedException refused = assertThrows(
                        com.legend.error.NotImplementedException.class,
                        () -> st.inSnapshot(ExecutionPlan.Keyed.Snapshot.REPEATABLE_READ, () -> ran[0] = true));
                assertTrue(refused.getMessage().startsWith("a snapshot at REPEATABLE_READ on DuckDB"),
                        refused.getMessage());
                assertTrue(!ran[0] && connection(s).autoCommit(), "nothing ran, and no transaction was opened");
            }
            assertEquals("1", one(s, "SELECT 1"));
        }
    }

    /** A library no property names is refused by name, not looked for. */
    @Test
    void aDriverNotGivenIsRefusedByItsPropertysName() {
        AdbcConnector unnamed = new StandIn() {
            @Override
            public String library() {
                return "legend.adbc.standin";
            }
        };
        assertEquals("DuckDB's ADBC driver is not given: name its library with -Dlegend.adbc.standin=FILE",
                assertThrows(com.legend.error.NotImplementedException.class, () -> unnamed.connect("standin://"))
                        .getMessage());
    }

    /** Two requests that open one server's connections at once open its database once, the second waiting for the
     *  first as every request waits. */
    @Test
    void requestsAtOnceOpenItsDatabaseOnce() throws Exception {
        String url = url("at once");
        int requests = 6;
        var together = new java.util.concurrent.CyclicBarrier(requests);
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(requests)) {
            List<java.util.concurrent.Future<AdbcConnection>> opened = new java.util.ArrayList<>();
            for (int i = 0; i < requests; i++) {
                String table = "t" + i;
                opened.add(threads.submit(() -> {
                    together.await();
                    try (Sessions.Session s = borrow(url)) {
                        on(s).execute("CREATE TABLE " + table + " AS SELECT 1 AS n");
                        together.await();   // every connection out at once
                        return connection(s);
                    }
                }));
            }
            java.util.Set<AdbcConnection> connections = new java.util.HashSet<>();
            for (var each : opened) {
                connections.add(each.get());
            }
            assertEquals(requests, connections.size());
        }
        try (Sessions.Session s = borrow(url)) {
            assertEquals("6", one(s, "SELECT count(*)::VARCHAR FROM duckdb_tables()"), "one database, every table in it");
        }
    }
}
