// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.RunControl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * A RUN'S CONTROL, ITS CONTRACT (the serving path's step 3; D7 and D21 of its plan,
 * docs/records/serving-path-2026-12-11/PLAN.md, the user's to rule): a stop cancels the statements open then and
 * refuses any after; the run's thread reads the mark between rows; a failure met once stopped is the stop's, with the
 * reason the first stop gave; a run nobody stops cannot be told to.
 */
final class RunControlTest {

    @Test
    @DisplayName("a stop cancels the open statements, the last opened first, and the first reason is the run's")
    void aStopCancelsWhatIsOpen() {
        RunControl control = RunControl.stoppable();
        List<String> cancelled = new ArrayList<>();
        RunControl.Watch first = control.watch(() -> cancelled.add("first"));
        RunControl.Watch second = control.watch(() -> cancelled.add("second"));
        RunControl.Watch closed = control.watch(() -> cancelled.add("closed"));
        closed.close();
        control.stop(RunControl.Reason.DEADLINE);
        control.stop(RunControl.Reason.GONE);
        assertEquals(List.of("second", "first"), cancelled);
        assertSame(RunControl.Reason.DEADLINE, control.reason());
        first.close();
        second.close();
    }

    @Test
    @DisplayName("once stopped, a run opens no statement and stops at its next row")
    void aStoppedRunGoesNoFurther() {
        RunControl control = RunControl.stoppable();
        control.check();
        control.stop(RunControl.Reason.STOPPING);
        RunControl.Stopped refused = assertThrows(RunControl.Stopped.class, () -> control.watch(() -> { }));
        assertSame(RunControl.Reason.STOPPING, refused.reason());
        RunControl.Stopped atRow = assertThrows(RunControl.Stopped.class, control::check);
        assertEquals("the run was stopped: the server is stopping", atRow.getMessage());
    }

    @Test
    @DisplayName("a failure met once stopped is the stop's, the failure its cause, a cancel's failure kept")
    void aFailureOnceStoppedIsTheStops() {
        RunControl control = RunControl.stoppable();
        IllegalStateException met = new IllegalStateException("the driver's own words");
        assertNull(control.stoppedBy(met), "a run not stopped keeps its own failure");
        IllegalArgumentException cancelFailed = new IllegalArgumentException("the cancel failed");
        control.watch(() -> {
            throw cancelFailed;
        });
        control.stop(RunControl.Reason.GONE);
        RunControl.Stopped stopped = control.stoppedBy(met);
        assertSame(RunControl.Reason.GONE, stopped.reason());
        assertSame(met, stopped.getCause());
        assertEquals(List.of(cancelFailed), List.of(stopped.getSuppressed()));
        assertSame(stopped, control.stoppedBy(stopped), "a stop met again is the same stop");
    }

    @Test
    @DisplayName("a run nobody stops cannot be told to, and its statements are not watched")
    void aRunNobodyStops() {
        RunControl none = RunControl.none();
        none.watch(() -> {
            throw new AssertionError("a run nobody stops is never cancelled");
        }).close();
        none.check();
        assertThrows(IllegalStateException.class, () -> none.stop(RunControl.Reason.DEADLINE));
        assertNull(none.reason());
    }
}
