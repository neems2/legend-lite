// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testing.EmbeddedPostgres;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;

/** Postgres's sessions: this JVM's embedded Postgres 16, a new session on its database {@code postgres}. A corpus
 *  workspace is a DATABASE of its own on that server (2026-10-12, docs/CLOUD_BACKENDS_PCT_2026_10_11.md §20: the corpus
 *  stores' declared schemas live inside it undisturbed, as in a DuckDB catalog), created over one administrative
 *  connection and dropped when the workspace's connection closes. */
final class PostgresBackend extends ServerBackend {

    static final PostgresBackend INSTANCE = new PostgresBackend();

    private final AtomicInteger workspaceIds = new AtomicInteger();

    /** The administrative connection (to the server's own {@code postgres} database): workspaces are made and dropped
     *  over it. */
    private @com.legend.base.Nullable Connection admin;

    private PostgresBackend() {
    }

    @Override
    public DatabaseType type() {
        return DatabaseType.Postgres;
    }

    @Override
    public String name() {
        return "postgres";
    }

    /** A session as the platform opens one, as the launcher's user. */
    @Override
    Connection session(String database) throws SQLException {
        java.util.Properties settings = new java.util.Properties();
        settings.setProperty("user", EmbeddedPostgres.USER);
        return openedAsThePlatformOpens(database, settings);
    }

    /** libpq reads the user from the URL's query, as pgjdbc does. */
    @Override
    String asLauncher(String url) {
        return url + "?user=" + EmbeddedPostgres.USER;
    }

    @Override
    int port() {
        return EmbeddedPostgres.shared().port();
    }

    @Override
    String database() {
        return "postgres";
    }

    @Override
    public Connection openWorkspace() throws SQLException {
        String ws = created();
        return closeDrops(session(ws), ws);
    }

    /** {@inheritDoc} The same database a workspace, read as the product reads one; closing the session drops it. */
    @Override
    public com.legend.exec.Sessions.Session openWorkspaceSession() {
        if (!readThroughAdbc()) {
            return super.openWorkspaceSession();
        }
        String ws;
        try {
            ws = created();
        } catch (SQLException e) {
            throw new com.legend.error.DataError(String.valueOf(e.getMessage()), e);
        }
        return connected(ws, () -> drop(ws));
    }

    /** {@inheritDoc} A server's database is the same under every style. */
    @Override
    public com.legend.exec.Sessions.Session openWorkspaceSession(com.legend.model.ConnectionData style) {
        return openWorkspaceSession();
    }

    /** A workspace's database, made. */
    private synchronized String created() throws SQLException {
        if (admin == null) {
            admin = session(database());
        }
        String ws = "ws_" + workspaceIds.getAndIncrement();
        try (Statement st = admin.createStatement()) {
            com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
            st.execute("CREATE DATABASE " + ws);
        }
        return ws;
    }

    /** The workspace's connection, whose close drops its database too. */
    private Connection closeDrops(Connection inner, String ws) {
        InvocationHandler h = (proxy, method, args) -> {
            if ("close".equals(method.getName())) {
                try {
                    inner.close();
                } finally {
                    drop(ws);
                }
                return null;
            }
            try {
                return method.invoke(inner, args);
            } catch (java.lang.reflect.InvocationTargetException e) {
                throw e.getCause();
            }
        };
        return (Connection) Proxy.newProxyInstance(PostgresBackend.class.getClassLoader(),
                new Class<?>[] {Connection.class}, h);
    }

    private synchronized void drop(String ws) {
        try (Statement st = admin.createStatement()) {
            com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
            st.execute("DROP DATABASE IF EXISTS " + ws + " WITH (FORCE)");
        } catch (SQLException e) {
            // a failed drop must not mask the test's own outcome; the server is this run's alone
            System.err.println("[corpus2] workspace " + ws + " not dropped: " + e.getMessage());
        }
    }

    /** A table just loaded has no planner statistics until auto-analyze runs on its own clock; without them a join of
     *  window results plans a nested loop over thousands of rows (heavy failures D1, 2026-12-10). */
    @Override
    public java.util.List<String> afterLoad(String storedTable) {
        return java.util.List.of("ANALYZE " + storedTable);
    }

    @Override
    public OwnSessions ownSessions() {
        return OWN;
    }

    private static final OwnSessions OWN = new AdbcActs() {
        /** {@inheritDoc} PostgreSQL writes an array's text by its own cast; any other column is read as it is. */
        @Override
        public String asTexts(String sql, java.util.List<String> reported) {
            if (reported.stream().noneMatch(type -> type.endsWith("[]"))) {
                return sql;
            }
            java.util.StringJoiner texts = new java.util.StringJoiner(", ");
            java.util.StringJoiner names = new java.util.StringJoiner(", ", " AS texts(", ")");
            for (int i = 0; i < reported.size(); i++) {
                texts.add(reported.get(i).endsWith("[]") ? "CAST(c" + i + " AS TEXT)" : "c" + i);
                names.add("c" + i);
            }
            return "SELECT " + texts + " FROM (" + sql + ")" + names;
        }

        /** {@inheritDoc} Refused: PostgreSQL's referee answers by its JDBC driver, on a connection of its own
         *  ({@link TestSessions#refereeOn}). */
        @Override
        public java.util.List<java.util.List<String>> refereeTexts(com.legend.exec.Sessions.Session session,
                String sql) {
            throw new com.legend.error.NotImplementedException("no referee reads on a PostgreSQL session read through"
                    + " ADBC: PostgresReferee has a connection of its own");
        }
    };
}
