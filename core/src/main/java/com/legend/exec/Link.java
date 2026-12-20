// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.executionplan.PlannedSql;

import java.util.List;

/**
 * A CONNECTION TO A SERVER DATABASE, however the database is read (2026-12-20; until then a pool held
 * {@code java.sql.Connection}, so a database read another way could not be pooled): what {@link Keeper}'s pool keeps
 * between requests and {@link Sessions} makes a session over. Its connector opens it
 * ({@link DatabaseConnector#connect}): JDBC's, by default ({@code Sessions.jdbc}), or one through the database's ADBC
 * driver ({@link AdbcConnector}). A failure of any act is a {@link com.legend.error.DataError}.
 */
interface Link {

    /** A session over it for one request, its state its own: closing the session closes nothing. */
    Sessions.Session lent();

    /** A session that owns it: closing the session closes it. */
    Sessions.Session owned();

    /** Its setup, as it is opened: {@code opening}, its target's session statements, outside any transaction, so they
     *  hold for its life. */
    void setUp(List<PlannedSql> opening);

    /** Whether its database still answers: an ask that may cost a round trip. */
    boolean alive();

    /** An open transaction rolled back and each statement its own again; nothing else is sent. */
    void endTransaction();

    /** Closed; a failure is the caller's to drop. */
    void close();
}
