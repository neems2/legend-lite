// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import com.legend.base.Nullable;
import java.lang.invoke.MethodHandle;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * An ADBC statement ({@code AdbcStatement}): its text set, its parameters bound, then run and its answer read by the
 * thread that made it. {@link #cancel} alone may come from any other thread, at any time until {@link #close}.
 */
public final class AdbcStatement implements AutoCloseable {

    private final AdbcDriver driver;
    /** The connection it is sent on. */
    private final AdbcConnection on;
    /** The statement's own memory, its reading thread's: its handle, its stream, and the parameters it was bound. */
    private final Arena arena = Arena.ofConfined();
    private final MemorySegment handle = arena.allocate(Adbc.HANDLE_BYTES, 8);
    /** The handle by its address alone, which a cancelling thread may pass on where it may not read it. */
    private final MemorySegment address = MemorySegment.ofAddress(handle.address());
    private final Object ending = new Object();
    private boolean closed;
    private volatile boolean cancelled;
    /** Whether everything it ran was read to its end, none of it failed ({@link AdbcConnection#ended}). */
    private boolean whole = true;
    /** Whether it is its connection's own ({@link #control}). */
    private boolean control;

    private AdbcStatement(AdbcDriver driver, AdbcConnection on) {
        this.driver = driver;
        this.on = on;
    }

    static AdbcStatement open(AdbcDriver driver, AdbcConnection on, MemorySegment connection) throws AdbcException {
        AdbcStatement st = new AdbcStatement(driver, on);
        boolean opened = false;
        try {
            MemorySegment handle = st.handle;
            Adbc.check("StatementNew", e -> (int) driver.statementNew.invokeExact(connection, handle, e));
            opened = true;
            return st;
        } finally {
            if (!opened) {
                st.arena.close();
            }
        }
    }

    /** An option of the statement's own, under the driver's name for it. */
    public void option(String key, String value) throws AdbcException {
        MemorySegment k = Adbc.cString(arena, "an option's name", key);
        MemorySegment v = Adbc.cString(arena, "the option " + key, value);
        Adbc.check("StatementSetOption", e -> (int) driver.statementSetOption.invokeExact(handle, k, v, e));
    }

    /** Its text, exactly as given. A driver may read it here (DuckDB's prepares it, and runs a script's statements
     *  before the last). */
    public void sql(String text) throws AdbcException {
        begin();
        text(text);
        whole = true;
    }

    private void text(String text) throws AdbcException {
        MemorySegment sql = Adbc.cString(arena, "a statement's text", text);
        Adbc.check("StatementSetSqlQuery", this::cancelled, e -> (int) driver.statementSetSqlQuery.invokeExact(handle, sql, e));
    }

    /** Before a call that may run something of it: not whole until that is over. */
    private void begin() throws AdbcException {
        on.free();
        on.begin();
        whole = false;
    }

    /** {@code sql} run for its connection's own transaction, which it begins or ends. */
    void control(String sql) throws AdbcException {
        control = true;
        text(sql);
        run(MemorySegment.NULL, MemorySegment.NULL);
    }

    private void run(MemorySegment stream, MemorySegment rows) throws AdbcException {
        Adbc.check("StatementExecuteQuery", this::cancelled,
                e -> (int) driver.statementExecuteQuery.invokeExact(handle, stream, rows, e));
    }

    /** Its text prepared: what a driver asks for before parameters are bound or its columns described. */
    public void prepare() throws AdbcException {
        Adbc.check("StatementPrepare", this::cancelled, e -> (int) driver.statementPrepare.invokeExact(handle, e));
    }

    /** The parameters its text takes, as the database types them. */
    public List<ArrowField> parameters() throws AdbcException {
        return schema("StatementGetParameterSchema",
                (schema, e) -> (int) driver.statementGetParameterSchema.invokeExact(handle, schema, e));
    }

    /** One value a parameter, in order, as one Arrow row ({@link ArrowValue}). */
    public void bind(List<ArrowValue> values) throws AdbcException {
        ArrowRow row = ArrowRow.of(arena, values);
        MemorySegment array = row.array();
        MemorySegment schema = row.schema();
        Adbc.check("StatementBind", e -> (int) driver.statementBind.invokeExact(handle, array, schema, e));
    }

    /** Run, its rows a stream the driver fills as it is read; the caller's to close before this statement. */
    public AdbcResult query() throws AdbcException {
        return query(false);
    }

    /** {@link #query()}, its driver asked for the count it gives with the answer where {@code counted}
     *  ({@link AdbcResult#whole}). */
    public AdbcResult query(boolean counted) throws AdbcException {
        begin();
        MemorySegment stream = arena.allocate(Adbc.STREAM_BYTES, 8);
        MemorySegment rows = arena.allocate(JAVA_LONG);
        rows.set(JAVA_LONG, 0, -1);
        MemorySegment asked = counted ? rows : MemorySegment.NULL;
        run(stream, asked);
        AdbcResult answer = new AdbcResult(arena, stream, this, rows.get(JAVA_LONG, 0));
        if (answer.fields().isEmpty()) {
            whole = true;
        } else {
            on.answering(answer);
        }
        return answer;
    }

    /** Run for the change it makes, its rows not asked for: the count of rows the database says it changed, or -1
     *  where it says none (ADBC's "unknown": DuckDB's driver says it for a change of no row too). */
    public long update() throws AdbcException {
        begin();
        MemorySegment rows = arena.allocate(JAVA_LONG);
        run(MemorySegment.NULL, rows);
        whole = true;
        return rows.get(JAVA_LONG, 0);
    }

    /** The columns it would answer, asked of the database without running it ({@code StatementExecuteSchema}). */
    public List<ArrowField> describe() throws AdbcException {
        begin();
        List<ArrowField> columns = schema("StatementExecuteSchema",
                (schema, e) -> (int) driver.statementExecuteSchema.invokeExact(handle, schema, e));
        whole = true;
        return columns;
    }

    /** A call that writes a schema. */
    private interface Describe {
        int of(MemorySegment schema, MemorySegment error) throws Throwable;
    }

    private List<ArrowField> schema(String what, Describe call) throws AdbcException {
        MemorySegment schema = arena.allocate(Adbc.SCHEMA_BYTES, 8);
        Adbc.check(what, this::cancelled, e -> call.of(schema, e));
        try {
            return ArrowField.of(schema).children();
        } finally {
            Adbc.release(schema, Adbc.SCHEMA_RELEASE);
        }
    }

    /** What it runs stopped, from any thread: the running call, or the stream's next read, then fails as cancelled.
     *  Nothing once the statement is closed. */
    public void cancel() throws AdbcException {
        synchronized (ending) {
            if (closed) {
                return;
            }
            cancelled = true;
            Adbc.check("StatementCancel", e -> (int) driver.statementCancel.invokeExact(address, e));
        }
    }

    boolean cancelled() {
        return cancelled;
    }

    /** {@code answer} of it is closed, read to its end or not. */
    void answered(AdbcResult answer, boolean toItsEnd) {
        on.answered(answer);
        whole = toItsEnd;
    }

    /** Its driver's way to say why a stream of its failed, where it has one. */
    @Nullable MethodHandle reason() {
        return driver.errorFromArrayStream;
    }

    /** Released ({@code StatementRelease}), once: a cancel under way ends first, and none comes after. */
    @Override
    public void close() throws AdbcException {
        synchronized (ending) {
            if (closed) {
                return;
            }
            closed = true;
        }
        try {
            Adbc.check("StatementRelease", e -> (int) driver.statementRelease.invokeExact(handle, e));
        } finally {
            arena.close();
        }
        if (!control) {
            on.ended(whole);
        }
    }
}
