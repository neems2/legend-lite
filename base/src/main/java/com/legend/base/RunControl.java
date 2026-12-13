package com.legend.base;

/**
 * A RUN'S CONTROL (the serving path's step 3, 2026-12-12; docs/designs/2026-12-11-serving-path.md, D7 and D21 of its
 * plan, docs/records/serving-path-2026-12-11/PLAN.md): what a run's caller hands its entry beside its data, so that the
 * run can be told to stop, with the reason, by a thread that is not the run's: the transport's when the run's deadline
 * passes, when its client is gone, or when the server stops. It is data the caller sets and the run reads; it decides
 * no value.
 *
 * <p><b>The second thread only signals</b> (D21, the user's to rule: against the plan-and-result model's Q4, "one
 * thread of control", and outside {@link RunScope}'s rule 3, a thread's own scope). {@link #stop} carries no row and
 * sends no statement: it marks the run stopped and calls each {@link Cancel} the run's thread registered for the
 * statements it has open ({@link #watch}), which only signal the driver (JDBC's {@code Statement.cancel}). The run's
 * own thread still does every read and write: it reads the mark between rows ({@link #check}), so a read the driver's
 * cancel does not end (PostgreSQL's by cursor, between two fetches: the plan's homework, HOMEWORK.md 18) ends at the
 * next row, and a failure it meets once stopped is the stop's ({@link #stoppedBy}): why a run stopped comes from its
 * control, never from the failure (a driver's cancel and its timeout fail alike).
 *
 * <p>A run nobody can stop is given {@link #none()}: a run outside a server (a test, the library's door), whose
 * caller holds no other thread that could stop it.
 *
 * <p>JDK-only, as base is, and within what the WebAssembly planner's class library has (no planner path reaches it).
 */
public final class RunControl {

    /** Why a run was stopped. */
    public enum Reason {
        /** Its deadline passed ({@code --run-deadline}): the answer was not whole by then. */
        DEADLINE("it ran past its deadline"),
        /** The server is stopping, and its wait for the requests inside ran out ({@code --stop-wait}). */
        STOPPING("the server is stopping"),
        /** Its client is gone: the connection was closed before the answer was whole. */
        GONE("its client is gone");

        private final String said;

        Reason(String said) {
            this.said = said;
        }

        /** The reason in words: "it ran past its deadline". */
        public String said() {
            return said;
        }
    }

    /** What signals the driver to stop the statement the run's thread has open: called once, from the stopping
     *  thread. */
    @FunctionalInterface
    public interface Cancel {
        void cancel() throws Exception;
    }

    /** A statement's registration ({@link #watch}), ended when the statement closes. */
    public interface Watch extends AutoCloseable {
        @Override
        void close();
    }

    /** A run stopped by its control: the reason, and the failure the run met where it met one. */
    public static final class Stopped extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final Reason reason;

        Stopped(Reason reason, @Nullable Throwable met) {
            super("the run was stopped: " + reason.said(), met);
            this.reason = reason;
        }

        public Reason reason() {
            return reason;
        }
    }

    private static final Watch UNWATCHED = () -> { };

    private final boolean stoppable;
    /** Read on the run's thread between rows: the one field it reads with no lock. */
    private volatile @Nullable Reason reason;
    /** The cancels of the run's open statements, in the order they opened (one, unless a statement is sent while
     *  another's rows are read); guarded by this. */
    private final java.util.ArrayList<Cancel> open = new java.util.ArrayList<>(2);
    /** A cancel that failed, kept for the run's stop to carry; guarded by this. */
    private @Nullable Exception cancelFailed;

    private RunControl(boolean stoppable) {
        this.stoppable = stoppable;
    }

    /** A control its caller can stop ({@link #stop}). */
    public static RunControl stoppable() {
        return new RunControl(true);
    }

    /** The control of a run nobody stops: {@link #stop} on it is refused, and it holds no lock. A new one each time,
     *  so that no control is shared static state. */
    public static RunControl none() {
        return new RunControl(false);
    }

    /**
     * Tells the run to stop, for {@code why}: from any thread, once (a second stop is a no-op: the first reason is
     * the run's). The run's open statements, where it has any, are cancelled here, the last opened first; a cancel
     * that fails is kept, and the run still stops at its next row or its next statement.
     */
    public void stop(Reason why) {
        if (!stoppable) {
            throw new IllegalStateException("a run nobody stops was told to stop: " + why.said());
        }
        synchronized (this) {
            if (reason != null) {
                return;
            }
            reason = why;
            // under the lock, so no statement is closed while it is cancelled (its watch's close waits)
            for (int i = open.size() - 1; i >= 0; i--) {
                try {
                    open.get(i).cancel();
                } catch (Exception failed) {
                    if (cancelFailed == null) {
                        cancelFailed = failed;
                    } else {
                        cancelFailed.addSuppressed(failed);
                    }
                }
            }
        }
    }

    /** Why the run was stopped, or null while it was not. */
    public @Nullable Reason reason() {
        return reason;
    }

    /**
     * The run's thread opens a statement: {@code cancel} is what a stop calls while it is open. Refused by the run's
     * stop ({@link Stopped}) where the run was stopped already: a stopped run sends no further statement.
     */
    public Watch watch(Cancel cancel) {
        if (!stoppable) {
            return UNWATCHED;
        }
        synchronized (this) {
            if (reason != null) {
                throw stopped(null);
            }
            open.add(cancel);
        }
        return () -> {
            synchronized (this) {
                open.remove(cancel);
            }
        };
    }

    /** The run's thread, between rows: its stop ({@link Stopped}) once it was told to stop. */
    public void check() {
        if (reason != null) {
            throw stopped(null);
        }
    }

    /**
     * {@code met}, a failure the run's thread met, as the run's stop where the run was stopped ({@link Stopped},
     * {@code met} its cause), or null where it was not: the stop is why the run ended, whatever the driver said.
     */
    public @Nullable Stopped stoppedBy(Throwable met) {
        if (met instanceof Stopped already) {
            return already;
        }
        return reason == null ? null : stopped(met);
    }

    private Stopped stopped(@Nullable Throwable met) {
        Reason why = java.util.Objects.requireNonNull(reason, "stopped with no reason");
        Stopped s = new Stopped(why, met);
        Exception failed;
        synchronized (this) {
            failed = cancelFailed;
        }
        if (failed != null) {
            s.addSuppressed(failed);
        }
        return s;
    }
}
