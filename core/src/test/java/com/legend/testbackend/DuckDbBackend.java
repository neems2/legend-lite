// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.model.ConnectionDefinition.DatabaseType;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** DuckDB's sessions: a private in-memory instance each, the platform's own engine ({@code Databases.PLATFORM}), read
 *  through its C library as the product reads it: a test's JDBC is {@link DuckDbJdbc}, over the same engine the product's
 *  session is on (the serving path's step 8, 2026-12-14). Its corpus workspaces are catalogs of one long-lived
 *  in-process instance ({@link DuckDbWorkspaces}). */
final class DuckDbBackend extends InProcessBackend {

    static final DuckDbBackend INSTANCE = new DuckDbBackend();

    /** The workspaces' instance: its root a connection of its own, every other connection another to its database. */
    private final DuckDbWorkspaces workspaces = new DuckDbWorkspaces(new DuckDbWorkspaces.Instance() {
        @Override
        public Connection root() throws SQLException {
            return DuckDbJdbc.memory(spillingOnly());
        }

        @Override
        public Connection another(Connection root) throws SQLException {
            return java.util.Objects.requireNonNull(DuckDbJdbc.adapterOf(root), "the root is the tests' DuckDB").another();
        }
    });

    /** The settings of a test's in-memory DuckDB: a folder of its own to spill to, as the product's private instance
     *  has ({@code DuckDbConnector.privateSession}), under the test's temporary folder; its memory the database's own,
     *  as the product's is where no server shares the machine. */
    private static java.util.Map<String, String> spillingOnly() {
        return java.util.Map.of("temp_directory", java.nio.file.Path.of(System.getProperty("java.io.tmpdir"),
                "legend-lite-duckdb", "test-" + SPILLS.incrementAndGet()).toString());
    }

    private static final java.util.concurrent.atomic.AtomicLong SPILLS = new java.util.concurrent.atomic.AtomicLong();

    private DuckDbBackend() {
    }

    /** A DuckDB database in {@code file}, on a connection of its own: the Arrow scorecard's generated relation and its
     *  raw read, the reference its speed is measured against (docs/ARROW_DATA_PATH_PLAN_2026_12_06.md section 3,
     *  2026-12-07). */
    static Connection openFile(java.nio.file.Path file) throws SQLException {
        return DuckDbJdbc.file(file);
    }

    /** {@inheritDoc} DuckDB's in memory, through its C library (its connector opens no JDBC connection). */
    @Override
    Connection openPrivate(com.legend.executionplan.DatabaseType t,
            com.legend.executionplan.ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings)
            throws SQLException {
        if (settings != null) {
            throw new SQLException("DuckDB's private instance takes no settings: " + settings);
        }
        return DuckDbJdbc.memory(spillingOnly());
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

    @Override
    public Connection openWorkspace() throws SQLException {
        return workspaces.open();
    }

    /** Another connection to the session's database, pointed back at its workspace's catalog (another connection
     *  starts outside it; the session's catalog is known without a statement, safe while the session holds an open
     *  streamed result). */
    @Override
    public Connection readerOn(Connection session) throws SQLException {
        String ws = session.getCatalog();
        if (ws == null || ws.isBlank()) {
            throw new SQLException("a DuckDB session that names no catalog: no reader can be pointed at its data");
        }
        DuckDbJdbc.Conn on = DuckDbJdbc.adapterOf(session);
        if (on == null) {
            throw new SQLException("not a DuckDB session of the tests': no reader can be pointed at its data");
        }
        DuckDbJdbc.Conn reader = on.another();
        try (Statement st = reader.createStatement()) {
            com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
            st.execute("USE " + ws);
        } catch (SQLException e) {
            reader.close();
            throw e;
        }
        reader.catalog(ws);
        return reader;
    }
}
