// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.exec.AdbcTestSessions;
import com.legend.exec.Sessions;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** {@link TestSessions}' acts on a session read through ADBC, the same for every database: what a database adds is how it
 *  writes a cell's text ({@link #asTexts}, {@link #refereeTexts}). */
abstract class AdbcActs implements TestBackend.OwnSessions {

    @Override
    public final boolean isOne(Sessions.Session session) {
        return AdbcTestSessions.isOne(session);
    }

    @Override
    public final Sessions.Session recording(Sessions.Session session, List<String> into, boolean owning) {
        return AdbcTestSessions.watching(session, new AdbcTestSessions.Watch() {
            @Override
            public void sent(String text) {
                into.add(text);
            }

            @Override
            public void fetched(int rows) {
            }
        }, owning);
    }

    @Override
    public final Sessions.Session countingRows(Sessions.Session session, AtomicInteger fetched) {
        return AdbcTestSessions.watching(session, new AdbcTestSessions.Watch() {
            @Override
            public void sent(String text) {
            }

            @Override
            public void fetched(int rows) {
                fetched.addAndGet(rows);
            }
        }, false);
    }

    @Override
    public final void begin(Sessions.Session session) {
        AdbcTestSessions.begin(session);
    }

    @Override
    public final void rollback(Sessions.Session session) {
        AdbcTestSessions.rollback(session);
    }

    @Override
    public final void commit(Sessions.Session session) {
        AdbcTestSessions.commit(session);
    }

    @Override
    public final boolean transactionOpen(Sessions.Session session) {
        return AdbcTestSessions.transactionOpen(session);
    }
}
