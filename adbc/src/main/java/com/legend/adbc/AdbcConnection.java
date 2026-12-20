// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * An ADBC connection ({@code AdbcConnection}), used by one thread at a time; only a statement's cancel may come from
 * another. It commits each statement itself until {@link #setAutoCommit} says otherwise, and a transaction then spans
 * statements until {@link #commit} or {@link #rollback}, the next beginning at once (ADBC's rule for every driver).
 */
public final class AdbcConnection implements AutoCloseable {

    private static final String AUTOCOMMIT = "adbc.connection.autocommit";

    private final AdbcDriver driver;
    private final Arena arena = Arena.ofShared();
    private final MemorySegment handle = arena.allocate(Adbc.HANDLE_BYTES, 8);
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile boolean autoCommit = true;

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
        return AdbcStatement.open(driver, handle);
    }

    /** An option of the connection's own, under the driver's or ADBC's name for it. */
    public void option(String key, String value) throws AdbcException {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment k = Adbc.cString(a, "an option's name", key);
            MemorySegment v = Adbc.cString(a, "the option " + key, value);
            Adbc.check("ConnectionSetOption", e -> (int) driver.connectionSetOption.invokeExact(handle, k, v, e));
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
        option(AUTOCOMMIT, Boolean.toString(on));
        autoCommit = on;
    }

    public void commit() throws AdbcException {
        Adbc.check("ConnectionCommit", e -> (int) driver.connectionCommit.invokeExact(handle, e));
    }

    public void rollback() throws AdbcException {
        Adbc.check("ConnectionRollback", e -> (int) driver.connectionRollback.invokeExact(handle, e));
    }

    public boolean closed() {
        return closed.get();
    }

    /** Released ({@code ConnectionRelease}), once: what a transaction held is rolled back by the database. */
    @Override
    public void close() throws AdbcException {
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
