// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * THE ONE KEEPER (the serving path's step 6; D35, ruled 2026-12-13: "one keeper for files and in-memory databases"):
 * what the process keeps open across requests, because opening it costs a request more than its query, and closes
 * when no request has used it for {@link Limits#idle} (D12, ruled 2026-12-13, "1 - okay idle": "close those idle for
 * 10 minutes, since the server can't know when a client is done"), at most {@link Limits#most} of them at once, the
 * one unused longest closed first and one in use never. One sweep, every {@link #SWEEP}, looks over both kinds:
 *
 * <ul>
 *   <li><b>A database file</b> ({@link #lease}; D27, ruled 2026-12-13: "a file kept open across requests, closed when
 *       idle, opened read-only where lite only reads"): held open by a connection of this class's own, the file's
 *       HOLDER, beside which every session on the file opens a connection of its own and closes it with the session.
 *       Until then the database was opened and closed once a request, and a short query could fail where requests
 *       overlapped ("Unique file handle conflict", HOMEWORK.md 15 (c)); with one connection to the file held, none
 *       did, and the queries ran 13 to 36% more a second (knee/runs.txt, run 5).</li>
 *   <li><b>An in-memory database</b> ({@link Databases#lend}): a project's, a plan's own or a named one, made once from
 *       its target's loads by the first request that needs it and lent to each after it; one closed is made again
 *       from the same loads by the next request that needs it (they are what its key names, so it holds what it held:
 *       PlanSessions.projectKey). A request on a kept in-memory database takes its turn on it ({@link Sessions#lent}),
 *       one at a time, and waits at most {@link Limits#busy} for it before it is answered busy (D13).</li>
 * </ul>
 *
 * <p>READ-ONLY WHERE LITE ONLY READS: a file's holder opens it read-only for a session that reads, so another program
 * may read the file while it is kept and none may write it (HOMEWORK.md 23). A session that writes takes the file
 * read-write: it waits until no session reads it read-only (the driver refuses a connection in a mode other than the
 * holder's), and a session that reads waits behind it; while the holder is read-write and a session is open on it, a
 * session that reads joins it, and the first read to find no session open on it opens the file read-only again.
 *
 * <p>A run waiting for what is kept is stopped as any run is (its deadline, its client gone, its server stopping),
 * inside its run or before its run enters: the wait reads the control of the request its thread serves
 * ({@code RunScope.waitControl}; ProductRun sets it before it opens the answer's session).
 *
 * <p>Nothing here retries (invariant 4): an open the driver refuses is the run's failure, as it was.
 */
final class Keeper {

    private Keeper() {
    }

    /**
     * What the keeper keeps and how long (the serving path's D12 and D13): {@code idle}, how long a thing kept waits
     * with no request using it before it is closed (D12, ruled at 10 minutes); {@code most}, how many things it keeps
     * at once, files and in-memory databases together, before it closes the one unused longest to keep another (D12's
     * cap: a count, since every in-memory DuckDB is an engine of its own); {@code busy}, how long a request waits for a
     * kept in-memory database another request is using before it is answered busy (D13).
     */
    record Limits(Duration idle, int most, Duration busy) {

        /** The limits unless the server's settings name others: 10 minutes, 64 things, 1 second. */
        static final Limits DEFAULT = new Limits(Duration.ofMinutes(10), 64, Duration.ofSeconds(1));

        Limits {
            if (idle.isNegative() || most < 1 || busy.isNegative()) {
                throw new IllegalArgumentException("the keeper's limits: an idle close and a busy wait of no less than"
                        + " none, and one thing kept at least; not " + idle + ", " + most + ", " + busy);
            }
        }
    }

    /** The limits in force: {@link Limits#DEFAULT} unless set ({@link #limits(Limits)}). */
    private static final AtomicReference<Limits> LIMITS = new AtomicReference<>(Limits.DEFAULT);

    /** The limits in force. */
    static Limits limits() {
        return LIMITS.get();
    }

    /** Sets the limits in force, from now on, and gives back those they replace. */
    static Limits limits(Limits next) {
        return LIMITS.getAndSet(java.util.Objects.requireNonNull(next, "next"));
    }

    /** The memory an in-process engine may take, in bytes: four fifths of the machine's memory (what DuckDB takes for
     *  one engine by default, measured 2026-12-13: 10.6 GiB of the 13,674 MiB a container had) shared
     *  {@link com.legend.base.EngineShare#ways} ways; 0 where nothing shares it (the database's own default). */
    static long engineMemory() {
        int engines = com.legend.base.EngineShare.ways();
        if (engines == 0) {
            return 0L;
        }
        long machine = ((com.sun.management.OperatingSystemMXBean)
                java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
        return machine / 5 * 4 / engines;
    }

    /** A folder of an in-process engine's own to spill to past its memory, so a load or a sort past it spills and does
     *  not fail (measured 2026-12-13: with none, a load past the limit was refused, "Out of Memory Error"; with one, it
     *  spilled and a full sort over it ended): under the system's temporary folder, never the process's working one
     *  (DuckDB's default, {@code .tmp}). The database makes it where it first spills, and removes it when it closes;
     *  the folder it sits in is made here (the database makes only the last). */
    static String spillFolder() {
        java.nio.file.Path parent = java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "legend-lite-duckdb");
        try {
            java.nio.file.Files.createDirectories(parent);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException("the folder in-process databases spill to: " + parent, e);
        }
        return parent.resolve(ProcessHandle.current().pid() + "-" + SPILLS.incrementAndGet()).toString();
    }

    /** The engines given a spill folder so far in this process: each folder's own number. */
    private static final java.util.concurrent.atomic.AtomicLong SPILLS = new java.util.concurrent.atomic.AtomicLong();

    /** How often what is kept is looked over for something idle past {@link Limits#idle}, and the count past
     *  {@link Limits#most}. */
    private static final Duration SWEEP = Duration.ofMinutes(1);

    /** How long a waiter waits before it asks its run again whether it was stopped. */
    private static final long WAIT_MILLIS = 100;

    /** Whether the sweep's thread runs: started at the first thing kept. */
    private static final AtomicBoolean SWEEPING = new AtomicBoolean();

    // ---------------------------------------------------------------------------------------------- the files

    /** Each kept file by its URL, as its connection names it: two spellings of one file (a relative path and an
     *  absolute one) are two entries on one database, and the driver refuses the second's connection where its mode
     *  differs, the run's failure. An entry stays when its holder closes (an empty state): a file a server reads is one
     *  of the few its runtimes name (the round 9 audit's nits). */
    private static final ConcurrentHashMap<String, KeptFile> FILES = new ConcurrentHashMap<>();

    /** A file's state: its holder (null: none open), whether the holder is read-write, the sessions open on it, the
     *  sessions waiting to write it, when its last session closed (nanoseconds, {@link System#nanoTime}), and whether
     *  its holder is being opened or closed (outside the file's lock, by one thread: no other acts on the holder until
     *  it is done). */
    record State(@com.legend.base.Nullable Connection holder, boolean writable, int sessions, int writers,
            long idleSince, boolean changing) {
        static final State NONE = new State(null, false, 0, 0, 0L, false);

        State sessions(int delta) {
            int open = sessions + delta;
            return new State(holder, writable, open, writers, open == 0 ? System.nanoTime() : idleSince, changing);
        }

        State writers(int delta) {
            return new State(holder, writable, sessions, writers + delta, idleSince, changing);
        }

        /** The holder now {@code holder}, its change done. */
        State held(@com.legend.base.Nullable Connection holder, boolean writable) {
            return new State(holder, writable, sessions, writers, System.nanoTime(), false);
        }

        /** The holder being opened or closed, outside the lock. */
        State beingChanged() {
            return new State(holder, writable, sessions, writers, idleSince, true);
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
     * request's control. A holder is opened and closed outside the file's lock (a close checkpoints the file, an open
     * reads it), its state marked changing meanwhile, so the lock is held only to read and change the state and to
     * open a session's own connection beside a holder open already: a wait on {@code changed}, which takes the lock
     * again before it returns with no check, and {@link Lease#close}, which takes it the same way, wait that long at
     * most (the self-check before #276's fourth audit found them waiting out a checkpoint; fixed 2026-12-13, PR #276's
     * step 6).
     */
    static Lease lease(String url, DatabaseConnector connector, boolean writes) throws SQLException {
        KeptFile file = FILES.computeIfAbsent(url, u -> new KeptFile());
        sweeping();
        // the request's control, inside its run or before it enters (the answer's session is opened before the plan's
        // run: ProductRun sets it), so a wait here is stopped with the run (the round 9 audit's must-fix 1)
        com.legend.base.@com.legend.base.Nullable RunControl control = com.legend.base.RunScope.waitControl();
        boolean opened = false;
        acquire(file, control);
        try {
            if (writes) {
                file.state.set(file.state.get().writers(1));
            }
            try {
                for (;;) {
                    State s = file.state.get();
                    Connection holder = s.holder();
                    if (s.changing()) {
                        // another lease opens or closes the holder, outside the lock: wait for it to be done
                        if (control != null) {
                            control.check();
                        }
                        file.changed.await(WAIT_MILLIS, TimeUnit.MILLISECONDS);
                        continue;
                    }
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
                        // outside the lock, the state marked changing: a close checkpoints the file, an open reads it
                        file.state.set(s.beingChanged());
                        Connection held = null;
                        file.lock.unlock();
                        try {
                            if (holder != null) {
                                holder.close();
                            }
                            held = DriverManager.getConnection(url, connector.keptFileAccess(writes));
                        } finally {
                            // taken again whatever happened, to record it (held briefly by every other: no stop here)
                            file.lock.lock();
                            file.state.set(file.state.get().held(held, held != null && writes));
                            file.changed.signalAll();
                        }
                        opened = opened || holder == null;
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
            if (opened) {
                // one more thing kept: the one unused longest closed where that is past the most kept
                capped();
            }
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
        SQLException failed = null;
        for (KeptFile file : FILES.values()) {
            SQLException f = releaseFile(file, 0L);
            failed = failed == null ? f : failed;
        }
        if (failed != null) {
            throw RaisedErrors.connectionError(failed);
        }
    }

    /** Closes {@code file}'s holder where no session has used it for {@code idleNanos}; the close's failure, or null.
     *  A holder is dropped whether or not its close succeeds: the next session opens the file anew. */
    private static @com.legend.base.Nullable SQLException releaseFile(KeptFile file, long idleNanos) {
        if (!file.lock.tryLock()) {
            return null;   // in use this moment: it is not idle
        }
        Connection closing;
        try {
            State s = file.state.get();
            Connection holder = s.holder();
            if (holder == null || s.changing() || s.sessions() != 0 || s.writers() != 0
                    || System.nanoTime() - s.idleSince() < idleNanos) {
                return null;
            }
            file.state.set(s.beingChanged());
            closing = holder;
        } finally {
            file.lock.unlock();
        }
        // outside the lock, the state marked changing: a close checkpoints the file
        try {
            closing.close();
            return null;
        } catch (SQLException e) {
            return e;
        } finally {
            file.lock.lock();
            try {
                file.state.set(file.state.get().held(null, false));
                file.changed.signalAll();
            } finally {
                file.lock.unlock();
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- the databases

    /** Guards every in-memory kind's entries ({@link Databases}): each change of what is kept, or of who holds it, is
     *  made under it; nothing is opened or closed under it. */
    private static final ReentrantLock LOCK = new ReentrantLock();

    /** Every kind of kept in-memory database, for the sweep and the count. Guarded by {@link #LOCK}. */
    private static final List<Databases<?>> KINDS = new ArrayList<>();

    /**
     * ONE KIND OF KEPT IN-MEMORY DATABASE (a project's, a plan's own, a named one), each by its key: made once by the
     * first request that needs it ({@link #lend}), lent to every request after it, closed by the keeper when idle past
     * {@link Limits#idle} or past {@link Limits#most} kept, and made again by the next request that needs it.
     * {@code dead} tells a database whose connection is gone (it is made again); {@code close} closes one.
     */
    static final class Databases<T> {
        private final java.util.function.Predicate<T> dead;
        private final java.util.function.Consumer<T> close;
        /** Guarded by {@link #LOCK}. */
        private final HashMap<String, Kept<T>> kept = new HashMap<>();

        Databases(java.util.function.Predicate<T> dead, java.util.function.Consumer<T> close) {
            this.dead = dead;
            this.close = close;
            LOCK.lock();
            try {
                KINDS.add(this);
            } finally {
                LOCK.unlock();
            }
        }

        /**
         * A loan of the database {@code key} names, until the loan is closed: made by {@code make} where none is kept
         * (by this request: a later one for the same key waits for that make, stopped with its run, never held by a
         * make of another key), else the one kept. A make that fails is forgotten, and a request waiting for it makes
         * it in its turn. While a loan is out the database is never closed.
         */
        Loan<T> lend(com.legend.cache.Hash key, java.util.function.Supplier<T> make) {
            for (;;) {
                Kept<T> k;
                boolean makes;
                LOCK.lock();
                try {
                    Kept<T> found = kept.get(key.hex());
                    makes = found == null;
                    if (found == null) {
                        found = new Kept<>(this, key.hex());
                        kept.put(key.hex(), found);
                    }
                    found.loans++;
                    k = found;
                } finally {
                    LOCK.unlock();
                }
                if (makes) {
                    return made(k, make);
                }
                T held = null;
                boolean waited = false;
                try {
                    held = awaitMade(k);
                    waited = true;
                } finally {
                    if (!waited) {
                        k.giveBack();
                    }
                }
                if (held == null) {
                    // its make failed and was forgotten: this request makes it in its turn
                    k.giveBack();
                    continue;
                }
                if (dead.test(held)) {
                    // its connection is gone: forgotten, and made again
                    LOCK.lock();
                    try {
                        kept.remove(k.key, k);
                    } finally {
                        LOCK.unlock();
                    }
                    k.giveBack();
                    continue;
                }
                return new Loan<>(k, held);
            }
        }

        private Loan<T> made(Kept<T> k, java.util.function.Supplier<T> make) {
            sweeping();
            boolean done = false;
            T held;
            try {
                held = make.get();
                k.made.complete(held);
                done = true;
            } finally {
                if (!done) {
                    LOCK.lock();
                    try {
                        kept.remove(k.key, k);
                        k.loans--;
                    } finally {
                        LOCK.unlock();
                    }
                    // its waiters told to make it themselves (a future cancelled: CompletableFuture's cancel is this)
                    k.made.completeExceptionally(new CancellationException("its make failed"));
                }
            }
            Loan<T> loan = new Loan<>(k, held);
            // one more thing kept: the one unused longest closed where that is past the most kept
            capped();
            return loan;
        }

        /** Under {@link #LOCK}: the made databases of this kind no loan holds, each with when its last loan came back. */
        private void idle(List<Idle> into) {
            for (Kept<T> k : kept.values()) {
                if (k.loans == 0 && k.made.isDone() && !k.made.isCancelled()) {
                    into.add(new Idle(k.idleSince, idleNanos -> closeIfIdle(k, idleNanos)));
                }
            }
        }

        /** {@code k} closed where it is still kept and no loan has held it for {@code idleNanos}; whether it was. Its
         *  close's failure is dropped: the database is forgotten either way, and the next request that needs it makes
         *  it again. */
        private boolean closeIfIdle(Kept<T> k, long idleNanos) {
            LOCK.lock();
            try {
                if (k.loans != 0 || kept.get(k.key) != k || System.nanoTime() - k.idleSince < idleNanos) {
                    return false;
                }
                kept.remove(k.key);
            } finally {
                LOCK.unlock();
            }
            closed(k.made.join());
            return true;
        }

        /** {@code held} closed, its close's failure dropped as one that closed: the product writes no log of its own
         *  (the stderr census is frozen), and the next request that needs it makes it again. */
        private void closed(T held) {
            try {
                close.accept(held);
            } catch (com.legend.error.DataError e) {
                // dropped: see above
            }
        }
    }

    /** A kept database of one kind: its make, the loans out on it (its maker's among them), and when its last loan came
     *  back ({@link System#nanoTime}). */
    private static final class Kept<T> {
        final Databases<T> kind;
        final String key;
        final CompletableFuture<T> made = new CompletableFuture<>();
        /** Guarded by {@link #LOCK}. */
        int loans;
        /** Guarded by {@link #LOCK}. */
        long idleSince = System.nanoTime();

        Kept(Databases<T> kind, String key) {
            this.kind = kind;
            this.key = key;
        }

        /** A loan back; the last one on a database no longer kept (spoiled, or found dead) closes it. */
        void giveBack() {
            boolean closes;
            LOCK.lock();
            try {
                closes = --loans == 0 && kind.kept.get(key) != this && made.isDone()
                        && !made.isCompletedExceptionally();
                if (loans == 0) {
                    idleSince = System.nanoTime();
                }
            } finally {
                LOCK.unlock();
            }
            if (closes) {
                kind.closed(made.join());
            }
        }
    }

    /** A request's loan of a kept database: what is kept, until it is closed (once). */
    static final class Loan<T> implements AutoCloseable {
        private final Kept<T> kept;
        private final T held;
        private final AtomicBoolean out = new AtomicBoolean(true);

        private Loan(Kept<T> kept, T held) {
            this.kept = kept;
            this.held = held;
        }

        T held() {
            return held;
        }

        /** What is kept no longer lent: a request's load on it failed part-way (stopped, or refused), so it may not
         *  hold what its key names (step 3's deferral, a kept database stopped in the middle of a load; fixed
         *  2026-12-13, PR #276's step 6). Closed when its last loan comes back, and made again from its loads by the
         *  next request that needs it. */
        void spoil() {
            LOCK.lock();
            try {
                kept.kind.kept.remove(kept.key, kept);
            } finally {
                LOCK.unlock();
            }
        }

        @Override
        public void close() {
            if (out.compareAndSet(true, false)) {
                kept.giveBack();
            }
        }
    }

    /** Another request's make of {@code k}, waited for: the request's run is asked every {@link #WAIT_MILLIS} whether it
     *  was stopped, and its stop ends the wait (as a wait for a kept file's lock is); null where the make failed and
     *  was forgotten. An interrupt does not end the wait; the thread's interrupt is kept for its caller. */
    private static <T> @com.legend.base.Nullable T awaitMade(Kept<T> k) {
        boolean interrupted = false;
        try {
            for (;;) {
                try {
                    return k.made.get(WAIT_MILLIS, TimeUnit.MILLISECONDS);
                } catch (TimeoutException e) {
                    // still being made: the request's run asked below
                } catch (InterruptedException e) {
                    interrupted = true;
                } catch (CancellationException e) {
                    return null;
                } catch (ExecutionException e) {
                    // a make is completed with what it made or cancelled (made), never with another failure
                    throw new IllegalStateException("a kept database's make completed exceptionally", e.getCause());
                }
                com.legend.base.@com.legend.base.Nullable RunControl control = com.legend.base.RunScope.waitControl();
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

    // ---------------------------------------------------------------------------------------------- the sweep, the count

    /** Something kept that no one uses: when it was last used, and its close where no one has used it for the
     *  nanoseconds given (true where it closed). */
    private record Idle(long since, java.util.function.LongPredicate close) {
    }

    /** Everything kept that no one uses, in-memory databases and files alike. */
    private static List<Idle> idle() {
        List<Idle> idle = new ArrayList<>();
        LOCK.lock();
        try {
            for (Databases<?> kind : KINDS) {
                kind.idle(idle);
            }
        } finally {
            LOCK.unlock();
        }
        for (KeptFile file : FILES.values()) {
            State s = file.state.get();
            Connection holder = s.holder();
            if (holder != null && !s.changing() && s.sessions() == 0 && s.writers() == 0) {
                // closed where this holder is the one gone (a failed close drops it as well: releaseFile)
                idle.add(new Idle(s.idleSince(), idleNanos -> {
                    releaseFile(file, idleNanos);
                    return file.state.get().holder() != holder;
                }));
            }
        }
        return idle;
    }

    /** How many things are kept: the in-memory databases made or being made, and the files with a holder open. */
    static int kept() {
        int count = 0;
        LOCK.lock();
        try {
            for (Databases<?> kind : KINDS) {
                count += kind.kept.size();
            }
        } finally {
            LOCK.unlock();
        }
        for (KeptFile file : FILES.values()) {
            if (file.state.get().holder() != null) {
                count++;
            }
        }
        return count;
    }

    /** While more than {@link Limits#most} things are kept, the one unused longest closed. Where every one is in use,
     *  more stay kept until they are not: a request is never refused for the count (the server's {@code --max-queries}
     *  bounds the requests that hold one). */
    static void capped() {
        int most = LIMITS.get().most();
        while (kept() > most) {
            List<Idle> idle = idle();
            boolean closed = false;
            // the one unused longest first; one taken again meanwhile (it does not close) passed over for the next
            while (!closed && !idle.isEmpty()) {
                int oldest = 0;
                for (int i = 1; i < idle.size(); i++) {
                    if (idle.get(i).since() - idle.get(oldest).since() < 0) {
                        oldest = i;
                    }
                }
                closed = idle.remove(oldest).close().test(0L);
            }
            if (!closed) {
                return;
            }
        }
    }

    /** Closes everything kept that no one has used for {@link Limits#idle}, then what is past {@link Limits#most}: the
     *  sweep's work, and a test's way to run it now. */
    static void sweep() {
        long idleNanos = LIMITS.get().idle().toNanos();
        for (Idle i : idle()) {
            i.close().test(idleNanos);
        }
        capped();
    }

    /** Starts the sweep's one daemon thread at the first thing kept: every {@link #SWEEP}, {@link #sweep}. */
    private static void sweeping() {
        if (SWEEPING.getAndSet(true)) {
            return;
        }
        Thread.ofPlatform().daemon().name("legend-lite keeper").start(() -> {
            for (;;) {
                try {
                    Thread.sleep(SWEEP);
                } catch (InterruptedException e) {
                    return;
                }
                // a holder or a database that failed to close is dropped as one that closed: the product writes no log
                // of its own (the stderr census is frozen), and the next request that needs it opens it anew
                sweep();
            }
        });
    }
}
