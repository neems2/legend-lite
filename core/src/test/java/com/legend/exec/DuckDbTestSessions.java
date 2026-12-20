// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcResult;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowChunk;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;

import java.io.IOException;
import java.util.List;

/**
 * THE TEST SIDE OF A DUCKDB SESSION (the serving path's phase 6, 2026-12-15; through ADBC since 2026-12-20): DuckDB's
 * sessions are ADBC connections ({@link AdbcSessions}), so a test's session on DuckDB has no JDBC
 * connection beneath it, and what the tests' backend did on one -- record the statements a run sends, count the rows
 * it fetches, hold a case's own transaction -- is done here on the session itself: a watched session is a session of
 * its own over the same DuckDB connection whose statements tell a {@link Watch} what they are sent and what they
 * hand on; a case's transaction is the binding's. In exec's package because a session's statements are exec's own
 * ({@code Sessions.Session.statementsWith}); the tests reach it through {@code testbackend.TestSessions}.
 */
public final class DuckDbTestSessions {

    private DuckDbTestSessions() {
    }

    /** A DuckDB database in memory, opened as the connector opens one, with {@code settings}. */
    public static AdbcDatabase memory(java.util.Map<String, String> settings) {
        return DuckDbConnector.database(settings);
    }

    /** A session on {@code connection}, which it closes, and then {@code beneath} (null: nothing); its database reads a
     *  load's file from {@code folder} alone, where one is given. */
    public static Sessions.Session owned(AdbcConnection connection, @com.legend.base.Nullable Beneath beneath,
            Sessions.@com.legend.base.Nullable FileFolder folder) {
        return AdbcSessions.owned(connection, beneath == null ? null : beneath::close, DuckDbRoute.INSTANCE, folder);
    }

    /** What a harness lets go after a session's connection: its database, or a workspace's catalog. */
    @FunctionalInterface
    public interface Beneath {
        void close() throws AdbcException;
    }

    /** A session on the file {@code path}, in no mode asked for (DuckDB's default), on the process's one engine on it;
     *  its holder let go with it. Refused where the file is open in a mode. */
    public static Sessions.Session file(String path) {
        Keeper.Holder holder = DuckDbConnector.Files.open(path, "AUTOMATIC");
        try {
            return owned(java.util.Objects.requireNonNull(AdbcSessions.adbcOf(holder.connect())), holder::close, null);
        } catch (RuntimeException e) {
            holder.close();
            throw e;
        }
    }

    /** {@code sql}, a harness's own statement, run on {@code c}; its rows' texts ({@code CAST(... AS VARCHAR)}'s, or a
     *  text column's) where it answers text. */
    public static List<List<String>> run(AdbcConnection c, String sql) throws AdbcException {
        List<List<String>> rows = new java.util.ArrayList<>();
        try (AdbcStatement st = c.statement()) {
            st.sql(sql);
            try (AdbcResult answer = st.query()) {
                for (ArrowChunk next; (next = answer.next()) != null; ) {
                    try (ArrowChunk chunk = next) {
                        for (int r = 0; r < chunk.size(); r++) {
                            List<String> row = new java.util.ArrayList<>();
                            for (int i = 0; i < answer.fields().size(); i++) {
                                row.add(ArrowDecode.text(new ArrowDecode.Node(chunk.column(i), DuckDbRoute.INSTANCE), r));
                            }
                            rows.add(java.util.Collections.unmodifiableList(row));
                        }
                    }
                }
            }
        }
        return java.util.Collections.unmodifiableList(rows);
    }

    /** What a watched session tells: each statement's text as it is sent (once an execution, in order; a statement
     *  only described is not sent), and the rows each read hands on. */
    public interface Watch {
        void sent(String text);

        void fetched(int rows);
    }

    /** Whether {@code session} (or what it views) is a DuckDB session read through ADBC. */
    public static boolean isOne(Sessions.Session session) {
        return duck(session) != null;
    }

    /** The binding's connection beneath {@code session}: the tests' backend sends its own statements on it (a
     *  workspace's catalog, the session's setup); refused by name for any other session. */
    public static AdbcConnection connectionOf(Sessions.Session session) {
        AdbcConnection c = duck(session);
        if (c == null) {
            throw new IllegalStateException("not a DuckDB session read through ADBC");
        }
        return c;
    }

    private static @com.legend.base.Nullable AdbcConnection duck(Sessions.Session session) {
        Sessions.Session root = Sessions.root(session);
        return root instanceof Watching w ? w.c : AdbcSessions.adbcOf(root);
    }

    /** A session of its own (its own state) over {@code session}'s DuckDB connection, whose statements tell
     *  {@code watch}; closing it closes the connection where {@code owning}, else nothing. */
    public static Sessions.Session watching(Sessions.Session session, Watch watch, boolean owning) {
        Sessions.Session root = Sessions.root(session);
        if (!(root instanceof Sessions.Library library) || duck(root) == null) {
            throw new IllegalStateException("not a DuckDB session read through ADBC");
        }
        return new Watching(library, java.util.Objects.requireNonNull(duck(root)), watch, owning);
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

    /** A session over a DuckDB connection another session owns, its statements watched. */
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
