// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.RunControl;
import com.legend.base.RunScope;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A request's turn on a kept session ({@link Sessions#locked}): one request at a time, and a request waiting for its
 *  turn is stopped with its run. The wait was a {@code lock()} no deadline stopped, found by the serving path's D13
 *  measure (2026-12-13, {@code HOMEWORK.md} 27); the user's ruling on the connection's timeout bounds the whole run. */
class KeptSessionTurnTest {

    @Test
    void aRequestWaitingForItsTurnIsStoppedWithItsRun_andTheTurnIsTheNextRequestsOnceLetGo() throws Exception {
        try (Connection c = TestBackends.platform().open()) {
            Sessions.Session owner = Sessions.owned(c);
            RunControl control = new RunControl();
            CompletableFuture<Throwable> waiting;
            try (Sessions.Session turn = Sessions.locked(owner)) {
                try (Sessions.Session nested = Sessions.locked(owner)) {
                    // reentrant: the request's own nested view waits on nothing
                }
                waiting = CompletableFuture.supplyAsync(() -> {
                    try (var serving = RunScope.serving(control); Sessions.Session t = Sessions.locked(owner)) {
                        return null;
                    } catch (Throwable t) {
                        return t;
                    }
                });
                Thread.sleep(200);
                assertFalse(waiting.isDone(), "the second request waits for the first's turn");
                control.stop(RunControl.Reason.DEADLINE);
                Throwable stopped = waiting.get(10, TimeUnit.SECONDS);
                assertTrue(stopped instanceof RunControl.Stopped s && s.reason() == RunControl.Reason.DEADLINE,
                        String.valueOf(stopped));
            }
            CompletableFuture<Throwable> next = CompletableFuture.supplyAsync(() -> {
                try (Sessions.Session t = Sessions.locked(owner)) {
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });
            assertNull(next.get(10, TimeUnit.SECONDS), "the turn is the next request's once the first let it go");
        }
    }
}
