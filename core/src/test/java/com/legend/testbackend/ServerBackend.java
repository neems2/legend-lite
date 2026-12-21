// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.exec.AdbcTestSessions;
import com.legend.exec.Sessions;
import com.legend.model.AuthenticationSpec;
import com.legend.model.ConnectionDefinition;
import com.legend.model.ConnectionSpecification;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** A database the tests run on an embedded server of this JVM ({@code com.legend.testing}): each session a new one on
 *  the server's test database, the system connection a session of the same server, and the storeless runtime the
 *  server's coordinates. */
abstract class ServerBackend implements TestBackend {

    /** The address every embedded server of this JVM listens on. */
    static final String HOST = "127.0.0.1";

    /** The server's port (starting the server on first use). */
    abstract int port();

    /** The test database a session is on. */
    abstract String database();

    /** A new session on the server's database {@code database}. */
    abstract Connection session(String database) throws SQLException;

    /** The platform's system connection: by default a session like any other. */
    Connection system() throws SQLException {
        return session(database());
    }

    /**
     * A session on {@code database} opened as the PLATFORM opens one: at the URL this database's connector makes from a
     * static datasource on this server ({@code exec.Sessions.openingFor}), with only the launcher's {@code settings}
     * (its user, its own options) beside it. The coordinates a model declares for this backend
     * ({@link #specificationAndAuth}) and the session a test runs on are then one route, by construction: a connector
     * whose URL left the server would fail every session here (the dialect program's Phase 6, 2026-10-17: each
     * backend opened its launcher's own URL, a second route the declared coordinates were never checked against).
     */
    final Connection openedAsThePlatformOpens(String database, Properties settings) throws SQLException {
        return DriverManager.getConnection(url(database), settings);
    }

    /** The URL this database's connector makes from a static datasource on this server. */
    private String url(String database) {
        ConnectionDefinition declared = new ConnectionDefinition("test::" + name(), null, type(),
                new ConnectionSpecification.StaticDatasource(HOST, port(), database), new AuthenticationSpec.TestAuth());
        if (!(Sessions.openingFor(com.legend.planner.ConnectionPlans.of(declared)) instanceof Sessions.Opening.Url url)) {
            throw new IllegalStateException(type() + "'s connector opens no URL for a static datasource");
        }
        return url.url();
    }

    // ------------------------------------------------------------------ the sessions a test holds

    /** Whether the product reads this database through its ADBC driver: every session a test holds is then its connector's
     *  ({@link #connected}); else it is over the JDBC connection {@link #session} opens (2026-12-21,
     *  docs/designs/2026-12-20-any-database-through-adbc.md: the connector is asked, so a lane follows it). */
    final boolean readThroughAdbc() {
        return AdbcTestSessions.readsThroughAdbc(planType());
    }

    /** A session on {@code database} as the product's connector opens one through ADBC, as the launcher's user
     *  ({@link #asLauncher}); closing it closes its connection, then {@code beneath} (null: nothing). */
    final Sessions.Session connected(String database, AdbcTestSessions.@com.legend.base.Nullable Beneath beneath) {
        return TestSessions.refereed(TestSessions.opened(AdbcTestSessions.server(planType(), asLauncher(url(database)),
                beneath), type()), () -> session(database));
    }

    /** {@code url} as the launcher's user, in the URL's own words: an ADBC driver is told no other way who connects. A
     *  backend whose database the product reads through ADBC says it; any other is never asked. */
    String asLauncher(String url) {
        throw new com.legend.error.NotImplementedException("the test backend '" + name() + "' does not say how its URL"
                + " names the launcher's user: its database is read through ADBC and nothing opens it so yet");
    }

    @Override
    public final Sessions.Session openSession() {
        return readThroughAdbc() ? connected(database(), null) : TestBackend.super.openSession();
    }

    /** {@inheritDoc} A server's database is the same under every style. */
    @Override
    public final Sessions.Session openSession(com.legend.model.ConnectionData style) {
        return openSession();
    }

    /** {@inheritDoc} Refused by name where the product reads it through ADBC: no server's load reads a folder so yet. */
    @Override
    public final Sessions.Session openSession(Sessions.FileFolder folder) {
        if (readThroughAdbc()) {
            throw new com.legend.error.NotImplementedException("the test backend '" + name() + "' opens no session read"
                    + " through ADBC whose database reads a load's file from a folder");
        }
        return TestBackend.super.openSession(folder);
    }

    @Override
    public final Sessions.Session openSystemSession() {
        return readThroughAdbc() ? connected(database(), null) : TestBackend.super.openSystemSession();
    }

    /** Its name: what a parameterised test shows. */
    @Override
    public final String toString() {
        return name();
    }

    @Override
    public final Connection open() throws SQLException {
        return session(database());
    }

    @Override
    public final boolean inProcess() {
        return false;
    }

    @Override
    public final Connection openSystem() throws SQLException {
        return system();
    }

    /** The server's coordinates, as they are (C3b): a static datasource on this JVM's server. */
    @Override
    public String specificationAndAuth() {
        return "specification: Static { name: '" + database() + "'; host: '" + HOST + "'; port: " + port() + "; };\n"
                + "  auth: Test";
    }
}
