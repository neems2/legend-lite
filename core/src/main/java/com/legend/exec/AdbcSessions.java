// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcException;
import com.legend.base.Nullable;
import com.legend.executionplan.PlannedSql;

import java.util.List;

/**
 * THE SESSIONS READ THROUGH ADBC, for any database (2026-12-20): a session is an ADBC connection and its statements
 * {@link AdbcStatements}; what one database adds is its {@link AdbcRoute}. Exec's other classes reach a session through
 * {@link Sessions.Library} and name no database.
 */
final class AdbcSessions {

    private AdbcSessions() {
    }

    /** What stands beneath one session alone, let go after its connection: its database, or a hold on one. */
    @FunctionalInterface
    interface Beneath {
        void close() throws AdbcException;
    }

    /** A session that OWNS {@code connection}, and {@code beneath} it what was made for it alone, where one is given:
     *  closing the session closes the connection, then that. */
    static Sessions.Session owned(AdbcConnection connection, @Nullable Beneath beneath, AdbcRoute route,
            Sessions.@Nullable FileFolder folder) {
        return new Native(connection, beneath, true, route, folder);
    }

    /** A session over the {@code connection} its caller keeps: closing it closes nothing. */
    static Sessions.Session borrowed(AdbcConnection connection, AdbcRoute route, Sessions.@Nullable FileFolder folder) {
        return new Native(connection, null, false, route, folder);
    }

    /** A session on the one connection of {@code database}, made for it alone: closing the session closes both. */
    static Sessions.Session alone(AdbcDatabase database, AdbcRoute route, Sessions.@Nullable FileFolder folder) {
        try {
            return owned(database.connect(), database::close, route, folder);
        } catch (AdbcException e) {
            com.legend.error.DataError refused = connectionError(e);
            try {
                database.close();
            } catch (AdbcException close) {
                refused.addSuppressed(close);
            }
            throw refused;
        }
    }

    /** A connection of its own to the server database {@code hold} holds, as a pool keeps one ({@link AdbcConnector});
     *  the hold let go with it. */
    static Link link(AdbcDatabases.Hold hold, AdbcRoute route) {
        boolean connected = false;
        try {
            Link link = new AdbcLink(hold.connect(), hold, route);
            connected = true;
            return link;
        } finally {
            if (!connected) {
                hold.close();
            }
        }
    }

    /** A connection through ADBC as a pool keeps one. */
    private record AdbcLink(AdbcConnection connection, AdbcDatabases.Hold hold, AdbcRoute route) implements Link {

        @Override
        public Sessions.Session lent() {
            return borrowed(connection, route, null);
        }

        @Override
        public Sessions.Session owned() {
            return AdbcSessions.owned(connection, hold::close, route, null);
        }

        @Override
        public void setUp(List<PlannedSql> opening) {
            AdbcStatements.setUp(connection, route, opening);
            try {
                connection.currentSchema();
            } catch (AdbcException e) {
                if (e.notOffered()) {
                    // refused as it is opened: asked of an idle one later, the refusal would read as a dead connection
                    throw new com.legend.error.NotImplementedException("a pool of connections to " + route.connector().type()
                            + ": its ADBC driver does not answer a connection's current schema, which is how a pooled"
                            + " one is asked whether it is alive (" + e.getMessage() + ")");
                }
                throw connectionError(e);
            }
        }

        /** {@inheritDoc} The database's answer to a question its driver sends it
         *  ({@link AdbcConnection#currentSchema}): a failure is no. How long it waits on a network gone quiet is the
         *  driver's own (an option of its connection's, where it has one). */
        @Override
        public boolean alive() {
            try {
                connection.currentSchema();
                return true;
            } catch (AdbcException | IllegalStateException e) {
                return false;
            }
        }

        @Override
        public void endTransaction() {
            try {
                if (!connection.autoCommit()) {
                    connection.rollback();
                    connection.setAutoCommit(true);
                }
            } catch (AdbcException e) {
                throw connectionError(e);
            }
        }

        @Override
        public void close() {
            try {
                connection.close();
            } catch (AdbcException | IllegalStateException e) {
                throw new com.legend.error.DataError("the connection did not close: " + e.getMessage(), e);
            } finally {
                hold.close();
            }
        }
    }

    /** The ADBC connection beneath {@code session}, or null for a session read another way: what exec's own tests read
     *  the session's database through (a statement of their own, beside the plan's). */
    static @Nullable AdbcConnection adbcOf(Sessions.Session session) {
        return Sessions.root(session) instanceof Native n ? n.c : null;
    }

    /** A session's open or close failed: {@code CONNECTION_ERROR}, the database's own message verbatim and its SQLSTATE
     *  where it gave one, as {@link RaisedErrors#connectionError(java.sql.SQLException)} words a driver's. */
    static com.legend.error.DataError connectionError(AdbcException e) {
        String own = String.valueOf(e.getMessage());
        return com.legend.error.DataError.database(com.legend.error.ErrorKind.CONNECTION_ERROR, e.sqlState(), own, own,
                e);
    }

    /** A session through ADBC. It has no JDBC connection ({@link Sessions.Library}): every act on it is its
     *  statements' or its own. */
    private static final class Native extends Sessions.Library {
        private final AdbcConnection c;
        private final @Nullable Beneath beneath;
        private final boolean owning;
        private final AdbcRoute route;
        private final Sessions.@Nullable FileFolder folder;
        private final SessionState state = new SessionState();

        Native(AdbcConnection c, @Nullable Beneath beneath, boolean owning, AdbcRoute route,
                Sessions.@Nullable FileFolder folder) {
            this.c = c;
            this.beneath = beneath;
            this.owning = owning;
            this.route = route;
            this.folder = folder;
        }

        @Override
        Sessions.@Nullable FileFolder fileFolder() {
            return folder;
        }

        @Override
        public SessionState state() {
            return state;
        }

        @Override
        Statements statementsWith(SessionState state) {
            return new AdbcStatements(c, route, state);
        }

        @Override
        boolean closedNow() {
            return c.closed();
        }

        @Override
        String product() {
            return route.connector().jdbcProduct();
        }

        @Override
        void turn(boolean begin) {
            try {
                if (begin) {
                    c.setAutoCommit(false);
                } else {
                    c.rollback();
                    c.setAutoCommit(true);
                }
            } catch (AdbcException e) {
                throw new com.legend.error.DataError(String.valueOf(e.getMessage()), e);
            }
        }

        @Override
        public void close() {
            if (!owning) {
                return;
            }
            try {
                try {
                    c.close();
                } finally {
                    if (beneath != null) {
                        beneath.close();
                    }
                }
            } catch (AdbcException | IllegalStateException e) {
                // a DataError as a kept file's holder's close is: the keeper drops one as a session that closed, and
                // its sweep goes on
                throw new com.legend.error.DataError(product() + "'s connection did not close: " + e.getMessage(), e);
            }
        }
    }
}
