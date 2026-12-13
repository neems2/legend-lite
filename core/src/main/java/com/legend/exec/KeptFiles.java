// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * A DATABASE FILE KEPT OPEN ACROSS REQUESTS (the serving path's D27, ruled 2026-12-13: "a file kept open across
 * requests, closed when idle, opened read-only where lite only reads"; docs/records/serving-path-2026-12-11/PLAN.md).
 * A file whose connector keeps it ({@link DatabaseConnector#keptFileAccess}: DuckDB's) is held open by a connection of
 * this class's own, the file's HOLDER, from its first session until no session has used it for {@link #IDLE}. Every
 * session on the file opens a connection of its own beside the holder, which the driver joins to the holder's
 * database, and closes it with the session. Until then the database was opened and closed once a request, and a short
 * query could fail where requests overlapped ("Unique file handle conflict", HOMEWORK.md 15 (c)); with one connection
 * to the file held, none did, and the queries ran 13 to 36% more a second (knee/runs.txt, run 5).
 *
 * <p>READ-ONLY WHERE LITE ONLY READS: the holder opens the file read-only for a session that reads, so another
 * program may read the file while it is kept and none may write it (HOMEWORK.md 23). A session that writes takes the
 * file read-write: it waits until no session reads it read-only (the driver refuses a connection in a mode other
 * than the holder's), and a session that reads waits behind it; while the holder is read-write and a session is open
 * on it, a session that reads joins it, and the first read to find no session open on it opens the file read-only
 * again. A run waiting for the file is stopped as any run is (its deadline, its client gone, its server stopping),
 * inside its run or before its run enters: the wait reads the control of the request its thread serves
 * ({@code RunScope.waitControl}; ProductRun sets it before it opens the answer's session).
 *
 * <p>Nothing here retries (invariant 4): an open the driver refuses is the run's failure, as it was.
 */
final class KeptFiles {

    private KeptFiles() {
    }

    /** How long a kept file waits with no session open before its holder is closed: the plan's proposal for a kept
     *  in-memory database's idle close (D12), the number the user's to set. */
    static final Duration IDLE = Duration.ofMinutes(10);

    /** How often the holders are looked over for one idle past {@link #IDLE}. */
    private static final Duration SWEEP = Duration.ofMinutes(1);

    /** How long a session waiting for the file waits before it asks its run again whether it was stopped. */
    private static final long WAIT_MILLIS = 100;

    /** Each kept file by its URL, as its connection names it: two spellings of one file (a relative path and an
     *  absolute one) are two entries on one database, and the driver refuses the second's connection where its mode
     *  differs, the run's failure. An entry stays when its holder closes (an empty state): a file a server reads is one
     *  of the few its runtimes name (the round 9 audit's nits). */
    private static final ConcurrentHashMap<String, KeptFile> FILES = new ConcurrentHashMap<>();

    /** Whether the sweep's thread runs: started at the first file kept. */
    private static final AtomicBoolean SWEEPING = new AtomicBoolean();

    /** A file's state: its holder (null: none open), whether the holder is read-write, the sessions open on it, the
     *  sessions waiting to write it, and when its last session closed (nanoseconds, {@link System#nanoTime}). */
    record State(@com.legend.base.Nullable Connection holder, boolean writable, int sessions, int writers,
            long idleSince) {
        static final State NONE = new State(null, false, 0, 0, 0L);

        State sessions(int delta) {
            int open = sessions + delta;
            return new State(holder, writable, open, writers, open == 0 ? System.nanoTime() : idleSince);
        }

        State writers(int delta) {
            return new State(holder, writable, sessions, writers + delta, idleSince);
        }

        State held(@com.legend.base.Nullable Connection holder, boolean writable) {
            return new State(holder, writable, sessions, writers, System.nanoTime());
        }
    }

    /** One file: its state, changed only under its lock; its condition signalled when a session closes or the
     *  holder changes. */
    private static final class KeptFile {
        final ReentrantLock lock = new ReentrantLock();
        final Condition changed = lock.newCondition();
        final AtomicReference<State> state = new AtomicReference<>(State.NONE);
    }

    /** A session's own connection to a kept file: closing it closes the connection and returns the session's place
     *  (once). */
    static final class Lease implements AutoCloseable {
        private final KeptFile file;
        private final Connection connection;
        private final AtomicBoolean open = new AtomicBoolean(true);

        private Lease(KeptFile file, Connection connection) {
            this.file = file;
            this.connection = connection;
        }

        Connection connection() {
            return connection;
        }

        @Override
        public void close() {
            if (!open.compareAndSet(true, false)) {
                return;
            }
            try {
                connection.close();
            } catch (SQLException e) {
                throw RaisedErrors.connectionError(e);
            } finally {
                file.lock.lock();
                try {
                    file.state.set(file.state.get().sessions(-1));
                    file.changed.signalAll();
                } finally {
                    file.lock.unlock();
                }
            }
        }
    }

    /**
     * A connection of a session's own to the file {@code url} names, held open by its holder. A write's is read-write.
     * A read's is read-only, except while a read-write holder has a session open on it: the read joins it, read-write.
     * A read-write holder no session uses is opened again read-only for a read, and a read opens nothing while a
     * write waits. The driver's properties for each mode are {@code connector}'s ({@link
     * DatabaseConnector#keptFileAccess}). The waits for the file's lock and for its holder are stopped with the
     * request's control, but one: a wait on {@code changed} takes the lock again before it returns, with no check, so
     * while another lease holds the lock to open or close the file's holder (a close checkpoints the file) it waits
     * as long; {@link Lease#close} takes the lock the same way. Not fixed in #276 (frozen): it goes to the design for
     * kept and pooled databases (the self-check before #276's fourth audit, 2026-12-13).
     */
    static Lease lease(String url, DatabaseConnector connector, boolean writes) throws SQLException {
        KeptFile file = FILES.computeIfAbsent(url, u -> new KeptFile());
        sweeping();
        // the request's control, inside its run or before it enters (the answer's session is opened before the plan's
        // run: ProductRun sets it), so a wait here is stopped with the run (the round 9 audit's must-fix 1)
        com.legend.base.@com.legend.base.Nullable RunControl control = com.legend.base.RunScope.waitControl();
        acquire(file, control);
        try {
            if (writes) {
                file.state.set(file.state.get().writers(1));
            }
            try {
                for (;;) {
                    State s = file.state.get();
                    Connection holder = s.holder();
                    // a write joins a read-write holder; a read joins a read-only one no write waits for, or a
                    // read-write one while a session is open on it (a read-write holder no session uses is opened again
                    // read-only for a read: the round 9 audit's should-fix 1)
                    boolean joins = holder != null && (writes ? s.writable()
                            : s.writable() ? s.sessions() > 0 : s.writers() == 0);
                    if (joins) {
                        Connection own = DriverManager.getConnection(url, connector.keptFileAccess(s.writable()));
                        file.state.set(file.state.get().sessions(1));
                        return new Lease(file, own);
                    }
                    // free to open in the mode asked: none held, or one in the other mode no session uses; a read
                    // opens nothing while a write waits ahead of it
                    boolean opens = writes ? holder == null || s.sessions() == 0
                            : (holder == null || s.sessions() == 0) && s.writers() == 0;
                    if (opens) {
                        if (holder != null) {
                            holder.close();
                        }
                        file.state.set(file.state.get().held(null, false));
                        Connection held = DriverManager.getConnection(url, connector.keptFileAccess(writes));
                        file.state.set(file.state.get().held(held, writes));
                        file.changed.signalAll();
                        continue;
                    }
                    // a write waiting for the file's read-only sessions to close, or a read waiting behind a write
                    if (control != null) {
                        control.check();
                    }
                    file.changed.await(WAIT_MILLIS, TimeUnit.MILLISECONDS);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new com.legend.error.DataError("interrupted while waiting for the database file " + url, e);
            } finally {
                if (writes) {
                    file.state.set(file.state.get().writers(-1));
                    file.changed.signalAll();
                }
            }
        } finally {
            file.lock.unlock();
        }
    }

    /** Takes {@code file}'s lock, the wait stopped with {@code control}, read every {@link #WAIT_MILLIS}: another lease
     *  may hold it while it opens or closes the file's holder, and a close checkpoints (the round 10 audit of #276,
     *  2026-12-13). The lock guards the file's state for those moments only, and a lease's readers and writers are
     *  ordered by that state ({@code changed}), so the waits for it are not kept in the order they came, as a kept
     *  session's are ({@link Turn}). An interrupt does not end the wait; the thread's interrupt is kept. */
    private static void acquire(KeptFile file, com.legend.base.@com.legend.base.Nullable RunControl control) {
        boolean interrupted = false;
        try {
            while (true) {
                try {
                    if (file.lock.tryLock(WAIT_MILLIS, TimeUnit.MILLISECONDS)) {
                        return;
                    }
                } catch (InterruptedException e) {
                    interrupted = true;
                }
                if (control != null) {
                    control.check();
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Closes the holder of every kept file no session uses, now, so the files are free: for a caller that must have
     *  them free before they would be idle (a test that deletes its file). A file in use stays held until it is idle.
     *  A holder that failed to close is the caller's failure (each holder is dropped either way). */
    static void releaseIdle() {
        SQLException failed = release(Duration.ZERO);
        if (failed != null) {
            throw RaisedErrors.connectionError(failed);
        }
    }

    /** Closes the holder of every kept file no session has used for {@code idle}; the first close that failed, or
     *  null. A holder is dropped whether or not its close succeeds: the next session opens the file anew. */
    private static @com.legend.base.Nullable SQLException release(Duration idle) {
        long now = System.nanoTime();
        SQLException failed = null;
        for (KeptFile file : FILES.values()) {
            if (!file.lock.tryLock()) {
                continue;   // in the middle of an open: it is not idle
            }
            try {
                State s = file.state.get();
                Connection holder = s.holder();
                if (holder != null && s.sessions() == 0 && s.writers() == 0 && now - s.idleSince() >= idle.toNanos()) {
                    file.state.set(s.held(null, false));
                    try {
                        holder.close();
                    } catch (SQLException e) {
                        failed = failed == null ? e : failed;
                    }
                }
            } finally {
                file.lock.unlock();
            }
        }
        return failed;
    }

    /** Starts the sweep's one daemon thread at the first file kept: every {@link #SWEEP}, the holders idle past
     *  {@link #IDLE} closed. */
    private static void sweeping() {
        if (SWEEPING.getAndSet(true)) {
            return;
        }
        Thread.ofPlatform().daemon().name("legend-lite kept files").start(() -> {
            for (;;) {
                try {
                    Thread.sleep(SWEEP);
                } catch (InterruptedException e) {
                    return;
                }
                // a holder that failed to close is dropped as one that closed: the product writes no log of its own
                // (the stderr census is frozen), and the next session on the file opens it anew
                release(IDLE);
            }
        });
    }
}
