// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.legend.database.Databases;
import com.legend.duckdb.DuckChunk;
import com.legend.duckdb.DuckConnection;
import com.legend.duckdb.DuckDatabase;
import com.legend.duckdb.DuckResult;
import com.legend.duckdb.DuckStatement;
import com.legend.model.ConnectionDefinition.DatabaseType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The DuckDB session lite's SQL assumes ({@code DuckDb.sessionSetup}) holds DuckDB 2.0.1's {@code projection_pullup}
 * optimizer off, and this is why: the smallest query it answers wrongly (2026-12-20, from the Cypher lanes'
 * variable-length paths), two LEFT joins, each kept by an EXISTS, joined and compared across one another. With the
 * optimizer on it answers no row; DuckDB 1.5.6, and 2.0.1 with it off, answer {@code c}. The rows are the query's own
 * (a WITH of VALUES), so nothing is written.
 */
final class DuckDbSessionSetupTest {

    private static final String QUERY = "WITH n_a(id, p_name) AS (VALUES (1::BIGINT, 'a'), (2, 'b'), (3, 'c')),"
            + " r_t(id, src_id, dst_id) AS (VALUES (10::BIGINT, 1::BIGINT, 2::BIGINT), (11, 2, 3))"
            + " SELECT t16.name FROM (SELECT CASE WHEN t8.id IS NOT NULL THEN concat('E', CAST(t8.id AS VARCHAR))"
            + " ELSE NULL END AS e1, CASE WHEN t8.to_id IS NOT NULL THEN concat('A', CAST(t8.to_id AS VARCHAR)) ELSE"
            + " NULL END AS n1 FROM n_a AS t5 LEFT OUTER JOIN (SELECT t6.id AS id, t6.src_id AS src_id, t6.dst_id AS"
            + " dst_id, t7.id AS to_id FROM r_t AS t6 LEFT OUTER JOIN n_a AS t7 ON t6.dst_id = t7.id) AS t8 ON"
            + " t8.src_id = t5.id WHERE EXISTS (SELECT * FROM n_a AS t9 WHERE t8.dst_id = t9.id)) AS t10 JOIN (SELECT"
            + " CASE WHEN t11.id IS NOT NULL THEN concat('A', CAST(t11.id AS VARCHAR)) ELSE NULL END AS n2, CASE WHEN"
            + " t14.id IS NOT NULL THEN concat('E', CAST(t14.id AS VARCHAR)) ELSE NULL END AS e2, t14.to_p_name AS"
            + " name FROM n_a AS t11 LEFT OUTER JOIN (SELECT t12.id AS id, t12.src_id AS src_id, t12.dst_id AS dst_id,"
            + " t13.p_name AS to_p_name FROM r_t AS t12 LEFT OUTER JOIN n_a AS t13 ON t12.dst_id = t13.id) AS t14 ON"
            + " t14.src_id = t11.id WHERE EXISTS (SELECT * FROM n_a AS t15 WHERE t14.dst_id = t15.id)) AS t16 ON"
            + " (t10.n1 IS NOT DISTINCT FROM t16.n2) WHERE (t10.e1 IS DISTINCT FROM t16.e2)";

    /** The binding is used here beneath a session, so the library is loaded as the product's sessions load it. */
    @BeforeAll
    static void load() {
        DuckDbConnector.library();
    }

    /** The query's one text column, every row. */
    private static List<String> names(DuckConnection c) throws Exception {
        List<String> out = new ArrayList<>();
        try (DuckStatement s = c.prepare(QUERY); DuckResult r = s.execute()) {
            for (DuckChunk next; (next = r.next()) != null; ) {
                try (DuckChunk chunk = next) {
                    for (int row = 0; row < chunk.size(); row++) {
                        out.add(chunk.vector(0).getString(row));
                    }
                }
            }
        }
        return out;
    }

    @Test
    void theSessionLiteAssumesAnswersTheQueryTheOptimizerLoses() throws Exception {
        try (DuckDatabase db = DuckDatabase.memory(Map.of()); DuckConnection c = db.connect()) {
            assertEquals(List.of(), names(c), "DuckDB's own session answers this query right with projection_pullup"
                    + " on: DuckDB has fixed it, and the setting in DuckDb.sessionSetup can go");
            for (String statement : Databases.dialect(DatabaseType.DuckDB).sessionSetup()) {
                c.run(statement);
            }
            assertEquals(List.of("c"), names(c));
        }
    }
}
