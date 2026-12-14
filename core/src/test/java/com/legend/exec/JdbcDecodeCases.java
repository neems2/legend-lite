// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.executionplan.ExecutionPlan;
import com.legend.values.PureDateLiteral;
import com.legend.values.PureTimeLiteral;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The typed seam's decode (docs/PLAN_AND_RESULT_MODEL_2026_10_18.md §3 and §4; the plan path program's step 7,
 * 2026-10-18): a JDBC session's typed rows, each cell read from the driver by the plan's column -- the slot first,
 * the Pure type where the slot is none -- as the one carrier the judges read. The cases are each database's own
 * ({@code JdbcDecodeDuckDbTest}, {@code JdbcDecodeH2Test}: the drivers hand the same kinds back in different Java
 * classes; split by database at main's merge, 2026-10-22); these are their columns and their read.
 */
final class JdbcDecodeCases {

    private JdbcDecodeCases() {
    }

    // (no written-precision fact: the decoders read none; it is the writers' -- CellText -- and ResultWritersTest's)
    static ExecutionPlan.Column col(String name, String type, String slot) {
        return new ExecutionPlan.Column(name, type, new ExecutionPlan.Multiplicity(1, 1), slot, null, null);
    }

    static ExecutionPlan.Column opt(String name, String type, String slot) {
        return new ExecutionPlan.Column(name, type, new ExecutionPlan.Multiplicity(0, 1), slot, null, null);
    }

    static ExecutionPlan.Column many(String name, String type, String slot) {
        return new ExecutionPlan.Column(name, type, new ExecutionPlan.Multiplicity(0, null), slot, null, null);
    }

    /**
     * {@code sql}'s rows, each column read by the plan's {@code columns}, on {@code c}'s database as the product reads
     * it: through DuckDB's C library for the tests' DuckDB ({@code DuckJdbc}); and for a connection of DuckDB's JDBC
     * driver, the read the product's was until the serving path's step 8 (2026-12-14), BOTH, held equal -- the C
     * library's read of the same statement on a database of its own answers what the driver's did, or fails as it
     * failed -- the C library's answered.
     */
    static List<List<Object>> rows(Connection c, com.legend.model.ConnectionDefinition.DatabaseType type, String sql,
            List<ExecutionPlan.Column> columns) throws Exception {
        com.legend.duckdb.DuckConnection duck = com.legend.testbackend.DuckJdbc.duckOf(c);
        if (duck != null) {
            return read(Sessions.borrowed(duck), type, sql, columns);
        }
        if (type != com.legend.model.ConnectionDefinition.DatabaseType.DuckDB) {
            return read(new JdbcStatements(c, new SessionState()), type, sql, columns);
        }
        Outcome driver = Outcome.of(() -> read(new JdbcStatements(c, new SessionState()), type, sql, columns));
        Outcome library = Outcome.of(() -> {
            try (Sessions.Session s = DuckDbConnector.INSTANCE.privateSession(null)) {
                return read(s, type, sql, columns);
            }
        });
        assertEquals(driver.said(), library.said(), "DuckDB's C library reads as its JDBC driver read: " + sql);
        return library.answer();
    }

    /** A read's answer: its rows, or what it failed with. */
    private record Outcome(@com.legend.base.Nullable List<List<Object>> rows,
            @com.legend.base.Nullable Exception failure) {
        interface Read {
            List<List<Object>> rows() throws Exception;
        }

        static Outcome of(Read read) {
            try {
                return new Outcome(read.rows(), null);
            } catch (Exception e) {
                return new Outcome(null, e);
            }
        }

        /** What it answered, comparable: its rows, or its failure's class and message. */
        Object said() {
            Exception e = failure;
            return e == null ? java.util.Objects.requireNonNull(rows) : e.getClass().getName() + ": " + e.getMessage();
        }

        List<List<Object>> answer() throws Exception {
            Exception e = failure;
            if (e != null) {
                throw e;
            }
            return java.util.Objects.requireNonNull(rows);
        }
    }

    private static List<List<Object>> read(Sessions.Session session, com.legend.model.ConnectionDefinition.DatabaseType type,
            String sql, List<ExecutionPlan.Column> columns) throws Exception {
        return read(session.statementsOf(), type, sql, columns);
    }

    private static List<List<Object>> read(Statements st, com.legend.model.ConnectionDefinition.DatabaseType type,
            String sql, List<ExecutionPlan.Column> columns) throws Exception {
        List<List<Object>> out = new ArrayList<>();
        // checked against its database first, as the runner checks every session (the timestamp re-read is its fact)
        // the seam's acts are a run's (THE WALL's rule 3, 2026-11-06)
        try (var run = com.legend.base.RunScope.enter()) {
            st.check(new ExecutionPlan.Target(new ExecutionPlan.Database.Platform(com.legend.planner.ConnectionPlans.type(type), null),
                    List.of(), List.of(), null, com.legend.testbackend.TestBackends.settings(type), null));
            st.rows(com.legend.testbackend.Unplanned.sql(sql), List.of(), List.of(), columns, out::add);
        }
        return out;
    }

    static List<Object> row(Connection c, com.legend.model.ConnectionDefinition.DatabaseType type, String sql,
            List<ExecutionPlan.Column> columns) throws Exception {
        List<List<Object>> rows = rows(c, type, sql, columns);
        assertEquals(1, rows.size(), sql);
        return rows.get(0);
    }
}
