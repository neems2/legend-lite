// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcException;
import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;

import java.io.IOException;
import java.util.List;

/**
 * THE TEST SIDE OF A SESSION READ THROUGH ADBC, whatever its database (DuckDB's since the serving path's phase 6,
 * 2026-12-15; every such database's since 2026-12-21). It has no JDBC connection beneath it, so what the tests' backend
 * does on one -- record the statements a run sends, count the rows it fetches, hold a case's own transaction -- is done
 * here on the session itself: a watched session is a session of its own over the same connection, whose statements tell
 * a {@link Watch} what they are sent and what they hand on; a case's transaction is the binding's. In exec's package
 * because a session's statements are exec's own ({@code Sessions.Session.statementsWith}); the tests reach it through
 * {@code testbackend.TestSessions}.
 */
public final class AdbcTestSessions {

    private AdbcTestSessions() {
    }

    /** Whether the product reads {@code type}'s server through its ADBC driver ({@link AdbcConnector}): its test
     *  backend's sessions are then opened by {@link #server}. */
    public static boolean readsThroughAdbc(DatabaseType type) {
        return Connectors.of(type) instanceof AdbcConnector;
    }

    /** What a harness lets go after a session's connection: its database, a workspace's catalog or its database on a
     *  server. */
    @FunctionalInterface
    public interface Beneath {
        void close() throws AdbcException;
    }

    /** A session on a connection of its own to the {@code type} server {@code url} reaches, opened as the product's
     *  connector opens one ({@link AdbcConnector#connect}) and never from its pool, which would hand one test what
     *  another left; closing it closes the connection, then {@code beneath} (null: nothing). */
    public static Sessions.Session server(DatabaseType type, String url,
            @com.legend.base.Nullable Beneath beneath) {
        if (!(Connectors.of(type) instanceof AdbcConnector connector)) {
            throw new IllegalStateException("the product reads " + type + " by JDBC");
        }
        return server(connector, url, beneath);
    }

    /** {@link #server(DatabaseType, String, Beneath)} by {@code connector}, a test's own. */
    static Sessions.Session server(AdbcConnector connector, String url, @com.legend.base.Nullable Beneath beneath) {
        AdbcSessions.Link link = connector.connect(url);
        return AdbcSessions.owned(link.connection(), () -> {
            try {
                link.hold().close();
            } finally {
                if (beneath != null) {
                    beneath.close();
                }
            }
        }, connector.route(), null);
    }

    /** What a watched session tells: each statement's text as it is sent (once an execution, in order; a statement
     *  only described is not sent), and the rows each read hands on. */
    public interface Watch {
        void sent(String text);

        void fetched(int rows);
    }

    /** Whether {@code session} (or what it views) is read through ADBC. */
    public static boolean isOne(Sessions.Session session) {
        return beneath(session) != null;
    }

    /** The binding's connection beneath {@code session}: the tests' backend sends its own statements on it (a
     *  workspace's catalog, the session's setup); refused by name for any other session. */
    public static AdbcConnection connectionOf(Sessions.Session session) {
        AdbcConnection c = beneath(session);
        if (c == null) {
            throw new IllegalStateException("not a session read through ADBC");
        }
        return c;
    }

    private static @com.legend.base.Nullable AdbcConnection beneath(Sessions.Session session) {
        Sessions.Session root = Sessions.root(session);
        return root instanceof Watching w ? w.c : AdbcSessions.adbcOf(root);
    }

    /** A session of its own (its own state) over {@code session}'s connection, whose statements tell
     *  {@code watch}; closing it closes the connection where {@code owning}, else nothing. */
    public static Sessions.Session watching(Sessions.Session session, Watch watch, boolean owning) {
        Sessions.Session root = Sessions.root(session);
        if (!(root instanceof Sessions.Library library) || beneath(root) == null) {
            throw new IllegalStateException("not a session read through ADBC");
        }
        return new Watching(library, java.util.Objects.requireNonNull(beneath(root)), watch, owning);
    }

    /** A case's own transaction begins on {@code session}: every statement after it is in one transaction until
     *  {@link #rollback}. */
    public static void begin(Sessions.Session session) {
        try {
            connectionOf(session).setAutoCommit(false);
        } catch (AdbcException e) {
            throw new IllegalStateException("the case's transaction could not begin", e);
        }
    }

    /** The case's transaction rolled back and ended: the session commits each statement again. */
    public static void rollback(Sessions.Session session) {
        try {
            AdbcConnection c = connectionOf(session);
            c.rollback();
            c.setAutoCommit(true);
        } catch (AdbcException e) {
            throw new IllegalStateException("the case's transaction could not be rolled back", e);
        }
    }

    /** The case's transaction committed and ended: the session commits each statement again. */
    public static void commit(Sessions.Session session) {
        try {
            AdbcConnection c = connectionOf(session);
            c.commit();
            c.setAutoCommit(true);
        } catch (AdbcException e) {
            throw new IllegalStateException("the case's transaction could not be committed", e);
        }
    }

    /** Whether a transaction is held open on {@code session} (a case's, or one a run left behind). */
    public static boolean transactionOpen(Sessions.Session session) {
        return !connectionOf(session).autoCommit();
    }

    /** A session over a connection another session owns, its statements watched. */
    private static final class Watching extends Sessions.Library {
        private final Sessions.Library inner;
        private final AdbcConnection c;
        private final Watch watch;
        private final boolean owning;
        private final SessionState state = new SessionState();

        Watching(Sessions.Library inner, AdbcConnection c, Watch watch, boolean owning) {
            this.inner = inner;
            this.c = c;
            this.watch = watch;
            this.owning = owning;
        }

        @Override
        Sessions.@com.legend.base.Nullable FileFolder fileFolder() {
            return inner.fileFolder();
        }

        @Override
        public SessionState state() {
            return state;
        }

        @Override
        Statements statementsWith(SessionState state) {
            return new Watched(inner.statementsWith(state), watch);
        }

        @Override
        boolean closedNow() {
            return inner.closedNow();
        }

        @Override
        String product() {
            return inner.product();
        }

        @Override
        void turn(boolean begin) {
            inner.turn(begin);
        }

        @Override
        public void close() {
            if (owning) {
                inner.close();
            }
        }
    }

    /** A session's statements, each call the inner statements', the watch told first what is sent. */
    private record Watched(Statements inner, Watch watch) implements Statements {
        @Override
        public void check(ExecutionPlan.Target target) {
            inner.check(target);
        }

        @Override
        public boolean execute(PlannedSql statement) {
            watch.sent(statement.text());
            return inner.execute(statement);
        }

        @Override
        public void query(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values,
                Rows rows) throws IOException {
            watch.sent(statement.text());
            inner.query(statement, slots, values, row -> {
                watch.fetched(1);
                rows.row(row);
            });
        }

        @Override
        public long update(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values)
                throws IOException {
            watch.sent(statement.text());
            return inner.update(statement, slots, values);
        }

        @Override
        public <T> T inTransaction(java.util.function.Supplier<T> work) {
            return inner.inTransaction(work);
        }

        @Override
        public boolean clashed(com.legend.error.DataError failure) {
            return inner.clashed(failure);
        }

        @Override
        public boolean ownsTransaction() {
            return inner.ownsTransaction();
        }

        @Override
        public List<Reported> columns(PlannedSql statement) {
            watch.sent(statement.text());
            return inner.columns(statement);
        }

        @Override
        public List<Reported> describe(PlannedSql statement) {
            return inner.describe(statement);
        }

        @Override
        public void readsFile(PlannedSql statement, String path) {
            watch.sent(statement.text());
            inner.readsFile(statement, path);
        }

        @Override
        public void batches(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values,
                List<ExecutionPlan.Column> columns, int capacity, Batches batches) throws IOException {
            watch.sent(statement.text());
            inner.batches(statement, slots, values, columns, capacity, batch -> {
                watch.fetched(batch.size());
                batches.batch(batch);
            });
        }

        @Override
        public void reportedBatches(PlannedSql statement, List<ExecutionPlan.Slot> slots,
                List<PlanParameters.Checked> values, ReportedColumns columns, int capacity, Batches batches)
                throws IOException {
            watch.sent(statement.text());
            inner.reportedBatches(statement, slots, values, columns, capacity, batch -> {
                watch.fetched(batch.size());
                batches.batch(batch);
            });
        }

        @Override
        public void inSnapshot(ExecutionPlan.Keyed.Snapshot snapshot, Work work) throws IOException {
            inner.inSnapshot(snapshot, work);
        }

        @Override
        public StatementOrigin mark() {
            return inner.mark();
        }
    }
}
