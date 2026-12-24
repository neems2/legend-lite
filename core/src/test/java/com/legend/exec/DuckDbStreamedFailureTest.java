// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.error.DataError;
import com.legend.executionplan.PlannedSql;
import com.legend.model.ConnectionDefinition;
import com.legend.testbackend.Fixture;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * A STREAMED STATEMENT THAT FAILS ON ANOTHER THREAD FAILS AS ITSELF (the serving path's step 8, held by the binding's own
 * tests until DuckDB was read through ADBC, 2026-12-20): DuckDB now and then answers "Interrupted!" in the failure's place
 * ({@link DuckDbRoute#interruptedItself}: 133 of 3,000 such runs), which no run may tell a user.
 */
final class DuckDbStreamedFailureTest {

    /** Fails two thirds of the way through, on whichever of DuckDB's threads reads that row: the statement measured. */
    private static final String LATE = "SELECT (CASE WHEN i = 200000 THEN error('late') ELSE i END)::VARCHAR"
            + " FROM range(300000) t(i)";
    private static final String ITS_OWN = "Invalid Input Error: late";
    /** At 133 in 3,000, one in which DuckDB never interrupts itself is less likely than one in 10^11. */
    private static final int RUNS = 600;

    private static Sessions.Session memory() {
        return AdbcSessions.alone(DuckDbConnector.database(java.util.Map.of()), DuckDbRoute.INSTANCE, null);
    }

    private static DataError failed(Sessions.Session s, String sql) {
        return assertThrows(DataError.class, () -> {
            try (var run = com.legend.base.RunScope.enter()) {
                s.statements().query(PlannedSql.fromPlan(sql), List.of(), List.of(), row -> { });
            }
        });
    }

    private static Fixture on(Sessions.Session s) {
        return Fixture.on(s, ConnectionDefinition.DatabaseType.DuckDB);
    }

    /** On a session of its own, and on one that reads a file many share, whose every transaction is read-only. */
    @Test
    void itsFailureIsTheStatementsOwnEveryTime(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder)
            throws Exception {
        String file = folder.resolve("read.duckdb").toString();
        DuckDbTestSessions.file(file).close();
        try (Sessions.Session own = memory(); Sessions.Session reads = AdbcSessions.Link.on(
                DuckDbConnector.held(file, java.util.Map.of()), true, DuckDbRoute.INSTANCE).session()) {
            for (Sessions.Session s : List.of(own, reads)) {
                for (int i = 0; i < RUNS; i++) {
                    DataError late = failed(s, LATE);
                    assertEquals(ITS_OWN, late.getMessage());
                }
                assertTrue(java.util.Objects.requireNonNull(AdbcSessions.adbcOf(s)).autoCommit());
                assertEquals("1", on(s).texts("SELECT '1'").get(0).get(0), "the session is usable after the failures");
            }
        }
    }

    /** The text an interrupt is known by, which its driver gives no status of its own: a new DuckDB that words it another
     *  way fails here, every time. */
    @Test
    void anInterruptIsSaidAsTheRouteReadsIt() throws Exception {
        try (Sessions.Session s = memory()) {
            var c = java.util.Objects.requireNonNull(AdbcSessions.adbcOf(s));
            try (var st = c.statement()) {
                st.sql("SELECT count(*) FROM range(100000000) a(i), range(100000) b(j) WHERE i + j = 7");
                Thread stopper = Thread.ofPlatform().start(() -> {
                    try {
                        Thread.sleep(200);
                        st.cancel();
                    } catch (InterruptedException | com.legend.adbc.AdbcException e) {
                        throw new IllegalStateException(e);
                    }
                });
                var stopped = assertThrows(com.legend.adbc.AdbcException.class, () -> {
                    try (var answer = st.query()) {
                        answer.next();
                    }
                });
                stopper.join();
                assertEquals(DuckDbRoute.INTERRUPTED, stopped.getMessage());
                assertTrue(stopped.cancelled() && !DuckDbRoute.INSTANCE.interruptedItself(stopped), "a caller's is its own");
            }
        }
    }

    /** One that writes is never written twice, nor in part. */
    @Test
    void oneThatWritesLeavesNothing() throws Exception {
        try (Sessions.Session s = memory()) {
            on(s).execute("CREATE TABLE t(v VARCHAR)");
            for (int i = 0; i < 40; i++) {
                DataError late = failed(s, "INSERT INTO t " + LATE + " RETURNING v");
                assertEquals(ITS_OWN, late.getMessage());
            }
            assertEquals("0", on(s).texts("SELECT count(*)::VARCHAR FROM t").get(0).get(0));
        }
    }

    /** A script's last statement is the one asked again: those before it ran, once. */
    @Test
    void aScriptsFailureIsItsLastStatements() throws Exception {
        try (Sessions.Session s = memory()) {
            for (int i = 0; i < RUNS; i++) {
                String sql = "CREATE TABLE made" + i + "(v VARCHAR); " + LATE;
                DataError late = assertThrows(DataError.class, () -> on(s).execute(sql));
                assertEquals(ITS_OWN, late.getMessage());
            }
            assertEquals(String.valueOf(RUNS), on(s).texts("SELECT count(*)::VARCHAR FROM duckdb_tables()").get(0).get(0));
        }
    }

    /** One whose parameter is bound is bound again. */
    @Test
    void aBoundStatementsFailureIsItsOwn(@org.junit.jupiter.api.io.TempDir java.nio.file.Path folder) throws Exception {
        java.nio.file.Path file = folder.resolve("rows.csv");
        java.nio.file.Files.writeString(file, "v\n1\n");
        try (Sessions.Session s = memory()) {
            for (int i = 0; i < RUNS; i++) {
                DataError late = assertThrows(DataError.class, () -> {
                    try (var run = com.legend.base.RunScope.enter()) {
                        s.statements().readsFile(PlannedSql.fromPlan("SELECT CASE WHEN i = 200000 THEN error('late')"
                                + " ELSE i END FROM range(300000) t(i), read_csv(?, header = true)"), file.toString());
                    }
                });
                assertEquals(ITS_OWN, late.getMessage());
            }
        }
    }

    /** Inside a transaction, which the failure ended, the statement cannot be asked again: it fails by name. */
    @Test
    void insideATransactionItFailsAsItselfOrByName() throws Exception {
        try (Sessions.Session s = memory()) {
            var c = java.util.Objects.requireNonNull(AdbcSessions.adbcOf(s));
            for (int i = 0; i < RUNS; i++) {
                c.setAutoCommit(false);
                String said = failed(s, LATE).getMessage();
                assertTrue(said.equals(ITS_OWN) || said.equals("DuckDB ended the statement because a part"
                        + " of it failed on another thread, and its streamed answer holds no message for that failure,"
                        + " only: INTERRUPT Error: Interrupted!"), said);
                c.rollback();
                c.setAutoCommit(true);
            }
            assertEquals("1", on(s).texts("SELECT '1'").get(0).get(0));
        }
    }
}
