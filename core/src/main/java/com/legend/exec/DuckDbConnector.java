// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.executionplan.DatabaseType;
import com.legend.executionplan.ConnectionSpecification;

import java.sql.Connection;
import java.sql.SQLException;

/** DuckDB's sessions: a file or an in-memory database, which lives exactly as long as its one connection
 *  ({@link Sessions.Opening.Held}). Read through ADBC (2026-12-20; until then through DuckDB's own C interface, its
 *  private vector layout decoded by a class of its own), whose driver is DuckDB's library itself: what DuckDB adds to
 *  the one route of every database is {@link DuckDbRoute}. The library is loaded once, from the file the property
 *  {@value #LIBRARY} names (the server's {@code --duckdb-library} sets it), else the one beside the jar this class is
 *  in (D18: never unpacked from a jar). */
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

    /** DuckDB's four timestamp types, each its own unit (a result column's type named as the engine names it). */
    @Override
    public com.legend.result.Batch.@com.legend.base.Nullable Unit timestampUnit(String typeName) {
        return switch (typeName) {
            case "TIMESTAMP" -> com.legend.result.Batch.Unit.MICROSECOND;
            case "TIMESTAMP_NS" -> com.legend.result.Batch.Unit.NANOSECOND;
            case "TIMESTAMP_MS" -> com.legend.result.Batch.Unit.MILLISECOND;
            case "TIMESTAMP_S" -> com.legend.result.Batch.Unit.SECOND;
            default -> null;
        };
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

    /** {@inheritDoc} The file opened in DuckDB's {@code access_mode}: {@code READ_ONLY}
     *  lets another program read the file while it is kept, and none write it; {@code READ_WRITE} lets no other program
     *  open it. DuckDB refuses a second opening of a file in a mode other than the first's (HOMEWORK.md 23). */
    @Override
    public Keeper.Holder keepFile(String path, boolean writable) {
        return Files.open(path, writable ? "READ_WRITE" : "READ_ONLY");
    }

    /**
     * THE PROCESS'S ONE ENGINE ON EACH FILE. DuckDB's ADBC driver opens a file anew each time it is asked, and two
     * engines on one file in one process are not kept apart by DuckDB's lock on it, which is the process's: so an
     * opening of a file open already shares its engine, however either path is spelled, and one in another mode is
     * refused, as DuckDB's own instance cache refused it. The engine ends with its last holder.
     */
    static final class Files implements Keeper.Holder {
        private static final java.util.Map<java.nio.file.Path, Files> OPEN = new java.util.HashMap<>();

        private final java.nio.file.Path file;
        private final String mode;
        private final com.legend.adbc.AdbcDatabase database;
        private int holders;

        private Files(java.nio.file.Path file, String mode, com.legend.adbc.AdbcDatabase database) {
            this.file = file;
            this.mode = mode;
            this.database = database;
        }

        /** {@code path}'s engine in {@code mode}, a holder more on it. */
        static Keeper.Holder open(String path, String mode) {
            synchronized (OPEN) {
                java.nio.file.Path file = real(java.nio.file.Path.of(path));
                Files held = OPEN.get(file);
                if (held != null && !held.mode.equals(mode)) {
                    throw new com.legend.error.DataError("DuckDB's file " + path + " is open in this process "
                            + held.mode + ", and is asked for " + mode + ": one file is open in one mode");
                }
                if (held == null) {
                    held = new Files(file, mode, database(java.util.Map.of("path", path, "access_mode", mode)));
                    OPEN.put(file, held);
                }
                held.holders++;
                return held;
            }
        }

        /** The file itself, whichever way its path is written: a file not made yet is its folder's. */
        private static java.nio.file.Path real(java.nio.file.Path path) {
            try {
                return path.toRealPath();
            } catch (java.io.IOException notThere) {
                java.nio.file.Path whole = path.toAbsolutePath().normalize();
                java.nio.file.Path folder = whole.getParent();
                java.nio.file.Path name = whole.getFileName();
                try {
                    return folder == null || name == null ? whole : folder.toRealPath().resolve(name);
                } catch (java.io.IOException noFolder) {
                    return whole;   // the opening refuses it
                }
            }
        }

        @Override
        public Sessions.Session connect() {
            return AdbcSessions.on(database, DuckDbRoute.INSTANCE);
        }

        @Override
        public void close() {
            synchronized (OPEN) {
                if (--holders > 0) {
                    return;
                }
                OPEN.remove(file, this);
                try {
                    database.close();
                } catch (com.legend.adbc.AdbcException | IllegalStateException e) {
                    throw new com.legend.error.DataError("DuckDB's database file did not close: " + e.getMessage(), e);
                }
            }
        }
    }

    /** A DuckDB database opened with {@code settings} (its {@code path}, else one in memory, and DuckDB's own
     *  settings), every type of a column kept what it is ({@link DuckDbRoute#LOSSLESS}). */
    static com.legend.adbc.AdbcDatabase database(java.util.Map<String, String> settings) {
        java.util.Map<String, String> options = new java.util.LinkedHashMap<>(settings);
        options.put(DuckDbRoute.LOSSLESS, "true");
        try {
            return driver().open(options);
        } catch (com.legend.adbc.AdbcException e) {
            throw AdbcSessions.connectionError(e);
        }
    }

    /** Each library file loaded, as the driver it is: one a process, in the end. */
    private static final java.util.Map<java.nio.file.Path, com.legend.adbc.AdbcDriver> DRIVERS = new java.util.HashMap<>();

    /** DuckDB's library as the ADBC driver it is, loaded once a process: the file {@value #LIBRARY} names, else the one
     *  beside this class's jar under its platform's name (D18: the server's jar ships with it beside it); refused by
     *  name where there is neither (a product reads DuckDB through no other library). */
    private static synchronized com.legend.adbc.AdbcDriver driver() {
        String file = System.getProperty(LIBRARY);
        java.nio.file.Path path = file == null || file.strip().isEmpty()
                ? besideTheJar()
                : java.nio.file.Path.of(file).toAbsolutePath();   // a relative name, against the working folder
        if (path == null) {
            throw new com.legend.error.NotImplementedException("DuckDB's library is not given: put " + libraryName()
                    + " (the native library DuckDB's JDBC jar carries) beside the server's jar, or name it with"
                    + " --duckdb-library FILE (-D" + LIBRARY + "=FILE)");
        }
        com.legend.adbc.AdbcDriver loaded = DRIVERS.get(path);
        if (loaded != null) {
            return loaded;
        }
        try {
            loaded = com.legend.adbc.AdbcDriver.load(path, DuckDbRoute.ENTRY_POINT);
        } catch (com.legend.adbc.AdbcException | IllegalArgumentException e) {
            throw new com.legend.error.NotImplementedException("DuckDB's library " + path + " is not loaded: "
                    + e.getMessage());
        }
        DRIVERS.put(path, loaded);
        return loaded;
    }

    /** The name DuckDB's JDBC jar gives its library on this platform (//duckdb:library's file). */
    private static String libraryName() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(java.util.Locale.ROOT);
        String chip = arch.equals("aarch64") || arch.equals("arm64") ? "arm64" : "amd64";
        if (os.contains("mac")) {
            return "libduckdb_java.so_osx_universal";
        }
        if (os.contains("linux")) {
            return "libduckdb_java.so_linux_" + chip;
        }
        if (os.contains("windows")) {
            return "libduckdb_java.so_windows_amd64";
        }
        throw new com.legend.error.NotImplementedException("DuckDB has no library for " + os + "/" + arch);
    }

    /** The library beside the jar this class was loaded from, under its platform's name; null where there is none (a
     *  class loaded from a folder, as a test's are, or a jar with no library beside it). */
    private static java.nio.file.@com.legend.base.Nullable Path besideTheJar() {
        java.security.CodeSource source = DuckDbConnector.class.getProtectionDomain().getCodeSource();
        if (source == null || !"file".equals(source.getLocation().getProtocol())) {
            return null;
        }
        java.nio.file.Path jar;
        try {
            jar = java.nio.file.Path.of(source.getLocation().toURI());
        } catch (java.net.URISyntaxException e) {
            return null;
        }
        java.nio.file.Path folder = jar.getParent();
        if (folder == null || !java.nio.file.Files.isRegularFile(jar)) {
            return null;
        }
        java.nio.file.Path beside = folder.resolve(libraryName());
        return java.nio.file.Files.isRegularFile(beside) ? beside : null;
    }

    @Override
    public boolean inProcess() {
        return true;
    }

    /** {@inheritDoc} Refused: DuckDB's private instance is a session through ADBC ({@link #privateSession}),
     *  never a JDBC connection. */
    @Override
    public Connection openPrivate(com.legend.executionplan.ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings) throws SQLException {
        throw new IllegalStateException("DuckDB's private instance is a session read through ADBC"
                + " (privateSession), never a JDBC connection");
    }

    /** {@inheritDoc} An in-memory DuckDB, its one connection the session's: the database lives exactly as long as
     *  that connection. */
    @Override
    public Sessions.Session privateSession(com.legend.executionplan.ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings) {
        DatabaseConnector.noSettings(type(), settings);
        // a budget per engine (the serving path's step 6): its share of the machine's memory where the server shares
        // it, and a folder of its own to spill to past it; its threads the database's own (the machine's cores:
        // measured 2026-12-13, a heavy query 1.4 to 3.4 times faster on 4 than on 1, and 64 idle engines' threads 33 MB)
        java.util.Map<String, String> budget = new java.util.LinkedHashMap<>();
        budget.put("temp_directory", Keeper.spillFolder());
        long memory = Keeper.engineMemory();
        if (memory > 0) {
            budget.put("memory_limit", memory + "B");
        }
        return AdbcSessions.alone(database(budget), DuckDbRoute.INSTANCE, null);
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
        return new DatabaseConnector.Decoding(true, false, false, true, false, true);
    }

    /** {@inheritDoc} 0: no fetch size is asked of DuckDB: its session streams every answer a chunk at a time (the
     *  serving path's phase 6). */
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
