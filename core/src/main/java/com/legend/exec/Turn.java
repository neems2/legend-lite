// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.Nullable;
import com.legend.base.RunControl;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * One request's turn at a time on a kept session ({@link Sessions#locked}) or on the system catalog
 * ({@code SystemDatabase}): the requests served in the order they asked, each wait stopped with its run.
 *
 * <p>A {@code lock()} (a non-fair one, which lets an arriving thread go before those queued) nothing stopped; a loop of
 * timed {@code tryLock}s stopped it and lost the order, each waiter that timed out joining the queue again at its end
 * (PR #276's round 11 audit, must-fix 1 and should-fix 1, 2026-12-13: six requests 20 ms apart, each holding 300 ms,
 * served as [2,3,4,1,0,5]). Here a waiter keeps its place while it reads its run's control every {@link #WAIT_MILLIS};
 * a stopped waiter leaves its place and the next is served. A thread holding the turn takes it again at once (a
 * request's nested views of its own session). An interrupt does not end a wait, as it did not end the {@code lock()}
 * this replaces; the thread's interrupt is kept.
 */
final class Turn {

    /** How often a waiter reads its run's control. */
    private static final long WAIT_MILLIS = 100;

    private final ReentrantLock guard = new ReentrantLock();
    private final Condition changed = guard.newCondition();
    /** The waiters, in the order they asked. Guarded by {@link #guard}. */
    private final ArrayDeque<Thread> waiting = new ArrayDeque<>();
    /** The thread whose turn it is, or null. Guarded by {@link #guard}. */
    private @Nullable Thread holder;
    /** How many times {@link #holder} took it without giving it back. Guarded by {@link #guard}. */
    private int holds;

    /**
     * The turn taken by this thread: at once where it holds it already, else after every thread that asked before it.
     * {@code control} (the request's: {@code RunScope.waitControl}) is read every {@link #WAIT_MILLIS} while it waits,
     * and its stop ({@link RunControl.Stopped}) ends the wait, the place given up; null where nothing stops the wait.
     * The wait has no other bound.
     */
    void take(@Nullable RunControl control) {
        take(control, null);
    }

    /**
     * {@link #take(RunControl)}, the wait bounded by {@code busy} where it is given: a thread not served within it gives
     * up its place and is refused ({@link com.legend.error.Busy}, the serving path's D13: a request finding its kept
     * database in another's use is told to come back, not held), the client told to ask again after the same time.
     */
    void take(@Nullable RunControl control, java.time.@Nullable Duration busy) {
        Thread me = Thread.currentThread();
        boolean interrupted = false;
        long until = busy == null ? 0L : System.nanoTime() + busy.toNanos();
        guard.lock();
        try {
            if (holder == me) {
                holds++;
                return;
            }
            waiting.addLast(me);
            boolean served = false;
            try {
                while (holder != null || waiting.peekFirst() != me) {
                    long wait = TimeUnit.MILLISECONDS.toNanos(WAIT_MILLIS);
                    if (busy != null) {
                        long left = until - System.nanoTime();
                        if (left <= 0) {
                            throw new com.legend.error.Busy("the database this request reads is in another request's"
                                    + " use, and was not free within " + busy.toMillis() + " ms: ask again", busy);
                        }
                        if (left < wait) {
                            wait = left;   // to the end of the wait, not past it
                        }
                    }
                    try {
                        changed.awaitNanos(wait);
                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                    if (control != null) {
                        control.check();
                    }
                }
                waiting.removeFirst();
                holder = me;
                holds = 1;
                served = true;
            } finally {
                if (!served) {
                    // stopped while waiting: its place given up, and the next waiter may now be first
                    waiting.remove(me);
                    changed.signalAll();
                }
            }
        } finally {
            guard.unlock();
            if (interrupted) {
                me.interrupt();
            }
        }
    }

    /** The turn given back by the thread holding it, once for each {@link #take}; the next waiter is served after the
     *  last. Refused for a thread that does not hold it. */
    void give() {
        guard.lock();
        try {
            if (holder != Thread.currentThread()) {
                throw new IllegalStateException("a turn given back by a thread that does not hold it");
            }
            if (--holds == 0) {
                holder = null;
                changed.signalAll();
            }
        } finally {
            guard.unlock();
        }
    }

    /** Whether this thread holds the turn. */
    boolean heldByCurrentThread() {
        guard.lock();
        try {
            return holder == Thread.currentThread();
        } finally {
            guard.unlock();
        }
    }
}
