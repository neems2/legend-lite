// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ConnectionSpecification;

import java.sql.Connection;
import java.sql.SQLException;

/** DuckDB's sessions: a file or an in-memory database, which lives exactly as long as its one connection
 *  ({@link Sessions.Opening.Held}). Read through DuckDB's C library ({@code //duckdb}, the serving path's step 8,
 *  docs/records/serving-path-2026-12-11/PLAN.md D16), never its JDBC driver: a session is the binding's connection
 *  ({@link Sessions#owned(com.legend.duckdb.DuckConnection)}), a file is opened by its path, and the library is loaded
 *  once, from the file the property {@value #LIBRARY} names (the server's {@code --duckdb-library} sets it). */
final class DuckDbConnector implements DatabaseConnector {

    static final DuckDbConnector INSTANCE = new DuckDbConnector();

    /** The property naming DuckDB's library file ({@code libduckdb_java.so} and its kin, //duckdb:library). */
    static final String LIBRARY = "legend.duckdb.library";

    private DuckDbConnector() {
    }

    @Override
    public DatabaseType type() {
        return DatabaseType.DuckDB;
    }

    @Override
    public String jdbcProduct() {
        return "DuckDB";
    }

    @Override
    public Sessions.Opening opening(com.legend.executionplan.Connection def) {
        if (def.specification() instanceof ConnectionSpecification.LocalFile(String path)) {
            return new Sessions.Opening.Url(path);
        }
        if (def.specification() instanceof ConnectionSpecification.InMemory) {
            return new Sessions.Opening.Held(this);
        }
        return DatabaseConnector.refused(def);
    }

    /** {@inheritDoc} Yes (the serving path's D27, ruled 2026-12-13): a DuckDB file opened and closed once a request
     *  could refuse a short query where requests overlapped ("Unique file handle conflict", HOMEWORK.md 15 (c)); held,
     *  it never did. */
    @Override
    public boolean keepsFiles() {
        return true;
    }

    /** {@inheritDoc} DuckDB's {@code access_mode}: {@code READ_ONLY} lets another program read the file while it is
     *  kept, and none write it; {@code READ_WRITE} lets no other program open it. The driver refuses a connection whose
     *  mode is not its database's (HOMEWORK.md 23). */
    @Override
    public java.util.Map<String, String> keptFileAccess(boolean writable) {
        library();   // asked as a kept file is opened: its library loaded first
        return java.util.Map.of("access_mode", writable ? "READ_WRITE" : "READ_ONLY");
    }

    /** DuckDB's library loaded, once a process: the file {@value #LIBRARY} names; refused by name where none is
     *  named (a product reads DuckDB through no other library). */
    static void library() {
        if (com.legend.duckdb.Duck.loaded()) {
            return;
        }
        String file = System.getProperty(LIBRARY);
        if (file == null || file.isBlank()) {
            throw new com.legend.error.NotImplementedException("DuckDB's library is not given: name it with -D"
                    + LIBRARY + "=FILE (the server's --duckdb-library), "
                    + com.legend.duckdb.DuckLibrary.resourceName() + " from DuckDB's release");
        }
        try {
            com.legend.duckdb.DuckLibrary.load(java.nio.file.Path.of(file));
        } catch (java.io.IOException | IllegalArgumentException e) {
            throw new com.legend.error.NotImplementedException("DuckDB's library " + file + " is not loaded: "
                    + e.getMessage());
        }
    }

    @Override
    public boolean inProcess() {
        return true;
    }

    /** {@inheritDoc} Refused: DuckDB's private instance is a session through its C library ({@link #privateSession}),
     *  never a JDBC connection. */
    @Override
    public Connection openPrivate(com.legend.executionplan.ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings) throws SQLException {
        throw new IllegalStateException("DuckDB's private instance is a session read through its C library"
                + " (privateSession), never a JDBC connection");
    }

    /** {@inheritDoc} An in-memory DuckDB through its C library, its one connection the session's: the database lives
     *  exactly as long as that connection. */
    @Override
    public Sessions.Session privateSession(com.legend.executionplan.ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings) {
        DatabaseConnector.noSettings(type(), settings);
        library();
        // a budget per engine (the serving path's step 6): its share of the machine's memory where the server shares
        // it, and a folder of its own to spill to past it; its threads the database's own (the machine's cores:
        // measured 2026-12-13, a heavy query 1.4 to 3.4 times faster on 4 than on 1, and 64 idle engines' threads 33 MB)
        java.util.Map<String, String> budget = new java.util.LinkedHashMap<>();
        budget.put("temp_directory", Keeper.spillFolder());
        long memory = Keeper.engineMemory();
        if (memory > 0) {
            budget.put("memory_limit", memory + "B");
        }
        try (com.legend.duckdb.DuckDatabase database = com.legend.duckdb.DuckDatabase.memory(budget)) {
            // the opening let go at once: the engine lives as long as its one connection
            return Sessions.owned(database.connect());
        } catch (com.legend.duckdb.DuckException e) {
            throw RaisedErrors.connectionError(e);
        }
    }

    @Override
    public String storelessDeclaration() {
        return "specification: DuckDB { };\n  auth: Test";
    }

    /** {@inheritDoc} Yes: DuckDB aborts the whole transaction on a failed statement and refuses every statement after it until a rollback (measured: "Current transaction is aborted (please ROLLBACK)"). */
    @Override
    public boolean abortsTransactionOnError() {
        return true;
    }

    /** {@inheritDoc} Yes: its driver takes autocommit off, a commit and a rollback. */
    @Override
    public boolean takesTransactions() {
        return true;
    }

    /** {@inheritDoc} The dialect's {@code jsonSpellsNonFiniteNumbers} until D72 (2026-10-30), carried: Yes: DuckDB's JSON writes a double that is not finite as {@code NaN}, {@code Infinity} or
     *  {@code -Infinity} (a float divided by a zero inside a list; the Cypher TCK's ordered values of every type). */
    @Override
    public DatabaseConnector.Decoding decoding() {
        return new DatabaseConnector.Decoding(true, false, false, true, true);
    }

    /** {@inheritDoc} 0: no fetch size is asked of DuckDB: its session streams every answer a chunk at a time through
     *  its C library (the serving path's step 8; D28 of docs/records/serving-path-2026-12-11/PLAN.md). */
    @Override
    public int fetchRows() {
        return 0;
    }

    /** {@inheritDoc} No: it asks no fetch size ({@link #fetchRows}): DuckDB's stream needs no transaction. */
    @Override
    public boolean fetchesInTransaction() {
        return false;
    }
}
