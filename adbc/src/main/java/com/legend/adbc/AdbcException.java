// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import com.legend.base.Nullable;

/** What a driver refused or failed: its message verbatim, ADBC's status for it, and the database's own SQLSTATE and
 *  vendor code where the driver gave them ({@code struct AdbcError}). */
public final class AdbcException extends Exception {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final @Nullable String sqlState;
    private final boolean cancelled;

    AdbcException(int status, @Nullable String sqlState, String message) {
        this(status, sqlState, message, false);
    }

    /** {@code cancelled}: whether the caller cancelled what failed. */
    AdbcException(int status, @Nullable String sqlState, String message, boolean cancelled) {
        super(message);
        this.status = cancelled ? Adbc.STATUS_CANCELLED : status;
        this.sqlState = sqlState;
        this.cancelled = cancelled;
    }

    /** ADBC's status ({@code ADBC_STATUS_*}): the same for every driver. */
    public int status() {
        return status;
    }

    /** The database's SQLSTATE, five characters; null where the driver gave none (DuckDB's gives none). */
    public @Nullable String sqlState() {
        return sqlState;
    }

    /** Whether the statement ended because it was cancelled ({@link AdbcStatement#cancel}). */
    public boolean cancelled() {
        return cancelled;
    }

    /** Whether the driver could not reach its database: ADBC's status for a failed input or output, with no SQLSTATE, as
     *  only the database gives one. */
    public boolean unreached() {
        return status == Adbc.STATUS_IO && sqlState == null;
    }

    /** Whether the driver has no such thing as it was asked for: a function or an option it does not offer. */
    public boolean notOffered() {
        return status == Adbc.STATUS_NOT_IMPLEMENTED || status == Adbc.STATUS_NOT_FOUND;
    }
}
