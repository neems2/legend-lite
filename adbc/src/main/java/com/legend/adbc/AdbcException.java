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

    AdbcException(int status, @Nullable String sqlState, String message) {
        super(message);
        this.status = status;
        this.sqlState = sqlState;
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
        return status == Adbc.STATUS_CANCELLED;
    }
}
