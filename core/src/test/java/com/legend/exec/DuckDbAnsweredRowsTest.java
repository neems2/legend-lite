// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.legend.executionplan.PlannedSql;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A QUERY'S ROWS ARE ITS ROWS WHATEVER ITS COLUMN IS CALLED (2026-12-20): DuckDB's ADBC driver answers a change as a row of
 * a column {@code Count} and a statement of no answer as a column {@code Success}, and says of none which it was, so a
 * query that names its own column so is never taken for one.
 */
final class DuckDbAnsweredRowsTest {

    private static Sessions.Session memory() {
        return AdbcSessions.alone(DuckDbConnector.database(Map.of()), DuckDbRoute.INSTANCE, null);
    }

    @Test
    void aQueryNamedAsTheDriverNamesAChangeIsReadAsAQuery() throws Exception {
        Map<String, List<String>> queries = new LinkedHashMap<>();
        queries.put("SELECT 1 AS \"Count\"", List.of("1"));
        queries.put("SELECT count(*) AS \"Count\" FROM range(3)", List.of("3"));
        queries.put("SELECT count(*) AS \"Count\" FROM range(0)", List.of("0"));
        queries.put("SELECT i AS \"Count\" FROM range(2) t(i) ORDER BY i", List.of("0", "1"));
        queries.put("SELECT i AS \"Count\" FROM range(0) t(i)", List.of());
        queries.put("SELECT true AS \"Success\"", List.of("true"));
        queries.put("SELECT true AS \"Success\" WHERE false", List.of());
        try (Sessions.Session s = memory(); var run = com.legend.base.RunScope.enter()) {
            for (Map.Entry<String, List<String>> q : queries.entrySet()) {
                List<String> rows = new ArrayList<>();
                PlannedSql sql = PlannedSql.fromPlan(q.getKey());
                s.statements().query(sql, List.of(), List.of(), rows::add);
                assertEquals(q.getValue(), rows, q.getKey());
                assertEquals(1, s.statements().columns(sql).size(), q.getKey());
            }
        }
    }

    /** Whether a statement run for its effect answered rows: the last is of a shape the driver leaves no way to tell. */
    @Test
    void anEffectsAnswerIsToldFromAChange() throws Exception {
        Map<String, Boolean> effects = new LinkedHashMap<>();
        effects.put("CREATE TABLE t (v INTEGER)", false);
        effects.put("INSERT INTO t VALUES (1), (2)", false);
        effects.put("INSERT INTO t SELECT 1 WHERE false", false);
        effects.put("DELETE FROM t WHERE v = 2", false);
        effects.put("SET VARIABLE x = 1", false);
        effects.put("SELECT v FROM t", true);
        effects.put("SELECT v FROM t WHERE false", true);
        effects.put("SELECT 1 AS \"Count\"", true);
        effects.put("SELECT i AS \"Count\" FROM range(2) t(i)", true);
        effects.put("SELECT true AS \"Success\"", true);
        effects.put("SELECT count(*) AS \"Count\" FROM t", false);
        try (Sessions.Session s = memory(); var run = com.legend.base.RunScope.enter()) {
            for (Map.Entry<String, Boolean> e : effects.entrySet()) {
                assertEquals(e.getValue(), s.statements().execute(PlannedSql.fromPlan(e.getKey())), e.getKey());
            }
        }
    }
}
