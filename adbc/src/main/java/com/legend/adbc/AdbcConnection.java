// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import com.legend.base.Nullable;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * An ADBC connection ({@code AdbcConnection}), used by one thread at a time; only a statement's cancel may come from
 * another. It commits each statement itself until {@link #setAutoCommit} says otherwise, and a transaction then spans
 * statements until {@link #commit} or {@link #rollback}, the next beginning at once (ADBC's rule for every driver).
 */
public final class AdbcConnection implements AutoCloseable {

    private static final String AUTOCOMMIT = "adbc.connection.autocommit";
    private static final String CURRENT_SCHEMA = "adbc.connection.db_schema";
    private static final String ISOLATION = "adbc.connection.transaction.isolation_level";

    /** How a transaction is isolated, by ADBC's name for it. */
    public enum Isolation {
        /** The database's or its driver's own: which of the two, ADBC leaves to the driver (PostgreSQL's says
         *  {@code READ COMMITTED}, whatever its server is set to). */
        DEFAULT("adbc.connection.transaction.isolation.default"),
        REPEATABLE_READ("adbc.connection.transaction.isolation.repeatable_read"),
        SERIALIZABLE("adbc.connection.transaction.isolation.serializable");

        private final String named;

        Isolation(String named) {
            this.named = named;
        }
    }

    private final AdbcDriver driver;
    private final Arena arena = Arena.ofShared();
    private final MemorySegment handle = arena.allocate(Adbc.HANDLE_BYTES, 8);
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile boolean autoCommit = true;
    /** The answer still being read on it, or null. */
    private final AtomicReference<@Nullable AdbcResult> streaming = new AtomicReference<>();

    private AdbcConnection(AdbcDriver driver) {
        this.driver = driver;
    }

    static AdbcConnection open(AdbcDriver driver, MemorySegment database) throws AdbcException {
        AdbcConnection c = new AdbcConnection(driver);
        boolean opened = false;
        try {
            MemorySegment handle = c.handle;
            Adbc.check("ConnectionNew", e -> (int) driver.connectionNew.invokeExact(handle, e));
            Adbc.check("ConnectionInit", e -> (int) driver.connectionInit.invokeExact(handle, database, e));
            opened = true;
            return c;
        } finally {
            if (!opened) {
                c.letGo();
            }
        }
    }

    /** A new statement, the caller's to close before this connection. Nothing is sent by this alone. */
    public AdbcStatement statement() throws AdbcException {
        if (closed.get()) {
            throw new AdbcException(0, null, "the ADBC connection is closed");
        }
        return AdbcStatement.open(driver, this, handle);
    }

    /** Refused while an answer is still open on it: one at a time on a connection. Drivers differ in what they would do
     *  (DuckDB's reads the rest of the open answer into memory, and says nothing). */
    void free() {
        if (streaming.get() != null) {
            throw new IllegalStateException("a statement sent on an ADBC connection whose answer before is still open:"
                    + " one answer at a time on a connection");
        }
    }

    void answering(AdbcResult answer) {
        streaming.set(answer);
    }

    void answered(AdbcResult answer) {
        streaming.compareAndSet(answer, null);
    }

    /** An option of the connection's own, under the driver's or ADBC's name for it. */
    public void option(String key, String value) throws AdbcException {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment k = Adbc.cString(a, "an option's name", key);
            MemorySegment v = Adbc.cString(a, "the option " + key, value);
            Adbc.check("ConnectionSetOption", e -> (int) driver.connectionSetOption.invokeExact(handle, k, v, e));
        }
    }

    /** The schema an unqualified name is in now ({@code adbc.connection.db_schema}), asked of the database: a driver
     *  sends this one, so an answer says the connection is alive, which nothing else the interface has does for every
     *  driver (PostgreSQL's sends nothing when auto-commit changes, nor for a rollback outside a transaction). */
    public String currentSchema() throws AdbcException {
        free();
        try (Arena a = Arena.ofConfined()) {
            MemorySegment key = Adbc.cString(a, "an option's name", CURRENT_SCHEMA);
            MemorySegment length = a.allocate(ValueLayout.JAVA_LONG);
            long room = 256;
            while (true) {
                MemorySegment value = a.allocate(room);
                length.set(ValueLayout.JAVA_LONG, 0, room);
                Adbc.check("ConnectionGetOption",
                        e -> (int) driver.connectionGetOption.invokeExact(handle, key, value, length, e));
                long needed = length.get(ValueLayout.JAVA_LONG, 0);   // its ending zero byte counted
                if (needed <= room) {
                    return value.getString(0);
                }
                room = needed;
            }
        }
    }

    public boolean autoCommit() {
        return autoCommit;
    }

    /** Whether each statement commits itself. Setting it on inside a transaction commits that transaction, as ADBC
     *  says: a caller that gives work up rolls back first. Setting it as it is does nothing. */
    public void setAutoCommit(boolean on) throws AdbcException {
        if (on == autoCommit) {
            return;
        }
        free();
        option(AUTOCOMMIT, Boolean.toString(on));
        autoCommit = on;
    }

    /** The transactions that begin after this are at {@code level}, until it is set again. Set with auto-commit off, as
     *  ADBC says, and before the first statement of the transaction it is for. No level is read back: ADBC names no way
     *  a driver must answer one. Refused by a driver that sets none ({@link AdbcException#notOffered}). */
    public void isolation(Isolation level) throws AdbcException {
        free();
        option(ISOLATION, level.named);
    }

    public void commit() throws AdbcException {
        free();
        Adbc.check("ConnectionCommit", e -> (int) driver.connectionCommit.invokeExact(handle, e));
    }

    public void rollback() throws AdbcException {
        free();
        Adbc.check("ConnectionRollback", e -> (int) driver.connectionRollback.invokeExact(handle, e));
    }

    public boolean closed() {
        return closed.get();
    }

    /** Released ({@code ConnectionRelease}), once: what a transaction held is rolled back by the database, and an answer
     *  still open on it is let go first, unread. */
    @Override
    public void close() throws AdbcException {
        AdbcResult open = streaming.getAndSet(null);
        if (open != null) {
            open.close();
        }
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            Adbc.check("ConnectionRelease", e -> (int) driver.connectionRelease.invokeExact(handle, e));
        } finally {
            arena.close();
        }
    }

    private void letGo() {
        try {
            close();
        } catch (AdbcException notOpened) {
            // the open's own failure is the one told
        }
    }
}
