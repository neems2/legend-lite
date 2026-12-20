// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcException;
import com.legend.exec.DuckDbTestSessions;
import com.legend.exec.Sessions;
import com.legend.model.ConnectionDefinition.DatabaseType;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * DuckDB's sessions: a private in-memory instance each, the platform's own engine ({@code Databases.PLATFORM}), READ
 * THROUGH ADBC AS THE PRODUCT READS IT (2026-12-20): every session a test holds
 * ({@link #openSession}, a workspace, a file's, a bare engine's) is an ADBC connection, with no JDBC connection
 * beneath it, and what the tests' helpers do on one -- record, count, hold a case's transaction -- is done on the
 * session ({@link #ownSessions}). Its corpus workspaces are catalogs of one long-lived in-memory instance
 * (session-topology ruling 2026-08-14; {@link DuckDbWorkspaces} is the same design over JDBC, the warehouse's).
 *
 * <p>{@link #open()} still answers a JDBC connection, by DuckDB's own driver, a private instance of its own: for the
 * JDBC implementation's own tests and the referees ({@code TestsHoldSessionsCensusTest}'s named lists), which read a
 * database by its driver. The driver is the tests' alone; no product class opens DuckDB by it.
 */
final class DuckDbBackend extends InProcessBackend {

    static final DuckDbBackend INSTANCE = new DuckDbBackend();

    /** family + private + probe + headroom; more open workspaces than this means a close/DETACH leak, which must fail
     *  fast ({@link DuckDbWorkspaces}'s ceiling). */
    private static final int LEAK_CEILING = 8;

    /** The workspaces' instance, opened on first use and kept for the JVM, and its root connection: the one the
     *  workspaces' catalogs are attached and detached over. */
    private @com.legend.base.Nullable AdbcDatabase workspaces;
    private @com.legend.base.Nullable AdbcConnection root;
    private final AtomicInteger ids = new AtomicInteger();
    private final Set<String> live = new java.util.LinkedHashSet<>();

    /** A bare engine's database by its first connection, so a second session can be opened on it ({@link #again});
     *  the entry clears with the connection. */
    private final Map<AdbcConnection, AdbcDatabase> bare = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    private DuckDbBackend() {
    }

    // ------------------------------------------------------------------ JDBC: the driver's own tests, the referees

    /** A DuckDB database in {@code file}, on a JDBC connection of its driver's own: the Arrow scorecard's raw read,
     *  the reference its speed is measured against (docs/ARROW_DATA_PATH_PLAN_2026_12_06.md section 3, 2026-12-07). */
    static Connection openFile(java.nio.file.Path file) throws SQLException {
        return DriverManager.getConnection("jdbc:duckdb:" + file);
    }

    /** {@inheritDoc} DuckDB's in memory, by its JDBC driver (its connector opens none: the product's is a session
     *  through ADBC, {@link #openSession}). */
    @Override
    Connection openPrivate(com.legend.executionplan.DatabaseType t,
            com.legend.executionplan.ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings)
            throws SQLException {
        if (settings != null) {
            throw new SQLException("DuckDB's private instance takes no settings: " + settings);
        }
        return DriverManager.getConnection("jdbc:duckdb:");
    }

    // ------------------------------------------------------------------ the product's sessions, through ADBC

    @Override
    public Sessions.Session openSession() {
        return openSession(com.legend.model.ConnectionData.PRODUCT);
    }

    /** A private in-memory instance as the product opens one ({@code Sessions.openPrivate}), the dialect's session
     *  statements run on it, as a plan's run runs them first -- counted as the session's. */
    @Override
    public Sessions.Session openSession(com.legend.model.ConnectionData style) {
        com.legend.executionplan.DatabaseType t = com.legend.planner.ConnectionPlans.type(type());
        com.legend.executionplan.ExecutionPlan.Target target = com.legend.planner.Targets.of(
                new com.legend.executionplan.ExecutionPlan.Database.Platform(t, null),
                com.legend.database.Databases.dialect(type(), com.legend.database.Databases.settings(style.sessionSettings())));
        Sessions.Session session = Sessions.openPrivate(t, target.settings());
        try {
            for (String statement : target.session()) {
                send(DuckDbTestSessions.connectionOf(session), statement);
            }
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
        return TestSessions.opened(session, type());
    }

    /** {@inheritDoc} A private in-memory instance whose session carries {@code folder}
     *  ({@code DuckDbTestSessions.owned}), the dialect's session statements run on it as {@link #openSession()} runs
     *  them. */
    @Override
    public Sessions.Session openSession(Sessions.FileFolder folder) {
        Sessions.Session session = alone(folder);
        AdbcConnection c = DuckDbTestSessions.connectionOf(session);
        try {
            com.legend.executionplan.ExecutionPlan.Target target = com.legend.planner.Targets.of(
                    new com.legend.executionplan.ExecutionPlan.Database.Platform(
                            com.legend.planner.ConnectionPlans.type(type()), null),
                    com.legend.database.Databases.dialect(type(), com.legend.database.Databases.settings(
                            com.legend.model.ConnectionData.PRODUCT.sessionSettings())));
            for (String statement : target.session()) {
                send(c, statement);
            }
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
        return TestSessions.opened(session, type());
    }

    /** {@code sql}, the backend's own statement, sent on {@code c} and counted as the session's. */
    private static void send(AdbcConnection c, String sql) {
        com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
        try {
            DuckDbTestSessions.run(c, sql);
        } catch (AdbcException e) {
            throw new com.legend.error.DataError(String.valueOf(e.getMessage()), e);
        }
    }

    /** A DuckDB database in {@code file}, as the session a test holds: the Arrow scorecard's generated relation. The
     *  file's engine is the process's one for it (the connector's own), which the product's own sessions on
     *  the file share. */
    static Sessions.Session fileSession(java.nio.file.Path file) {
        return TestSessions.opened(DuckDbTestSessions.file(file.toString()), DatabaseType.DuckDB);
    }

    /** A session on an in-memory database of its own, closed with it; a load's file read from {@code folder} alone,
     *  where one is given. */
    private Sessions.Session alone(Sessions.@com.legend.base.Nullable FileFolder folder) {
        AdbcDatabase database = DuckDbTestSessions.memory(Map.of());
        try {
            AdbcConnection c = connect(database);
            bare.put(c, database);
            return DuckDbTestSessions.owned(c, database::close, folder);
        } catch (RuntimeException e) {
            try {
                database.close();
            } catch (AdbcException close) {
                e.addSuppressed(close);
            }
            throw e;
        }
    }

    private static AdbcConnection connect(AdbcDatabase database) {
        try {
            return database.connect();
        } catch (AdbcException e) {
            throw new com.legend.error.DataError(String.valueOf(e.getMessage()), e);
        }
    }

    /** A private in-memory instance AS THE ENGINE COMES: its own defaults, none of the product's settings and no
     *  session setup ({@code TestBackends.bare}). */
    Sessions.Session bare() {
        return TestSessions.opened(alone(null), DatabaseType.DuckDB);
    }

    /** Another session on the bare instance {@code session} is on ({@link #bare}), while that one is open: a second
     *  connection to one in-memory database, with no variable of the first's. */
    Sessions.Session again(Sessions.Session session) {
        AdbcDatabase database = bare.get(DuckDbTestSessions.connectionOf(session));
        if (database == null) {
            throw new IllegalStateException("not a bare DuckDB session of this backend's: no second session on it");
        }
        return TestSessions.opened(DuckDbTestSessions.owned(connect(database), null, null), DatabaseType.DuckDB);
    }

    @Override
    public DatabaseType type() {
        return DatabaseType.DuckDB;
    }

    @Override
    public String name() {
        return "duckdb";
    }

    /** The platform's session in UTC, so TIMESTAMPTZ values come back in UTC (DuckDB's own syntax). */
    @Override
    public java.util.List<String> sessionSetUp() {
        return java.util.List.of("SET timezone='UTC'");
    }

    /** DuckDB's own fence, the warehouse server's lockdown (Database.lockDown): the allowed directories first, then
     *  external access off, which a session cannot turn back on. */
    @Override
    public java.util.List<String> fenceTo(java.nio.file.Path folder) {
        return java.util.List.of("SET allowed_directories = ['" + folder.toAbsolutePath().toString().replace("'", "''")
                + "']",
                "SET enable_external_access = false");
    }

    // ------------------------------------------------------------------ the corpus's workspaces

    /** {@inheritDoc} Refused: a DuckDB workspace is a session through ADBC ({@link #openWorkspaceSession}),
     *  never a JDBC connection. */
    @Override
    public Connection openWorkspace() throws SQLException {
        throw new SQLException("a DuckDB workspace is a session read through ADBC (openWorkspaceSession),"
                + " never a JDBC connection");
    }

    /** A fresh workspace: a catalog of its own on the one long-lived instance ({@code ATTACH ':memory:'}; the name
     *  collision-proof, {@code __ws_N}), and a connection of its own using it, in UTC; closing the session closes the
     *  connection and detaches the catalog. A leaked workspace trips the ceiling on the next open. */
    @Override
    public synchronized Sessions.Session openWorkspaceSession() {
        AdbcConnection r = root();
        if (live.size() >= LEAK_CEILING) {
            throw new IllegalStateException("workspace leak: " + live.size() + " catalogs still attached " + live
                    + " -- a session was not closed (DETACH rides close())");
        }
        String ws = "__ws_" + ids.getAndIncrement();
        send(r, "ATTACH ':memory:' AS " + ws);
        AdbcConnection c;
        try {
            c = connect(java.util.Objects.requireNonNull(workspaces));
        } catch (RuntimeException e) {
            detach(ws);
            throw e;
        }
        live.add(ws);
        // the workspace's teardown rides the session's close, as every call site's close discipline expects
        Sessions.Session session = DuckDbTestSessions.owned(c, () -> detach(ws), null);
        try {
            send(c, "USE " + ws);
            // (harness WARMUP of the dialect's own session contract: the DECISION lives in the dialect's session
            // initialisation (B6); this pre-applies it to pooled workspaces before any execute)
            send(c, "SET TimeZone='UTC'");
        } catch (RuntimeException e) {
            session.close();
            throw e;
        }
        return TestSessions.opened(session, type());
    }

    /** {@inheritDoc} DuckDB's database is the same under every style: its one workspace. */
    @Override
    public Sessions.Session openWorkspaceSession(com.legend.model.ConnectionData style) {
        return openWorkspaceSession();
    }

    private AdbcConnection root() {
        AdbcConnection r = root;
        if (r == null) {
                AdbcDatabase database = DuckDbTestSessions.memory(Map.of());
            r = connect(database);
            workspaces = database;
            // threads is global: set once, on the root
            send(r, "SET threads=1");
            root = r;
        }
        return r;
    }

    private synchronized void detach(String ws) {
        long t0 = System.nanoTime();
        try {
            com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
            DuckDbTestSessions.run(root(), "DETACH " + ws);
            long dt = System.nanoTime() - t0;
            WorkspaceCensus.closed(dt);
            if (com.legend.diagnostics.Diagnostics.on("detach-trace") && dt > 20_000_000L) {
                System.out.println("[ws-detach] " + dt / 1_000_000L + "ms " + ws);
            }
        } catch (AdbcException | RuntimeException e) {
            // a failed DETACH must not mask the test's own outcome, but it may not vanish either: the ceiling above
            // turns a leak into a loud failure within a few sessions
        } finally {
            live.remove(ws);
        }
    }

    // ------------------------------------------------------------------ the helpers' acts on a session

    @Override
    public OwnSessions ownSessions() {
        return OWN;
    }

    private static final OwnSessions OWN = new OwnSessions() {
        @Override
        public boolean isOne(Sessions.Session session) {
            return DuckDbTestSessions.isOne(session);
        }

        @Override
        public Sessions.Session recording(Sessions.Session session, java.util.List<String> into, boolean owning) {
            return DuckDbTestSessions.watching(session, new DuckDbTestSessions.Watch() {
                @Override
                public void sent(String text) {
                    into.add(text);
                }

                @Override
                public void fetched(int rows) {
                }
            }, owning);
        }

        @Override
        public Sessions.Session countingRows(Sessions.Session session, AtomicInteger fetched) {
            return DuckDbTestSessions.watching(session, new DuckDbTestSessions.Watch() {
                @Override
                public void sent(String text) {
                }

                @Override
                public void fetched(int rows) {
                    fetched.addAndGet(rows);
                }
            }, false);
        }

        @Override
        public void begin(Sessions.Session session) {
            DuckDbTestSessions.begin(session);
        }

        @Override
        public void rollback(Sessions.Session session) {
            DuckDbTestSessions.rollback(session);
        }

        @Override
        public void commit(Sessions.Session session) {
            DuckDbTestSessions.commit(session);
        }

        @Override
        public boolean transactionOpen(Sessions.Session session) {
            return DuckDbTestSessions.transactionOpen(session);
        }

        /** {@inheritDoc} DuckDB writes a list's, an array's, a struct's, a map's or a union's text by its own cast:
         *  every column of the answer cast to VARCHAR, in the answer's order. */
        @Override
        public String asTexts(String sql, java.util.List<String> reported) {
            for (String type : reported) {
                String t = type.toUpperCase(java.util.Locale.ROOT);
                if (t.endsWith("]") || t.startsWith("STRUCT(") || t.startsWith("MAP(") || t.startsWith("UNION(")) {
                    return "SELECT CAST(COLUMNS(*) AS VARCHAR) FROM (" + sql + ") AS texts";
                }
            }
            return sql;
        }

        @Override
        public java.util.List<java.util.List<String>> refereeTexts(Sessions.Session session, String sql) {
            try {
                return DuckDbTestSessions.run(DuckDbTestSessions.connectionOf(session),
                        "SELECT CAST(COLUMNS(*) AS VARCHAR) FROM (" + sql + ") AS texts");
            } catch (AdbcException e) {
                throw new com.legend.error.DataError(String.valueOf(e.getMessage()), e);
            }
        }
    };
}
