// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcResult;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowChunk;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowValue;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * THE STATEMENTS OF A SESSION READ THROUGH ADBC, for any database (2026-12-20): {@link JdbcStatements}' acts, rule for
 * rule, over an ADBC connection ({@code //adbc}) -- each slot bound as the slot says, as an Arrow value, and the rows read
 * into the batch by the plan's columns ({@link ArrowDecode}) -- with two differences the route makes: a query's rows are
 * STREAMED, a chunk at a time as the driver hands them, so an answer is held no larger than the driver's chunk, and a
 * failure the database meets after the first chunk ends the read with it; and a stop cancels the statement. What one
 * database adds is its {@link AdbcRoute}: no class here names one.
 */
final class AdbcStatements implements Statements {

    private final AdbcConnection c;
    private final AdbcRoute route;
    /** The session's state (its memo of the session statements run, cleared by a rollback: D66), the owning
     *  session's. */
    private final SessionState state;
    /** The driver's facts the typed rows are read by, known once {@link #check} has checked the target; null before. */
    private DatabaseConnector.@com.legend.base.Nullable Decoding driver;
    /** The connector of the target's database, known once {@link #check} has checked it; null before. */
    private @com.legend.base.Nullable DatabaseConnector declared;

    AdbcStatements(AdbcConnection c, AdbcRoute route, SessionState state) {
        this.c = c;
        this.route = route;
        this.state = state;
    }

    /** A pooled connection's setup, as it is opened ({@code JdbcStatements.setUp}'s rule): exactly its target's session
     *  statements, each its own, in the run on this thread, or in a run of their own where none runs. */
    static void setUp(AdbcConnection c, AdbcRoute route, List<PlannedSql> opening) {
        if (com.legend.base.RunScope.running()) {
            setUpNow(c, route, opening);
        } else {
            try (var run = com.legend.base.RunScope.enter()) {
                setUpNow(c, route, opening);
            }
        }
    }

    private static void setUpNow(AdbcConnection c, AdbcRoute route, List<PlannedSql> opening) {
        AdbcStatements statements = new AdbcStatements(c, route, new SessionState());
        for (PlannedSql statement : opening) {
            StatementOrigin.sent(StatementOrigin.SESSION, statement.text());
            statements.execute(statement);
        }
    }

    /** One act of this session's: a run's (THE WALL's rule 3), on a session that holds no raise its reset failed to
     *  clear ({@link SessionState#refuseIfRaiseHeld}). */
    private void act() {
        com.legend.base.RunScope.statement("a statement");
        state.refuseIfRaiseHeld();
    }

    /** A failed statement's error, a token it raised read through {@code sites}, the turn rolled back first where
     *  one is open. */
    private com.legend.error.DataError failed(AdbcException e, List<ExecutionPlan.Site> sites) {
        return turned(RaisedErrors.dataError(e, route.message(e), sites));
    }

    /** A failure of a transaction's bracket, in the database's own words: no statement's, so no turn is rolled back. */
    private com.legend.error.DataError told(AdbcException e) {
        return RaisedErrors.dataError(e, route.message(e), List.of());
    }

    private com.legend.error.DataError failed(AdbcException e) {
        return failed(e, List.of());
    }

    /** {@code failure}, the turn rolled back first where the database aborts a transaction on a failed
     *  statement and refuses every statement after it until a rollback ({@code JdbcStatements.turned}'s rule). */
    private com.legend.error.DataError turned(com.legend.error.DataError failure) {
        if (state.inTurn()) {
            if (declared == null) {
                throw new IllegalStateException("a statement failed inside a run's turn on a session no plan target"
                        + " checked: which database aborts its transaction is the target's to say");
            }
            if (declared.abortsTransactionOnError()) {
                state.rolledBack();
                try {
                    c.rollback();
                } catch (AdbcException rollback) {
                    failure.addSuppressed(rollback);
                }
            }
        }
        return failure;
    }

    /** {@code failure}, a statement binding a {@code data:} payload, told under the payload's label
     *  ({@code JdbcStatements.naming}'s rule). */
    private static com.legend.error.DataError naming(AdbcException e, com.legend.error.DataError failure,
            List<ExecutionPlan.Slot> slots) {
        if (failure.getCause() instanceof RaisedErrors.Raised) {
            return failure;
        }
        for (ExecutionPlan.Slot slot : slots) {
            if (slot.binding() instanceof ExecutionPlan.Binding.Payload payload) {
                Throwable cause = failure.getCause() != null ? failure.getCause() : e;
                String message = com.legend.error.ErrorKind.PAYLOAD_REFUSED.sentence(List.of(
                        payload.digest().substring(0, 16), Integer.toString(payload.characters()),
                        String.valueOf(failure.getMessage())));
                com.legend.error.DataError named = failure.kind() != null && failure.kind().isDatabases()
                        ? com.legend.error.DataError.database(failure.kind(), failure.sqlState(),
                                java.util.Objects.requireNonNull(failure.databaseMessage()), message, cause)
                        : new com.legend.error.DataError(message, cause);
                for (Throwable suppressed : failure.getSuppressed()) {
                    named.addSuppressed(suppressed);
                }
                return named;
            }
        }
        return failure;
    }

    @Override
    public void check(ExecutionPlan.Target target) {
        act();   // THE WALL's rule 3, per act
        Sessions.checkProduct(route.connector().jdbcProduct(), target.database().type());
        declared = Connectors.of(target.database().type());
        driver = declared.decoding();
        if (target.raiseReadBack() != null) {
            throw new com.legend.error.NotImplementedException("a target on " + target.database().type() + " declares an"
                    + " error read-back, which its route through ADBC does not read");
        }
        ExecutionPlan.DatabaseSettings settings = target.settings();
        if (declared.takesSettings() != (settings != null)) {
            throw new com.legend.error.NotImplementedException("a plan's target on " + target.database().type()
                    + (settings == null ? " declares the settings its database must have, and this one declares none"
                            : " declares no settings, and this one declares " + settings.required())
                    + ": never run on other semantics");
        }
        if (settings != null && !settings.theDatabasesOwn() && !state.holdsSettings(settings)) {
            throw new com.legend.error.NotImplementedException("a target on " + target.database().type() + " declares"
                    + " settings to read back, which its route through ADBC does not read");
        }
    }

    @Override
    public boolean execute(PlannedSql statement) {
        act();
        try {
            Ended ended = send(statement, List.of(), AdbcStatements::readToItsEnd);
            return route.answeredRows(ended.fields(), ended.rows());
        } catch (AdbcException e) {
            throw failed(e, statement.sites());
        }
    }

    /** What a statement read to its end answered: its columns, and how many rows of them. */
    private record Ended(List<ArrowField> fields, long rows) {
    }

    /** A statement run and read to its end, its rows dropped (a database runs no further than it is read, and a failure
     *  may come there). */
    private static Ended readToItsEnd(AdbcStatement st) throws AdbcException {
        try (AdbcResult answer = st.query()) {
            com.legend.base.RunControl control = com.legend.base.RunScope.control();
            long rows = 0;
            for (ArrowChunk next; (next = answer.next()) != null; ) {
                rows += next.size();
                next.close();
                control.check();
            }
            return new Ended(answer.fields(), rows);
        }
    }

    @Override
    public long update(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values)
            throws IOException {
        act();
        try {
            return send(statement, bound(slots, values), route::change);
        } catch (AdbcException e) {
            throw naming(e, failed(e, statement.sites()), slots);
        }
    }

    @Override
    public List<Reported> columns(PlannedSql statement) {
        act();
        try {
            return send(statement, List.of(), st -> {
                try (AdbcResult answer = rowsOf(st)) {
                    return answer.fields().stream().map(route::reported).toList();
                }
            });
        } catch (AdbcException e) {
            throw failed(e, statement.sites());
        }
    }

    @Override
    public List<Reported> describe(PlannedSql statement) {
        act();
        try {
            return send(statement, List.of(), st -> st.describe().stream().map(route::reported).toList());
        } catch (AdbcException e) {
            throw failed(e, statement.sites());
        }
    }

    @Override
    public void readsFile(PlannedSql statement, String path) {
        act();
        try {
            com.legend.diagnostics.Census.inc(com.legend.diagnostics.Census.Key.SQL_ROUND_TRIPS);
            // its one parameter is the file's path, where it takes one: its database is asked, and marks it as a plan does
            send(statement, 0, st -> {
                if (st.parameters().size() == 1) {
                    st.bind(List.of(route.bound(text(path))));
                }
            }, AdbcStatements::readToItsEnd);
        } catch (AdbcException e) {
            throw failed(e, statement.sites());
        }
    }

    @Override
    public <T> T inTransaction(java.util.function.Supplier<T> work) {
        com.legend.base.RunScope.opening("a transaction bracket");   // the owner's act: refused while planning
        return bracketed(work);
    }

    /** {@code work} in one transaction of {@code c} ({@code Sessions.inTransaction}'s rule): auto-commit off, the
     *  work's statements committed together, rolled back on any failure, auto-commit restored either way; a
     *  transaction the caller holds (auto-commit off) joined, neither committed nor rolled back here. */
    private <T> T bracketed(java.util.function.Supplier<T> work) {
        if (!c.autoCommit()) {
            return work.get();
        }
        try {
            c.setAutoCommit(false);
        } catch (AdbcException e) {
            throw told(e);
        }
        T out;
        state.ownTransactionBegan();
        try {
            out = work.get();
            c.commit();
        } catch (RuntimeException | Error failure) {
            unwind(c, state, failure);
            throw failure;
        } catch (AdbcException e) {
            com.legend.error.DataError failure = told(e);
            unwind(c, state, failure);
            throw failure;
        } finally {
            state.ownTransactionEnded();
        }
        try {
            c.setAutoCommit(true);
        } catch (AdbcException e) {
            throw told(e);
        }
        return out;
    }

    /** The transaction rolled back and auto-commit restored after {@code failure}, a failure of either suppressed
     *  into it. */
    private static void unwind(AdbcConnection c, SessionState state, Throwable failure) {
        state.rolledBack();
        try {
            c.rollback();
        } catch (AdbcException e) {
            failure.addSuppressed(e);
        }
        try {
            c.setAutoCommit(true);
        } catch (AdbcException e) {
            failure.addSuppressed(e);
        }
    }

    @Override
    public boolean ownsTransaction() {
        com.legend.base.RunScope.opening("a transaction bracket");   // the owner's act: refused while planning
        return c.autoCommit();
    }

    @Override
    public void query(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values,
            Rows rows) throws IOException {
        act();
        try {
            send(statement, bound(slots, values), st -> {
                try (AdbcResult answer = rowsOf(st)) {
                    com.legend.base.RunControl control = com.legend.base.RunScope.control();
                    for (ArrowChunk next; (next = answer.next()) != null; ) {
                        try (ArrowChunk chunk = next) {
                            ArrowDecode.Node first = new ArrowDecode.Node(chunk.column(0), route);
                            for (int row = 0; row < chunk.size(); row++) {
                                control.check();   // a stopped run reads no further row (the serving path's step 3)
                                rows.row(ArrowDecode.text(first, row));
                            }
                        }
                    }
                    whole(answer);
                }
                return Boolean.TRUE;
            });
        } catch (AdbcException e) {
            throw naming(e, failed(e, statement.sites()), slots);
        }
    }

    /** {@inheritDoc} Each chunk's rows read into a batch by the plan's columns ({@link ArrowDecode.Reader}: a
     *  column's vector copied whole into its buffer), the i-th column from the i-th result column; a statement
     *  answering another number of columns than the plan declares is refused by name before a row is read. */
    @Override
    public void batches(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values,
            List<ExecutionPlan.Column> columns, int capacity, Batches batches) throws IOException {
        typed(statement, slots, values, capacity, batches, answered -> {
            int declaredColumns = com.legend.result.RowDecode.physicalColumns(columns);
            if (answered.size() != declaredColumns) {
                throw new IllegalStateException("the statement answers " + answered.size() + " columns, and the"
                        + " plan declares " + declaredColumns + " " + columns.stream()
                                .map(ExecutionPlan.Column::name).toList()
                        + ": a typed-rows statement answers the plan's columns in their order"
                        + (declaredColumns == columns.size() ? "" : " (a tagged column's slots beside it)"));
            }
            // a column whose kind is the wire's (a raw grid's, read by name) is read as its result reports it
            List<ExecutionPlan.Column> read = columns;
            if (columns.stream().anyMatch(col -> col.slot() == null
                    && com.legend.result.RowDecode.ANY.equals(col.type()))) {
                read = new ArrayList<>(columns.size());
                int at = 0;   // the physical column (a tagged column answers its slots beside it)
                for (ExecutionPlan.Column col : columns) {
                    read.add(WireTypes.decodedAs(col, route.reported(answered.get(at))));
                    at += com.legend.result.RowDecode.physicalColumns(List.of(col));
                }
            }
            return new Read(columns, read);
        });
    }

    /** {@inheritDoc} Each reported column named by the wire table ({@link WireTypes#column}). */
    @Override
    public void reportedBatches(PlannedSql statement, List<ExecutionPlan.Slot> slots,
            List<PlanParameters.Checked> values, ReportedColumns columns, int capacity, Batches batches)
            throws IOException {
        typed(statement, slots, values, capacity, batches, answered -> {
            List<ExecutionPlan.Column> reported = new ArrayList<>();
            for (ArrowField column : answered) {
                reported.add(WireTypes.column(route.reported(column)));
            }
            columns.columns(reported);
            return new Read(reported, reported);
        });
    }

    /** The columns a typed read's batches hold, and the columns each cell is decoded by. */
    private record Read(List<ExecutionPlan.Column> held, List<ExecutionPlan.Column> decodedBy) { }

    /** A typed read's columns, decided from the columns the statement answers, once it has. */
    @FunctionalInterface
    private interface Columns {
        Read of(List<ArrowField> answered) throws IOException;
    }

    /** The one typed read ({@code JdbcStatements.typed}'s rule): the statement sent, its columns decided by
     *  {@code columns}, then every chunk the driver hands read into batches of up to {@code capacity} rows, each handed
     *  on before the next chunk is asked for; an answer of no rows is one batch of none, which says how its columns
     *  are held (a timestamp column's unit: ruling D20). */
    private void typed(PlannedSql statement, List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values,
            int capacity, Batches batches, Columns columns) throws IOException {
        act();
        DatabaseConnector.Decoding driver = checked();
        if (capacity < 1) {
            throw new IllegalArgumentException("a batch holds at least one row: capacity " + capacity);
        }
        try {
            send(statement, bound(slots, values), st -> {
                try (AdbcResult answer = rowsOf(st)) {
                    List<ArrowField> answered = answer.fields();
                    Read read = columns.of(answered);
                    ArrowDecode.Reader reader = new ArrowDecode.Reader(read.held(), read.decodedBy(), answered, driver,
                            route);
                    com.legend.base.RunControl control = com.legend.base.RunScope.control();
                    long handed = 0;
                    for (ArrowChunk next; (next = answer.next()) != null; ) {
                        try (ArrowChunk chunk = next) {
                            handed += reader.batches(chunk, capacity, batches, control);
                        }
                    }
                    whole(answer);
                    if (handed == 0) {
                        batches.batch(reader.empty());
                    }
                }
                return Boolean.TRUE;
            });
        } catch (AdbcException e) {
            throw naming(e, failed(e, statement.sites()), slots);
        }
    }

    /** The decode facts of the target {@link #check} checked; refused by name before one is. */
    private DatabaseConnector.Decoding checked() {
        DatabaseConnector.Decoding d = driver;
        if (d == null || declared == null) {
            throw new IllegalStateException("typed rows read on a session no plan target was checked against:"
                    + " how its driver answers is its database's fact");
        }
        return d;
    }

    /** {@inheritDoc} Auto-commit off for the work, at the snapshot's isolation (the database's own kept for
     *  {@code TRANSACTION}, nothing said of it), committed after it, rolled back if it fails, auto-commit set back. ADBC
     *  reads no isolation back, so one set is set back to the driver's default, and a pooled connection it was set on is
     *  closed, not lent again: its server's default may be another ({@link SessionState#isolationWasSet}). A driver that
     *  sets none is refused by name. A transaction a caller holds is joined as it is, and is the snapshot then. */
    @Override
    public void inSnapshot(ExecutionPlan.Keyed.Snapshot snapshot, Work work) throws IOException {
        act();
        if (snapshot == ExecutionPlan.Keyed.Snapshot.NONE || !ownsTransaction()) {
            work.run();
            return;
        }
        AdbcConnection.@com.legend.base.Nullable Isolation level = switch (snapshot) {
            case REPEATABLE_READ -> AdbcConnection.Isolation.REPEATABLE_READ;
            case SERIALIZABLE -> AdbcConnection.Isolation.SERIALIZABLE;
            case TRANSACTION, NONE -> null;
        };
        try {
            c.setAutoCommit(false);
        } catch (AdbcException e) {
            throw failed(e);
        }
        if (level != null) {
            isolate(level);
        }
        boolean isolated = level != null;
        state.ownTransactionBegan();
        try {
            try {
                work.run();
                c.commit();
            } catch (IOException | RuntimeException | Error e) {
                try {
                    restore(isolated, true);
                } catch (AdbcException restore) {
                    e.addSuppressed(restore);
                }
                throw e;
            } catch (AdbcException e) {
                RuntimeException failure = failed(e);
                try {
                    restore(isolated, true);
                } catch (AdbcException restore) {
                    failure.addSuppressed(restore);
                }
                throw failure;
            }
            try {
                restore(isolated, false);
            } catch (AdbcException e) {
                throw failed(e);
            }
        } finally {
            state.ownTransactionEnded();
        }
    }

    /** The transaction about to begin, at {@code level}; each statement its own again where the driver sets none. */
    private void isolate(AdbcConnection.Isolation level) {
        state.setsIsolation();
        try {
            c.isolation(level);
        } catch (AdbcException e) {
            RuntimeException failure = e.notOffered()
                    ? new com.legend.error.NotImplementedException("a snapshot at " + level + " on "
                            + route.connector().type() + ": its ADBC driver sets no isolation level (" + route.message(e)
                            + ")")
                    : failed(e);
            try {
                restore(false, true);
            } catch (AdbcException restore) {
                failure.addSuppressed(restore);
            }
            throw failure;
        }
    }

    /** The connection set back after a snapshot: rolled back first when the work failed, its isolation its driver's
     *  default where the snapshot set one ({@code isolated}), auto-commit on again. */
    private void restore(boolean isolated, boolean rollback) throws AdbcException {
        if (rollback) {
            state.rolledBack();
            c.rollback();
        }
        if (isolated) {
            c.isolation(AdbcConnection.Isolation.DEFAULT);
        }
        c.setAutoCommit(true);
    }

    /** What an act does with its statement, its text set and its parameters bound. */
    @FunctionalInterface
    private interface Act<T, X extends Exception> {
        T of(AdbcStatement st) throws AdbcException, X;
    }

    /** A statement's parameters bound: binds only, nothing run. */
    @FunctionalInterface
    private interface Bind {
        void bind(AdbcStatement st) throws AdbcException;
    }

    /**
     * THE ONE PLACE A SESSION THROUGH ADBC IS SENT A STATEMENT ({@code JdbcStatements.send}'s rule): the plan's statement as
     * the plan holds it ({@link PlannedSql}), its {@code parameters} marked as its driver takes them
     * ({@link AdbcRoute#marked}) and bound, run and its answer read by {@code act} while it is
     * open. Watched by the run's control while it is: a stop cancels the statement, which only signals the driver, and
     * nothing else; a stopped run sends nothing further, and a stop that came while the statement was prepared and
     * bound is read just before it runs.
     */
    private <T, X extends Exception> T send(PlannedSql statement, int parameters, Bind bind, Act<T, X> act)
            throws AdbcException, X {
        com.legend.base.RunControl control = com.legend.base.RunScope.control();
        try (AdbcStatement st = c.statement(); var watched = control.watch(st::cancel)) {
            for (Map.Entry<String, String> option : route.statementOptions().entrySet()) {
                st.option(option.getKey(), option.getValue());
            }
            st.sql(route.marked(statement.text(), parameters));
            bind.bind(st);
            control.check();   // a stop that came while the statement was prepared and bound: it is not run
            try {
                return act.of(st);
            } catch (AdbcException e) {
                throw route.interruptedItself(e) ? failureBehind(st, bind, e) : e;
            }
        }
    }

    private <T, X extends Exception> T send(PlannedSql statement, List<ArrowValue> values, Act<T, X> act)
            throws AdbcException, X {
        return send(statement, values.size(), st -> {
            if (!values.isEmpty()) {
                st.bind(values);
            }
        }, act);
    }

    /** How often a statement is run again for the failure it met, at most: each may be ended as the first was. */
    private static final int RERUNS = 8;

    /**
     * The failure {@code st} met where its database answered {@code interrupt} in its place
     * ({@link AdbcRoute#interruptedItself}): the same prepared statement bound and run again for it (a script's last,
     * never those before it), its rows dropped, in a transaction of its own that is always rolled back, so one that
     * writes leaves nothing twice. Inside a transaction, which the failure ended, and where every run again answers or is
     * ended as the first was, the statement fails by name without the database's message.
     */
    private AdbcException failureBehind(AdbcStatement st, Bind bind, AdbcException interrupt) {
        AdbcException met = null;
        if (c.autoCommit()) {
            try {
                c.setAutoCommit(false);
                for (int again = 0; met == null && again < RERUNS; again++) {
                    bind.bind(st);
                    try {
                        readToItsEnd(st);
                        break;   // it answers this time: what failed the first run is not known
                    } catch (AdbcException e) {
                        if (route.interruptedItself(e)) {
                            c.rollback();
                        } else {
                            met = e;
                        }
                    }
                }
            } catch (AdbcException bracket) {
                interrupt.addSuppressed(bracket);
            } finally {
                undone(met == null ? interrupt : met);
            }
        }
        if (met != null) {
            return met;
        }
        String unnamed = route.connector().type() + " ended the statement because a part of it failed on another thread,"
                + " and its streamed answer holds no message for that failure, only: " + interrupt.getMessage();
        throw turned(com.legend.error.DataError.database(com.legend.error.ErrorKind.DATABASE_ERROR, null, unnamed,
                unnamed, interrupt));
    }

    /** The transaction of a run again rolled back and auto-commit set on, a failure of either suppressed into
     *  {@code failure}. */
    private void undone(AdbcException failure) {
        if (c.autoCommit()) {
            return;
        }
        try {
            c.rollback();
        } catch (AdbcException e) {
            failure.addSuppressed(e);
        }
        try {
            c.setAutoCommit(true);
        } catch (AdbcException e) {
            failure.addSuppressed(e);
        }
    }

    /** A query's answer; one of no column at all is refused by name, as JDBC's {@code executeQuery} refuses it. That the
     *  statement is a query its plan says: no driver does, and what one answers a change with (DuckDB's, a column named
     *  {@code Count}) is a shape a query may answer too, so it is never read for that here (the DuckDB corpus's
     *  {@code testExecuteInDbToTDS}, {@code select 1 as "Count"}, refused so for a day, 2026-12-20). */
    private AdbcResult rowsOf(AdbcStatement st) throws AdbcException {
        AdbcResult answer = st.query(route.countsItsRows());
        if (answer.fields().isEmpty()) {
            answer.close();
            throw new com.legend.error.DataError("the statement answered no rows, and a query's rows were asked for");
        }
        return answer;
    }

    /** A query's answer read to its end had every row its driver counted, where it counts them. */
    private void whole(AdbcResult answer) throws AdbcException {
        if (route.countsItsRows()) {
            answer.whole();
        }
    }

    /** Every slot's value as Arrow binds it and its driver takes it ({@link AdbcRoute#bound}), in order. */
    private List<ArrowValue> bound(List<ExecutionPlan.Slot> slots, List<PlanParameters.Checked> values) {
        List<ArrowValue> out = new ArrayList<>(slots.size());
        for (int i = 0; i < slots.size(); i++) {
            out.add(route.bound(bound(i + 1, slots.get(i), values.get(i))));
        }
        return out;
    }

    private static ArrowValue text(String text) {
        return new ArrowValue.One(ArrowValue.Type.TEXT, text);
    }

    /** Slot {@code index}'s parameter's checked value, as the slot says ({@code JdbcStatements.bind}'s rules). */
    private static ArrowValue bound(int index, ExecutionPlan.Slot slot, PlanParameters.Checked value) {
        return switch (slot.binding()) {
            case ExecutionPlan.Binding.Array array -> {
                List<Object> items = switch (value) {
                    case PlanParameters.Many many -> many.values();
                    case PlanParameters.None none -> List.of();
                    case PlanParameters.One one -> List.of(one.value());
                };
                Integer kept = array.fraction();
                if (kept != null) {
                    // an element finer than its database keeps is refused, never cut (S181)
                    for (Object item : items) {
                        if (item instanceof LocalDateTime t && t.getNano() % divisor(9 - kept) != 0) {
                            throw new com.legend.error.DataError("the list parameter '" + slot.parameter() + "' holds "
                                    + t + ", which has more fraction digits than its database keeps (" + kept
                                    + "): refused, never cut (S181)");
                        }
                    }
                }
                yield list(slot, array.elementSqlType(), items);
            }
            case ExecutionPlan.Binding.One one -> switch (value) {
                case PlanParameters.One v -> {
                    ExecutionPlan.AsText asText = one.asText();
                    if (asText == null) {
                        yield one(index, slot, v.value());
                    }
                    yield text(switch (v.value()) {
                        case LocalDateTime t -> PlanRunner.dateTimeText(t);
                        case LocalDate d -> d.toString();
                        default -> throw new IllegalStateException("slot " + index + " of '" + slot.parameter()
                                + "' binds a date or a date-time as its text, given a "
                                + v.value().getClass().getSimpleName());
                    });
                }
                case PlanParameters.None none -> {
                    JdbcStatements.nullType(one, slot);   // the plan's null type checked, as every session does
                    yield new ArrowValue.None(one.nullType());
                }
                case PlanParameters.Many many -> throw new IllegalStateException("slot " + index + " binds one"
                        + " value of '" + slot.parameter() + "', given a list");
            };
            case ExecutionPlan.Binding.Key key -> text(textOf(value, () -> "slot " + index + " binds a key's cell given"
                    + " no key's text"));
            case ExecutionPlan.Binding.Payload payload -> text(textOf(value, () -> "slot " + index
                    + " binds the payload " + payload.digest() + " given no text"));
            case ExecutionPlan.Binding.Source src -> text(textOf(value, () -> "slot " + index + " reads the source '"
                    + src.location() + "' given no admitted path"));
        };
    }

    private static String textOf(PlanParameters.Checked value, java.util.function.Supplier<String> refusal) {
        if (value instanceof PlanParameters.One one && one.value() instanceof String text) {
            return text;
        }
        throw new IllegalStateException(refusal.get());
    }

    /** One value, of the kinds a plan's parameter carries ({@link PlanParameters}), as the Arrow type of its kind: an
     *  Integer 64 bits, a Float a double, a Decimal its own digits, a date its days and a date-time its microseconds.
     *  Anything else is refused by name. */
    private static ArrowValue one(int index, ExecutionPlan.Slot slot, Object v) {
        return switch (v) {
            case Long l -> new ArrowValue.One(ArrowValue.Type.INT64, l);
            case Double d -> new ArrowValue.One(ArrowValue.Type.FLOAT64, d);
            case BigDecimal d -> new ArrowValue.One(ArrowValue.Type.DECIMAL, d);
            case Boolean b -> new ArrowValue.One(ArrowValue.Type.BOOLEAN, b);
            case String s -> text(s);
            case LocalDate d -> new ArrowValue.One(ArrowValue.Type.DATE, Math.toIntExact(d.toEpochDay()));
            case LocalDateTime t -> new ArrowValue.One(ArrowValue.Type.TIMESTAMP, micros(t));
            default -> throw new IllegalStateException("slot " + index + " of '" + slot.parameter() + "' is given a "
                    + v.getClass().getSimpleName() + ", which no plan's parameter carries");
        };
    }

    /** A list's elements as one list of the element type the plan names ({@code elementSqlType}, the SQL vocabulary's
     *  scalar). An element type no plan binds a list of is refused by name. */
    private static ArrowValue list(ExecutionPlan.Slot slot, String elementSqlType, List<Object> items) {
        ArrowValue.Type element = switch (elementSqlType) {
            case "BIGINT", "INTEGER", "HUGEINT" -> ArrowValue.Type.INT64;
            case "DOUBLE" -> ArrowValue.Type.FLOAT64;
            case "BOOLEAN" -> ArrowValue.Type.BOOLEAN;
            case "VARCHAR", "JSON" -> ArrowValue.Type.TEXT;
            case "DATE" -> ArrowValue.Type.DATE;
            case "TIMESTAMP" -> ArrowValue.Type.TIMESTAMP;
            default -> throw new IllegalStateException("the list parameter '" + slot.parameter() + "' is a list of "
                    + elementSqlType + ", which a session through ADBC binds no list of");
        };
        List<Object> held = new ArrayList<>(items.size());
        for (Object item : items) {
            held.add(switch (item) {
                case Long l when element == ArrowValue.Type.INT64 -> l;
                case Double d when element == ArrowValue.Type.FLOAT64 -> d;
                case Boolean b when element == ArrowValue.Type.BOOLEAN -> b;
                case String s when element == ArrowValue.Type.TEXT -> s;
                case LocalDate d when element == ArrowValue.Type.DATE -> Math.toIntExact(d.toEpochDay());
                case LocalDateTime t when element == ArrowValue.Type.TIMESTAMP -> micros(t);
                case LocalDate d when element == ArrowValue.Type.TIMESTAMP -> micros(d.atStartOfDay());
                default -> throw new IllegalStateException("the list parameter '" + slot.parameter() + "' of "
                        + elementSqlType + " holds a " + item.getClass().getSimpleName()
                        + ", which is not bound as one");
            });
        }
        return new ArrowValue.Many(element, held);
    }

    /** A date-time's microseconds since 1970-01-01 00:00, a finer digit cut. */
    private static long micros(LocalDateTime t) {
        long seconds = t.toEpochSecond(ZoneOffset.UTC);
        return Math.addExact(Math.multiplyExact(seconds, 1_000_000L), t.getNano() / 1_000L);
    }

    /** Ten to the power {@code digits}. */
    private static int divisor(int digits) {
        int d = 1;
        for (int i = 0; i < digits; i++) {
            d *= 10;
        }
        return d;
    }
}
