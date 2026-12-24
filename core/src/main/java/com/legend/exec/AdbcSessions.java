// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcException;
import com.legend.base.Nullable;
import com.legend.executionplan.PlannedSql;

import java.util.ArrayList;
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
        return new Native(connection, route, folder, state -> {
            try {
                connection.close();
            } finally {
                if (beneath != null) {
                    beneath.close();
                }
            }
        });
    }

    /** A session over the {@code connection} its caller keeps: closing it closes nothing. */
    static Sessions.Session borrowed(AdbcConnection connection, AdbcRoute route, Sessions.@Nullable FileFolder folder) {
        return new Native(connection, route, folder, state -> { });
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

    /** A connection to a database many share, and its own hold on that database, let go after it. */
    record Link(AdbcConnection connection, AdbcDatabases.Hold hold, AdbcRoute route) {

        /** One on what {@code hold} holds, where {@code readOnly} one its database refuses a change; {@code hold} is its
         *  own from now on, let go where it does not open. */
        static Link on(AdbcDatabases.Hold hold, boolean readOnly, AdbcRoute route) {
            boolean connected = false;
            try {
                Link link = new Link(hold.connect(readOnly), hold, route);
                connected = true;
                return link;
            } finally {
                if (!connected) {
                    hold.close();
                }
            }
        }

        /** A session that owns it. */
        Sessions.Session session() {
            return owned(connection, hold::close, route, null);
        }

        /** Set up as the pool opens it, outside any transaction, by {@code opening}, its target's session statements. */
        void setUp(List<PlannedSql> opening) {
            AdbcStatements.setUp(connection, route, opening);
            try {
                route.ask(connection);
            } catch (AdbcException e) {
                if (e.notOffered()) {
                    // refused as it is opened: asked of an idle one later, the refusal would read as a dead connection
                    throw new com.legend.error.NotImplementedException("a pool of connections to " + route.connector().type()
                            + ": its ADBC driver does not answer what a pooled one is asked to say it is alive ("
                            + e.getMessage() + ")");
                }
                throw connectionError(e);
            }
        }

        /** Whether its database answers what its driver sends it ({@link AdbcRoute#ask}); a failure answers no. How long
         *  it waits on a network gone quiet is the driver's own ({@link AdbcConnector#options}). */
        private boolean alive() {
            try {
                route.ask(connection);
                return true;
            } catch (AdbcException | IllegalStateException e) {
                return false;
            }
        }

        /** An open transaction rolled back, and each statement its own again; nothing else is sent. */
        private void endTransaction() throws AdbcException {
            if (!connection.autoCommit()) {
                connection.rollback();
                connection.setAutoCommit(true);
            }
        }

        void close() throws AdbcException {
            try {
                connection.close();
            } finally {
                hold.close();
            }
        }
    }

    /** Server databases' connections through ADBC, as the pool keeps them. */
    static final ConnectionPool.Kind<Link> CONNECTIONS = new ConnectionPool.Kind<>(
            "connection of the database this request reads", ConnectionPool.Shape.CONNECTIONS, Link::alive, Link::close);

    /** A session on a connection from the pool of the server database {@code url} reaches ({@link Sessions#pooled}'s
     *  rules): one the pool opens is set up by {@code opening}, which holds for its life. */
    static Sessions.Session pooled(String url, AdbcConnector connector, List<PlannedSql> opening) {
        List<String> texts = opening.stream().map(PlannedSql::text).toList();
        List<String> rest = new ArrayList<>(List.of(connector.type().name(), connector.identity()));
        rest.addAll(texts);
        ConnectionPool.Lent<Link> borrowed = ConnectionPool.inUse().<Link, RuntimeException>borrow(CONNECTIONS,
                ConnectionPool.Key.of(url, rest), () -> openedForPool(url, connector, opening),
                com.legend.base.RunScope.waitControl());
        Link link = borrowed.held();
        Sessions.Session session = new Native(link.connection(), link.route(), null, state -> {
            boolean ended = false;
            try {
                link.endTransaction();
                ended = true;
            } catch (AdbcException e) {
                // not as it was lent: never lent again
            } finally {
                borrowed.giveBack(ended && !state.sentProgramsOwnSql());
            }
        });
        session.state().connectionOpenedWith(texts);
        return session;
    }

    private static Link openedForPool(String url, AdbcConnector connector, List<PlannedSql> opening) {
        Link made = connector.connect(url);
        boolean setUp = false;
        try {
            made.setUp(opening);
            setUp = true;
            return made;
        } finally {
            if (!setUp) {
                try {
                    made.close();
                } catch (AdbcException e) {
                    // the setup's failure is the one thrown
                }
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

    /** What closing a session does, its {@code state} as its request left it. */
    @FunctionalInterface
    private interface Ending {
        void of(SessionState state) throws AdbcException;
    }

    /** A session through ADBC. It has no JDBC connection ({@link Sessions.Library}): every act on it is its
     *  statements' or its own. */
    private static final class Native extends Sessions.Library {
        private final AdbcConnection c;
        private final AdbcRoute route;
        private final Sessions.@Nullable FileFolder folder;
        private final Ending ending;
        private final SessionState state = new SessionState();

        Native(AdbcConnection c, AdbcRoute route, Sessions.@Nullable FileFolder folder, Ending ending) {
            this.c = c;
            this.route = route;
            this.folder = folder;
            this.ending = ending;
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
            try {
                ending.of(state);
            } catch (AdbcException | IllegalStateException e) {
                throw new com.legend.error.DataError(product() + "'s connection did not close: " + e.getMessage(), e);
            }
        }
    }
}
