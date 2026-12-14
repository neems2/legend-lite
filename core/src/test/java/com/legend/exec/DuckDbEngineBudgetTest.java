// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A BUDGET PER ENGINE (the serving path's step 6): an in-process DuckDB opened with its share of the machine's memory
 * where the server shares it ({@code --max-queries} ways), the database's own default where nothing does (a test), and
 * a folder of its own to spill to, so a load past its memory spills and does not fail (measured 2026-12-13: with no
 * folder, "Out of Memory Error").
 */
class DuckDbEngineBudgetTest {

    private static String setting(Connection c, String name) throws SQLException {
        try (Statement s = c.createStatement();
                ResultSet r = s.executeQuery("SELECT current_setting('" + name + "')")) {
            r.next();
            return r.getString(1);
        }
    }

    /** The memory DuckDB says it takes where it is opened with {@code limit} (null: its own default). */
    private static String memoryOf(@com.legend.base.Nullable String limit) throws SQLException {
        try (Connection c = com.legend.testbackend.DuckDbJdbc.memory(limit == null ? java.util.Map.of()
                : java.util.Map.of("memory_limit", limit))) {
            return setting(c, "memory_limit");
        }
    }

    /** A private instance as the connector opens one, and the test's JDBC over its connection. */
    private record Private(Sessions.Session session, Connection jdbc) implements AutoCloseable {
        static Private open() {
            Sessions.Session s = DuckDbConnector.INSTANCE.privateSession(null);
            return new Private(s, com.legend.testbackend.DuckDbJdbc.over(
                    java.util.Objects.requireNonNull(DuckDbSessions.duckOf(s), "a DuckDB session")));
        }

        @Override
        public void close() {
            session.close();
        }
    }

    @Test
    void anEngineTakesItsShare_orTheDatabasesOwnWhereNothingShares() throws Exception {
        int was = com.legend.base.EngineShare.ways();
        Path spills = Path.of(System.getProperty("java.io.tmpdir"), "legend-lite-duckdb");
        try {
            com.legend.base.EngineShare.set(0);
            try (Private alone = Private.open(); Private other = Private.open()) {
                assertEquals(memoryOf(null), setting(alone.jdbc(), "memory_limit"), "nothing shared: the database's own");
                assertTrue(Path.of(setting(alone.jdbc(), "temp_directory")).startsWith(spills),
                        setting(alone.jdbc(), "temp_directory"));
                assertNotEquals(setting(alone.jdbc(), "temp_directory"), setting(other.jdbc(), "temp_directory"),
                        "each engine spills to a folder of its own");
            }
            com.legend.base.EngineShare.set(4);
            long share = Keeper.engineMemory();
            assertTrue(share > 0);
            try (Private shared = Private.open()) {
                assertEquals(memoryOf(share + "B"), setting(shared.jdbc(), "memory_limit"), "a quarter of the budget");
                assertNotEquals(memoryOf(null), setting(shared.jdbc(), "memory_limit"));
            }
        } finally {
            com.legend.base.EngineShare.set(was);
        }
    }

    @Test
    void aLoadPastItsShareSpills_andItsFolderGoesWithIt() throws Exception {
        int was = com.legend.base.EngineShare.ways();
        try {
            // a share of about 64 MiB: the machine's budget, 64 MiB a way
            com.legend.base.EngineShare.set(0);
            long machine = ((com.sun.management.OperatingSystemMXBean)
                    java.lang.management.ManagementFactory.getOperatingSystemMXBean()).getTotalMemorySize();
            com.legend.base.EngineShare.set((int) (machine / 5 * 4 / (64L << 20)));
            String folder;
            try (Private p = Private.open(); Statement s = p.jdbc().createStatement()) {
                folder = setting(p.jdbc(), "temp_directory");
                // some 400 MB of text: six times the share
                s.execute("CREATE TABLE big AS SELECT i, md5(CAST(i AS VARCHAR)) AS n FROM range(12000000) t(i)");
                try (ResultSet r = s.executeQuery("SELECT count(*) FROM big")) {
                    r.next();
                    assertEquals(12_000_000L, r.getLong(1), "the load spilled, and is whole");
                }
                assertTrue(Files.isDirectory(Path.of(folder)), "it spilled to its folder");
            }
            assertFalse(Files.exists(Path.of(folder)), "the folder goes with its engine");
        } finally {
            com.legend.base.EngineShare.set(was);
        }
    }
}
