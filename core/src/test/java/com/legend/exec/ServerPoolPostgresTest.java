// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;
import com.legend.model.AuthenticationSpec;
import com.legend.model.ConnectionDefinition;
import com.legend.model.ConnectionSpecification;
import com.legend.testing.EmbeddedPostgres;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A SERVER DATABASE'S POOL (the serving path's step 6, pooling; PR #276): the keeper's connections to a PostgreSQL
 * database a connection declares, on the cases the pool trial ran HikariCP and a pool of lite's own against
 * (2026-12-13, docs/records/serving-path-2026-12-11/results/29): a connection given back with a setting changed, a
 * temporary table and a transaction open is lent again as a fresh one's (HikariCP's kept the setting and the table);
 * one the server killed is not lent; a full pool answers busy after its wait; one past its lifetime or idle past the
 * idle close is closed. Each test its own database, so its own pool (a pool is the URL's).
 */
class ServerPoolPostgresTest {

    private static final AtomicInteger DATABASES = new AtomicInteger();

    /** The release Postgres's dialect declares, as a plan's target carries it. */
    private static final List<PlannedSql> RELEASE = PlannedSql.allFromPlan(
            com.legend.database.Databases.dialect(ConnectionDefinition.DatabaseType.Postgres).release());

    private Keeper.Limits was = Keeper.limits();

    @AfterEach
    void limitsBack() {
        Keeper.limits(was);
    }

    /** A database of the test's own, and its URL as the platform's server reaches it. */
    private static String database() throws SQLException {
        String name = "pool_" + DATABASES.incrementAndGet() + "_" + ProcessHandle.current().pid();
        try (Connection admin = DriverManager.getConnection(EmbeddedPostgres.shared().jdbcUrl("postgres"));
                Statement st = admin.createStatement()) {
            st.execute("CREATE DATABASE " + name);
        }
        return EmbeddedPostgres.shared().jdbcUrl(name);
    }

    private static Sessions.Session borrow(String url) throws SQLException {
        return Sessions.pooled(url, PostgresConnector.INSTANCE, RELEASE);
    }

    private static int backend(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT pg_backend_pid()")) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    private static String one(Connection c, String query) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(query)) {
            assertTrue(rs.next(), query);
            return rs.getString(1);
        }
    }

    @Test
    void postgresDeclaresItsReleaseAndADeclaredServersTargetCarriesIt() {
        assertEquals(List.of("DISCARD ALL"),
                com.legend.database.Databases.dialect(ConnectionDefinition.DatabaseType.Postgres).release());
        ExecutionPlan.Database declared = new ExecutionPlan.Database.Declared(com.legend.planner.ConnectionPlans.of(
                new ConnectionDefinition("store::Conn", "store::DB", ConnectionDefinition.DatabaseType.Postgres,
                        new ConnectionSpecification.StaticDatasource("127.0.0.1", 5432, "db"),
                        new AuthenticationSpec.TestAuth())), null);
        ExecutionPlan.Target target = com.legend.planner.Targets.of(declared,
                com.legend.database.Databases.dialect(ConnectionDefinition.DatabaseType.Postgres));
        assertEquals(List.of("DISCARD ALL"), target.release());
        // the plan's JSON keeps it
        ExecutionPlan.Target read = com.legend.executionplan.PlanJson.targetOf((com.legend.json.Json.Obj)
                com.legend.json.Json.parse(com.legend.json.Json.toCompact(
                        com.legend.executionplan.PlanJson.targetJson(target))));
        assertEquals(List.of("DISCARD ALL"), read.release());
    }

    @Test
    void aConnectionGivenBackIsLentAgain_leftAsAFreshOnes() throws SQLException {
        String url = database();
        int first;
        try (Sessions.Session b = borrow(url)) {
            Connection c = b.connection();
            first = backend(c);
            try (Statement st = c.createStatement()) {
                st.execute("SET statement_timeout = 1234");
                st.execute("CREATE TEMPORARY TABLE leftover(x int)");
            }
            c.setAutoCommit(false);
            try (Statement st = c.createStatement()) {
                st.execute("INSERT INTO leftover VALUES (1)");
            }
            // given back with its transaction open
        }
        assertEquals(1, Keeper.pooled(url));
        try (Sessions.Session b = borrow(url)) {
            Connection c = b.connection();
            assertEquals(first, backend(c), "the same connection, lent again");
            assertTrue(c.getAutoCommit());
            assertEquals("0", one(c, "SHOW statement_timeout"));
            assertNull(one(c, "SELECT to_regclass('pg_temp.leftover')::text"));
        }
    }

    /** The driver's own cache of the statements it prepared on the server is dropped with them: a statement prepared
     *  past the driver's threshold (five uses) before the release is prepared again after it, not run by a name the
     *  server no longer has. */
    @Test
    void aStatementPreparedOnTheServerBeforeTheReleaseRunsAfterIt() throws SQLException {
        String url = database();
        for (int round = 0; round < 2; round++) {
            try (Sessions.Session b = borrow(url)) {
                for (int i = 0; i < 10; i++) {
                    try (PreparedStatement ps = b.connection().prepareStatement("SELECT ?::int + 1")) {
                        ps.setInt(1, i);
                        try (ResultSet rs = ps.executeQuery()) {
                            assertTrue(rs.next());
                            assertEquals(i + 1, rs.getInt(1));
                        }
                    }
                }
            }
        }
        assertEquals(1, Keeper.pooled(url));
    }

    @Test
    void aConnectionTheServerKilledIsNotLent() throws Exception {
        String url = database();
        int killed;
        try (Sessions.Session b = borrow(url)) {
            killed = backend(b.connection());
        }
        try (Connection admin = DriverManager.getConnection(EmbeddedPostgres.shared().jdbcUrl("postgres"));
                Statement st = admin.createStatement()) {
            st.execute("SELECT pg_terminate_backend(" + killed + ")");
        }
        Thread.sleep(700);   // past the half second a connection given back is lent without asking
        try (Sessions.Session b = borrow(url)) {
            assertNotEquals(killed, backend(b.connection()));
            assertEquals("1", one(b.connection(), "SELECT 1"));
        }
        assertEquals(1, Keeper.pooled(url), "the dead one closed, one open");
    }

    @Test
    void aFullPoolAnswersBusyAfterItsWait() throws SQLException {
        Keeper.limits(new Keeper.Limits(was.idle(), was.most(), Duration.ofMillis(200), 1, was.lifetime()));
        String url = database();
        try (Sessions.Session held = borrow(url)) {
            long start = System.nanoTime();
            var busy = assertThrows(com.legend.error.Busy.class, () -> borrow(url));
            long waited = Duration.ofNanos(System.nanoTime() - start).toMillis();
            assertTrue(waited >= 190 && waited < 2_000, "waited " + waited + " ms");
            assertTrue(busy.getMessage().contains("in other requests' use (1)"), busy.getMessage());
            assertEquals("1", one(held.connection(), "SELECT 1"));
        }
        try (Sessions.Session b = borrow(url)) {
            assertEquals("1", one(b.connection(), "SELECT 1"));
        }
    }

    @Test
    void aConnectionPastItsLifetimeIsClosedWhenGivenBack() throws SQLException {
        Keeper.limits(new Keeper.Limits(was.idle(), was.most(), was.busy(), was.connections(), Duration.ZERO));
        String url = database();
        int first;
        try (Sessions.Session b = borrow(url)) {
            first = backend(b.connection());
        }
        assertEquals(0, Keeper.pooled(url));
        try (Sessions.Session b = borrow(url)) {
            assertNotEquals(first, backend(b.connection()));
        }
    }

    @Test
    void theSweepClosesAConnectionIdlePastTheIdleClose() throws SQLException {
        String url = database();
        try (Sessions.Session b = borrow(url)) {
            assertEquals("1", one(b.connection(), "SELECT 1"));
        }
        assertEquals(1, Keeper.pooled(url));
        Keeper.sweep();
        assertEquals(1, Keeper.pooled(url), "not idle for ten minutes");
        Keeper.limits(new Keeper.Limits(Duration.ZERO, was.most(), was.busy(), was.connections(), was.lifetime()));
        Keeper.sweep();
        assertEquals(0, Keeper.pooled(url));
    }

    /** A session the platform opens on a declared server whose target declares a release takes its connection from the
     *  pool and gives it back when it closes; one whose target declares none opens its own and closes it. */
    @Test
    void aSessionOnADeclaredServerIsPooledWhereItsTargetDeclaresARelease() throws SQLException {
        String url = database();
        Sessions.Opening.Url opening = new Sessions.Opening.Url(url);
        int first;
        try (Sessions.Session s = Sessions.open(opening, PostgresConnector.INSTANCE, null, false, RELEASE)) {
            first = backend(s.connection());
        }
        try (Sessions.Session s = Sessions.open(opening, PostgresConnector.INSTANCE, null, false, RELEASE)) {
            assertEquals(first, backend(s.connection()));
        }
        assertEquals(1, Keeper.pooled(url));
        Connection own;
        try (Sessions.Session s = Sessions.open(opening, PostgresConnector.INSTANCE, null, false, List.of())) {
            own = s.connection();
            assertNotEquals(first, backend(own));
        }
        assertTrue(own.isClosed(), "a session not pooled closes its connection");
        assertFalse(PostgresConnector.INSTANCE.serverAccess().isEmpty(), "Postgres's login is bounded");
    }
}
