// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcDriver;
import com.legend.adbc.AdbcException;
import com.legend.base.Nullable;
import com.legend.base.RunControl;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * THE ADBC DRIVERS LOADED, AND THE DATABASES OPEN THROUGH THEM, one of each a process (2026-12-20). A driver is a
 * library loaded once and never let go. A database is what its connections share: a server's driver reads its catalog
 * of types as it opens one, and an embedded one is an engine, so one open already is shared by every connection to it
 * and closed with the last.
 */
final class AdbcDatabases {

    private AdbcDatabases() {
    }

    private static final ConcurrentHashMap<Path, AdbcDriver> DRIVERS = new ConcurrentHashMap<>();

    /** {@code library} as the ADBC driver {@code entryPoint} makes of it, {@code database}'s; refused by name where the
     *  file is no such driver. */
    static AdbcDriver driver(String database, Path library, String entryPoint) {
        return DRIVERS.computeIfAbsent(library.toAbsolutePath(), file -> {
            try {
                return AdbcDriver.load(file, entryPoint);
            } catch (AdbcException | IllegalArgumentException e) {
                throw new com.legend.error.NotImplementedException(database + "'s library " + file + " is not loaded: "
                        + e.getMessage());
            }
        });
    }

    /** The databases open, each by what names it: an entry stays when its database closes (a process reaches few). */
    private static final ConcurrentHashMap<Object, Shared> OPEN = new ConcurrentHashMap<>();

    /** One database: its state, read and changed only under its wait's guard. It is opened by one request and closed
     *  with its last hold outside the guard ({@link State#changing}: either may wait on a network), and a request that
     *  comes meanwhile waits for that as any request waits ({@link Wait}: stopped with its run, refused as busy). */
    private static final class Shared {
        final Wait waits = new Wait();
        final AtomicReference<State> state = new AtomicReference<>(State.CLOSED);

        void now(State state) {
            waits.change(() -> this.state.getAndSet(state));
        }
    }

    /** The database open, the options it was opened with and how many hold it; and whether a request is opening it or
     *  closing it now. */
    private record State(@Nullable AdbcDatabase database, Map<String, String> options, int holds, boolean changing) {

        static final State CLOSED = new State(null, Map.of(), 0, false);
        static final State CHANGING = new State(null, Map.of(), 0, true);

        State holding(int more) {
            return new State(database, options, holds + more, changing);
        }
    }

    /** One hold on a database open in this process: the database is closed with the last ({@link #close}). */
    static final class Hold {
        private final Shared shared;
        private final String name;
        private final AdbcDatabase database;
        private final AtomicBoolean held = new AtomicBoolean(true);

        private Hold(Shared shared, String name, AdbcDatabase database) {
            this.shared = shared;
            this.name = name;
            this.database = database;
        }

        /** A connection of its own to the database, where {@code readOnly} one it refuses a change. */
        AdbcConnection connect(boolean readOnly) {
            try {
                return database.connect(readOnly);
            } catch (AdbcException e) {
                throw AdbcSessions.connectionError(e);
            }
        }

        /** Another hold on the database, taken while this one is held and let go apart from it. */
        Hold again() {
            shared.waits.change(() -> shared.state.updateAndGet(s -> {
                if (!held.get()) {
                    throw new IllegalStateException("a defect: " + name + " held again by a hold let go");
                }
                return s.holding(1);
            }));
            return new Hold(shared, name, database);
        }

        /** This hold let go, once; the database closed where it was the last. */
        void close() {
            if (!held.compareAndSet(true, false)) {
                return;
            }
            boolean last = shared.waits.change(() -> shared.state.updateAndGet(
                    s -> s.holds() == 1 ? State.CHANGING : s.holding(-1)).changing());
            if (!last) {
                return;
            }
            try {
                database.close();
            } catch (AdbcException | IllegalStateException e) {
                throw new com.legend.error.DataError(name + " did not close: " + e.getMessage(), e);
            } finally {
                shared.now(State.CLOSED);
            }
        }
    }

    /** The database {@code key} names, held: the one open in this process, or one opened by {@code driver} with
     *  {@code options}. One open with other options is refused by name, told which of them differ and never their values
     *  (one may be a credential); {@code name} is what the message calls the database. */
    static Hold hold(AdbcDriver driver, Object key, String name, Map<String, String> options) {
        Shared shared = OPEN.computeIfAbsent(key, k -> new Shared());
        RunControl control = com.legend.base.RunScope.waitControl();
        State found = shared.waits.until(() -> {
            State s = shared.state.get();
            if (s.changing()) {
                return null;
            }
            if (s.database() == null) {
                shared.state.set(State.CHANGING);   // this request's to open
            } else if (s.options().equals(options)) {
                shared.state.set(s.holding(1));
            }
            return s;
        }, control, control == null ? null : control.busy(), name + " is being opened or closed by another request");
        if (found.database() != null) {
            if (!found.options().equals(options)) {
                java.util.Set<String> differing = new java.util.TreeSet<>(found.options().keySet());
                differing.addAll(options.keySet());
                differing.removeIf(o -> java.util.Objects.equals(found.options().get(o), options.get(o)));
                throw new com.legend.error.DataError(name + " is open in this process with another "
                        + String.join(", ", differing) + ": one database is open in one way at a time");
            }
            return new Hold(shared, name, found.database());
        }
        State now = State.CLOSED;
        try {
            AdbcDatabase made = opened(driver, options);
            // (the options in their order, which a driver may be told them by)
            now = new State(made, java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(options)), 1, false);
            return new Hold(shared, name, made);
        } finally {
            shared.now(now);
        }
    }

    /** A database opened by {@code driver} with {@code options}, the caller's alone. */
    static AdbcDatabase opened(AdbcDriver driver, Map<String, String> options) {
        try {
            return driver.open(options);
        } catch (AdbcException e) {
            throw AdbcSessions.connectionError(e);
        }
    }

    /** The library {@code property} names, as an absolute path (a relative name, against the working folder); null where
     *  it names none. */
    static @Nullable Path named(String property) {
        String file = System.getProperty(property);
        return file == null || file.strip().isEmpty() ? null : Path.of(file).toAbsolutePath();
    }
}
