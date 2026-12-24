// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/** An ADBC database ({@code AdbcDatabase}): what connections to one place, opened one way, share. */
public final class AdbcDatabase implements AutoCloseable {

    private final AdbcDriver driver;
    /** The handle's own memory: freed with it, whichever thread closes it. */
    private final Arena arena = Arena.ofShared();
    private final MemorySegment handle = arena.allocate(Adbc.HANDLE_BYTES, 8);
    private final AtomicBoolean closed = new AtomicBoolean();

    private AdbcDatabase(AdbcDriver driver) {
        this.driver = driver;
    }

    static AdbcDatabase open(AdbcDriver driver, Map<String, String> options) throws AdbcException {
        AdbcDatabase database = new AdbcDatabase(driver);
        boolean opened = false;
        try (Arena a = Arena.ofConfined()) {
            MemorySegment handle = database.handle;
            Adbc.check("DatabaseNew", e -> (int) driver.databaseNew.invokeExact(handle, e));
            for (Map.Entry<String, String> option : options.entrySet()) {
                MemorySegment key = Adbc.cString(a, "an option's name", option.getKey());
                // (a value may be a credential: named by its option, never repeated)
                MemorySegment value = Adbc.cString(a, "the option " + option.getKey(), option.getValue());
                Adbc.check("DatabaseSetOption", e -> (int) driver.databaseSetOption.invokeExact(handle, key, value, e));
            }
            Adbc.check("DatabaseInit", e -> (int) driver.databaseInit.invokeExact(handle, e));
            opened = true;
            return database;
        } finally {
            if (!opened) {
                database.letGo();
            }
        }
    }

    /** A new connection to it, the caller's to close before this database. */
    public AdbcConnection connect() throws AdbcException {
        return connect(false);
    }

    /** {@link #connect()}, where {@code readOnly} one whose database refuses it a change ({@link AdbcConnection}). */
    public AdbcConnection connect(boolean readOnly) throws AdbcException {
        if (closed.get()) {
            throw new AdbcException(0, null, "the ADBC database is closed");
        }
        return AdbcConnection.open(driver, handle, readOnly);
    }

    /** Released ({@code DatabaseRelease}), once. */
    @Override
    public void close() throws AdbcException {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            Adbc.check("DatabaseRelease", e -> (int) driver.databaseRelease.invokeExact(handle, e));
        } finally {
            arena.close();
        }
    }

    /** One that did not open: what it held let go, its failure the caller's already. */
    private void letGo() {
        try {
            close();
        } catch (AdbcException notOpened) {
            // the open's own failure is the one told
        }
    }
}
