// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcDatabase;
import com.legend.adbc.AdbcResult;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowChunk;
import com.legend.adbc.ArrowVector;
import com.legend.executionplan.ExecutionPlan;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The layout Arrow allows that no statement tried hands (the audit of PR #317, S4, 2026-12-15, over DuckDB's vectors
 * then): a null struct over a field that is not null. The whole read does not take it: it reads such rows a cell at a
 * time, as their carriers. It is made here from a real chunk rewritten in place (the vector's own memory, reached by
 * reflection: the binding offers no write), and the read must answer what the rewritten chunk says and nothing else.
 * (Lists that stand apart, that test's other case, are not a layout Arrow has: its lists stand one after another.)
 */
final class ArrowCarriedLayoutsDuckDbTest {

    /** A vector's null mask. */
    private static MemorySegment validity(ArrowVector v) throws Exception {
        java.lang.reflect.Field f = ArrowVector.class.getDeclaredField("validity");
        f.setAccessible(true);
        return (MemorySegment) f.get(v);
    }

    /** {@code chunk}'s rows as the session's read fills a batch from it, one batch for the chunk. */
    private static List<List<Object>> read(AdbcResult result, ArrowChunk chunk, List<ExecutionPlan.Column> columns)
            throws Exception {
        ArrowDecode.Reader reader = new ArrowDecode.Reader(columns, columns, result.fields(),
                DuckDbConnector.INSTANCE.decoding(), DuckDbRoute.INSTANCE);
        List<List<Object>> out = new ArrayList<>();
        try (var run = com.legend.base.RunScope.enter()) {
            reader.batches(chunk, chunk.size(), batch -> {
                for (int r = 0; r < batch.size(); r++) {
                    out.add(new ArrayList<>(batch.row(r)));
                }
            }, com.legend.base.RunScope.control());
        }
        return out;
    }

    /** With 32-bit places DuckDB refuses a chunk of more than 2 GiB of one column's text, a size no test here makes: the
     *  places' width is what says it will not. */
    @Test
    void aTextABlobAndAListHave64BitPlaces() throws Exception {
        try (AdbcDatabase db = DuckDbConnector.database(Map.of()); AdbcConnection c = db.connect();
                AdbcStatement s = c.statement()) {
            s.sql("SELECT 'a' AS t, 'b'::BLOB AS b, ['c', 'd'] AS l");
            try (AdbcResult r = s.query(); ArrowChunk chunk = r.next()) {
                assertNotNull(chunk);
                assertEquals(List.of("U", "Z", "+L"), r.fields().stream().map(f -> f.format()).toList());
                assertEquals("a", chunk.column(0).getString(0));
                assertEquals("b", chunk.column(1).getString(0));
                assertEquals(2, chunk.column(2).elements(0));
                assertEquals("d", chunk.column(2).child(0).getString(1));
            }
        }
    }

    /** A timestamp of a zone is held in its column's unit, as one of none is, and read as its wall clock at UTC: the years 1
     *  and 9999 are in microseconds' range. */
    @Test
    void aZonedTimestampKeepsItsColumnsUnit() throws Exception {
        List<ExecutionPlan.Column> columns = List.of(JdbcDecodeCases.opt("z", "DateTime", "TIMESTAMP"),
                JdbcDecodeCases.opt("n", "DateTime", "TIMESTAMP"));
        try (AdbcDatabase db = DuckDbConnector.database(Map.of()); AdbcConnection c = db.connect();
                AdbcStatement s = c.statement()) {
            s.sql("SELECT v::TIMESTAMPTZ AS z, (v::TIMESTAMPTZ AT TIME ZONE 'UTC') AS n FROM (VALUES"
                    + " ('0001-01-01 00:00:00.000001+00'), ('1969-12-31 23:59:59.999999+00'),"
                    + " ('2024-01-02 10:30:00.123456+02'), (NULL), ('9999-12-31 23:59:59.999999+00')) t(v)");
            try (AdbcResult r = s.query(); ArrowChunk chunk = r.next()) {
                assertNotNull(chunk);
                assertNotNull(r.fields().get(0).zone());
                assertNull(r.fields().get(1).zone());
                ArrowDecode.Reader reader = new ArrowDecode.Reader(columns, columns, r.fields(),
                        DuckDbConnector.INSTANCE.decoding(), DuckDbRoute.INSTANCE);
                assertEquals(List.of(com.legend.result.Batch.Unit.MICROSECOND, com.legend.result.Batch.Unit.MICROSECOND),
                        reader.empty().units());
                List<List<Object>> rows = read(r, chunk, columns);
                assertEquals(5, rows.size());
                rows.forEach(row -> assertEquals(row.get(1), row.get(0)));
                assertEquals("2024-01-02T08:30:00.123456000", String.valueOf(rows.get(2).get(0)));
            }
        }
    }

    @Test
    void aNullStructOverAFieldThatIsNotNullIsReadNull() throws Exception {
        List<ExecutionPlan.Column> columns = List.of(
                JdbcDecodeCases.opt("s", "t::P", "STRUCT<name VARCHAR, age BIGINT>"));
        try (AdbcDatabase db = DuckDbConnector.database(Map.of()); AdbcConnection c = db.connect();
                AdbcStatement s = c.statement()) {
            s.sql("SELECT CASE WHEN i = 3 THEN NULL ELSE {'name': 'name-' || i, 'age': i} END AS s FROM range(4) t(i)");
            try (AdbcResult r = s.query(); ArrowChunk chunk = r.next()) {
            assertNotNull(chunk);
            assertEquals(4, chunk.size());
            ArrowVector struct = chunk.column(0);
            // as DuckDB hands it: the null struct's fields are null, read whole
            assertFalse(struct.valid(3));
            assertFalse(struct.child(0).valid(3));
            List<List<Object>> whole = read(r, chunk, columns);
            assertEquals(4, whole.size());
            assertNotNull(whole.get(1).get(0));
            assertNull(whole.get(3).get(0));
            // row 1's struct is made null, its fields left as they stand
            MemorySegment validity = validity(struct);
            validity.set(ValueLayout.JAVA_BYTE, 0L, (byte) (validity.get(ValueLayout.JAVA_BYTE, 0L) & ~(1 << 1)));
            assertFalse(struct.valid(1));
            assertTrue(struct.child(0).valid(1), "the null struct's field is not null");
            List<List<Object>> carried = read(r, chunk, columns);
            assertEquals(whole.get(0), carried.get(0));
            assertNull(carried.get(1).get(0));
            assertEquals(whole.get(2), carried.get(2));
            assertNull(carried.get(3).get(0));
            }
        }
    }
}
