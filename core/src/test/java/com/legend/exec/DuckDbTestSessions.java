// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcResult;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowChunk;

import java.util.List;

/**
 * THE SESSIONS THE TESTS OPEN ON DUCKDB (the serving path's phase 6, 2026-12-15; through ADBC since 2026-12-20): on a
 * database in memory, or a file's. What a test does on one -- record what a run sends, count the rows it fetches, hold a
 * case's transaction -- is every such session's, whatever its database ({@link AdbcTestSessions}).
 */
public final class DuckDbTestSessions {

    private DuckDbTestSessions() {
    }

    /** A DuckDB database in memory, opened as the connector opens one, with {@code settings}. */
    public static AdbcDatabase memory(java.util.Map<String, String> settings) {
        return DuckDbConnector.database(settings);
    }

    /** A session on {@code connection}, which it closes, and then {@code beneath} (null: nothing); its database reads a
     *  load's file from {@code folder} alone, where one is given. */
    public static Sessions.Session owned(AdbcConnection connection, AdbcTestSessions.@com.legend.base.Nullable Beneath beneath,
            Sessions.@com.legend.base.Nullable FileFolder folder) {
        return AdbcSessions.owned(connection, beneath == null ? null : beneath::close, DuckDbRoute.INSTANCE, folder);
    }

    /** A session on the file {@code path}, in no mode asked for (DuckDB's default), on the process's one engine on it;
     *  its holder let go with it. Refused where the file is open in a mode. */
    public static Sessions.Session file(String path) {
        Keeper.Holder holder = DuckDbConnector.file(path, "AUTOMATIC");
        try {
            return owned(java.util.Objects.requireNonNull(AdbcSessions.adbcOf(holder.connect())), holder::close, null);
        } catch (RuntimeException e) {
            holder.close();
            throw e;
        }
    }

    /** {@code sql}, a harness's own statement, run on {@code c}; its rows' texts ({@code CAST(... AS VARCHAR)}'s, or a
     *  text column's) where it answers text. */
    public static List<List<String>> run(AdbcConnection c, String sql) throws AdbcException {
        List<List<String>> rows = new java.util.ArrayList<>();
        try (AdbcStatement st = c.statement()) {
            st.sql(sql);
            try (AdbcResult answer = st.query()) {
                for (ArrowChunk next; (next = answer.next()) != null; ) {
                    try (ArrowChunk chunk = next) {
                        for (int r = 0; r < chunk.size(); r++) {
                            List<String> row = new java.util.ArrayList<>();
                            for (int i = 0; i < answer.fields().size(); i++) {
                                row.add(ArrowDecode.text(new ArrowDecode.Node(chunk.column(i), DuckDbRoute.INSTANCE), r));
                            }
                            rows.add(java.util.Collections.unmodifiableList(row));
                        }
                    }
                }
            }
        }
        return java.util.Collections.unmodifiableList(rows);
    }
}
