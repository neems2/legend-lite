// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.testing.Runfile;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The binding through a driver (DuckDB's library's own ADBC entry point, the one every checkout has): what a column is
 * declared as, cells read one at a time and copied whole from a chunk and from the middle of one, each kind of
 * parameter, a script, the rows a change reports, a transaction, a failure before and after the first chunk, and a
 * cancel from another thread.
 */
class AdbcRoundTripTest {

    private static AdbcDriver driver;

    @BeforeAll
    static void load() throws AdbcException {
        driver = AdbcDriver.load(Runfile.property("legend.duckdb.library.rlocation"), "duckdb_adbc_init");
    }

    private interface Work {
        void on(AdbcConnection c) throws Exception;
    }

    private static void connected(Work work) throws Exception {
        try (AdbcDatabase database = driver.open(Map.of("arrow_lossless_conversion", "true"));
                AdbcConnection c = database.connect()) {
            work.on(c);
        }
    }

    private static long update(AdbcConnection c, String sql) throws AdbcException {
        try (AdbcStatement st = c.statement()) {
            st.sql(sql);
            return st.update();
        }
    }

    private static List<List<Object>> rows(AdbcConnection c, String sql, ArrowValue... values) throws AdbcException {
        try (AdbcStatement st = c.statement()) {
            st.sql(sql);
            if (values.length > 0) {
                st.bind(List.of(values));
            }
            try (AdbcResult result = st.query()) {
                return rows(result);
            }
        }
    }

    private static List<List<Object>> rows(AdbcResult result) throws AdbcException {
        List<List<Object>> out = new ArrayList<>();
        for (ArrowChunk next; (next = result.next()) != null; ) {
            try (ArrowChunk chunk = next) {
                for (int r = 0; r < chunk.size(); r++) {
                    List<Object> row = new ArrayList<>();
                    for (int i = 0; i < result.fields().size(); i++) {
                        row.add(cell(chunk.column(i), r));
                    }
                    out.add(row);
                }
            }
        }
        return out;
    }

    private static Object cell(ArrowVector v, int row) {
        if (!v.valid(row)) {
            return null;
        }
        if (v.field().dictionary() != null) {
            return cell(v.dictionary(), (int) v.getLong(row));
        }
        return switch (v.field().kind()) {
            case BOOLEAN -> v.getBoolean(row);
            case INTEGER, UNSIGNED, DATE, TIME, TIMESTAMP -> v.getLong(row);
            case FLOAT -> v.getDouble(row);
            case TEXT -> v.getString(row);
            case DECIMAL -> new BigDecimal(new java.math.BigInteger(reversed(v.getFixed(row))), v.field().scale());
            case LIST, FIXED_LIST -> {
                List<Object> items = new ArrayList<>();
                for (int i = 0; i < v.elements(row); i++) {
                    items.add(cell(v.child(0), v.elementsFrom(row) + i));
                }
                yield items;
            }
            case STRUCT -> {
                List<Object> fields = new ArrayList<>();
                for (int i = 0; i < v.field().children().size(); i++) {
                    fields.add(cell(v.child(i), row));
                }
                yield fields;
            }
            default -> throw new AssertionError("a cell of " + v.field().format());
        };
    }

    private static byte[] reversed(byte[] bytes) {
        byte[] out = new byte[bytes.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = bytes[bytes.length - 1 - i];
        }
        return out;
    }

    /** What a driver says of a column is read from its schema alone: a boolean of a bit or of a byte, an unsigned
     *  number, a type of the database's own by the name it gives it, an enumeration's places and their values. */
    @Test
    void columnsAsTheDriverDeclaresThem() throws Exception {
        for (boolean lossless : new boolean[] {true, false}) {
            try (AdbcDatabase database = driver.open(Map.of("arrow_lossless_conversion", String.valueOf(lossless)));
                    AdbcConnection c = database.connect(); AdbcStatement st = c.statement()) {
                st.sql("SELECT b, '[1]'::JSON AS j, 1::HUGEINT AS h, 200::UTINYINT AS u, e::ENUM('a', 'b'), TIMESTAMPTZ '2024-01-02' AS z"
                        + " FROM (VALUES (true, 'b'), (false, 'a'), (NULL, NULL)) t(b, e)");
                try (AdbcResult r = st.query()) {
                    List<ArrowField> f = r.fields();
                    assertEquals(ArrowField.Kind.BOOLEAN, f.get(0).kind());
                    assertEquals(lossless ? 8 : 1, f.get(0).width());
                    assertEquals(lossless ? "arrow.json" : null, f.get(1).extension());
                    assertEquals(lossless ? ArrowField.Kind.FIXED_BINARY : ArrowField.Kind.DECIMAL, f.get(2).kind());
                    assertEquals(ArrowField.Kind.UNSIGNED, f.get(3).kind());
                    assertEquals(ArrowField.Kind.TEXT, java.util.Objects.requireNonNull(f.get(4).dictionary()).kind());
                    assertEquals("GMT", f.get(5).zone());
                    try (ArrowChunk chunk = java.util.Objects.requireNonNull(r.next())) {
                        assertEquals(Arrays.asList(true, false, null), List.of(0, 1, 2).stream()
                                .collect(ArrayList::new, (l, i) -> l.add(cell(chunk.column(0), i)), List::addAll));
                        assertEquals("b", cell(chunk.column(4), 0));
                        assertEquals(200L, cell(chunk.column(3), 0));
                        byte[] bits = new byte[1];
                        chunk.column(0).bits(0, 3, bits);
                        assertEquals(1, bits[0]);
                    }
                }
            }
        }
    }

    @Test
    void cellsOneAtATimeAndNulls() throws Exception {
        connected(c -> {
            assertEquals(List.of(Arrays.asList(true, 7L, -8L, 255L, 1.5, 2.5, "caf\u00e9", new BigDecimal("2.50"),
                            new BigDecimal("12345678901234567890.12"), 19_724L, 1_704_191_400_123_456L, null)),
                    rows(c, "SELECT true, 7::BIGINT, -8::TINYINT, 255::UTINYINT, 1.5::DOUBLE, 2.5::FLOAT, 'caf\u00e9',"
                            + " 2.50::DECIMAL(10,2), 12345678901234567890.12::DECIMAL(38,2), DATE '2024-01-02',"
                            + " TIMESTAMP '2024-01-02 10:30:00.123456', NULL::INTEGER"));
            assertEquals(List.of(Arrays.asList(Arrays.asList(1L, null, 3L), List.of(), null,
                            Arrays.asList("a", null), List.of(4L, 5L), "b")),
                    rows(c, "SELECT [1, NULL, 3]::BIGINT[], []::BIGINT[], NULL::BIGINT[], {'x': 'a', 'y': NULL::INTEGER},"
                            + " [4, 5]::BIGINT[2], 'b'::ENUM('a', 'b')"));
        });
    }

    /** Rows copied whole, from a chunk's first row, from one in the middle of a byte of its bitmaps, and to its last:
     *  each says what reading them one at a time says. */
    @Test
    void rowsCopiedWholeAreTheRowsReadOneAtATime() throws Exception {
        connected(c -> {
            try (AdbcStatement st = c.statement()) {
                st.sql("SELECT i, i::INTEGER, i % 3 = 0, 'r' || i, (i / 4)::DECIMAL(10,2), i / 8, [i, i + 1],"
                        + " CASE WHEN i % 5 = 1 THEN NULL ELSE i END, CASE WHEN i % 7 = 2 THEN NULL ELSE i % 2 = 0 END,"
                        + " CASE WHEN i % 4 = 3 THEN NULL ELSE 'n' || i END FROM range(3000) t(i) ORDER BY i");
                try (AdbcResult r = st.query()) {
                    int chunks = 0;
                    for (ArrowChunk next; (next = r.next()) != null; chunks++) {
                        try (ArrowChunk chunk = next) {
                            for (int from : new int[] {0, 5, 8}) {
                                for (int n : new int[] {1, 7, 8, 64, chunk.size() - from}) {
                                    copied(chunk, from, n);
                                }
                            }
                        }
                    }
                    assertTrue(chunks > 1, "one chunk: the read of a second is not tried");
                }
            }
        });
    }

    /** An array may be a slice of a longer one, which DuckDB's never is: a chunk made one, its columns and their parts
     *  too, each by its own offset, is read as the rows it then holds, one at a time and whole. */
    @Test
    void aSliceIsReadFromWhereItBegins() throws Exception {
        for (boolean lossless : new boolean[] {true, false}) {   // a boolean of a byte, and one of a bit
            try (AdbcDatabase database = driver.open(Map.of("arrow_lossless_conversion", String.valueOf(lossless)));
                    AdbcConnection c = database.connect(); AdbcStatement st = c.statement()) {
                st.sql("SELECT i, i::INTEGER, i % 3 = 0, 'r' || i, (i / 4)::DECIMAL(10,2), i / 8, [i, i + 1],"
                        + " CASE WHEN i % 5 = 1 THEN NULL ELSE i END, CASE WHEN i % 7 = 2 THEN NULL ELSE i % 2 = 0 END,"
                        + " CASE WHEN i % 4 = 3 THEN NULL ELSE 'n' || i END,"
                        + " CASE WHEN i % 6 = 4 THEN NULL ELSE {'x': i, 'y': 'y' || i} END, [i, i + 1]::BIGINT[2],"
                        + " (CASE WHEN i % 2 = 0 THEN 'a' ELSE 'b' END)::ENUM('a', 'b') FROM range(200) t(i) ORDER BY i");
                try (AdbcResult r = st.query(); ArrowChunk whole = java.util.Objects.requireNonNull(r.next())) {
                    List<ArrowVector> before = columns(whole, r.fields().size());
                    MemorySegment array = memory(whole);
                    slice(array, 2, 200 - 5);
                    before.forEach(v -> slice(memory(v), 3, 200 - 3));
                    ArrowChunk sliced = new ArrowChunk(array, r.fields());   // whole's to release
                    assertEquals(195, sliced.size());
                    List<ArrowVector> after = columns(sliced, before.size());
                    for (int row = 0; row < sliced.size(); row++) {
                        for (int i = 0; i < before.size(); i++) {
                            assertEquals(cell(before.get(i), row + 5), cell(after.get(i), row), "column " + i);
                        }
                    }
                    for (int from : new int[] {0, 3, 8}) {
                        for (int n : new int[] {1, 7, 8, 64, sliced.size() - from}) {
                            copied(sliced, from, n);
                        }
                    }
                    for (int nested : new int[] {6, 10, 11}) {
                        ArrowVector part = after.get(nested).child(0);
                        slice(memory(part), 1, 150);
                        ArrowVector its = after.get(nested).child(0);
                        for (int row = 0; row < 150; row++) {
                            assertEquals(cell(part, row + 1), cell(its, row), "a part of column " + nested);
                        }
                    }
                }
            }
        }
    }

    private static List<ArrowVector> columns(ArrowChunk chunk, int n) {
        List<ArrowVector> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(chunk.column(i));
        }
        return out;
    }

    /** The driver's own array under {@code read}, a chunk or a vector: the binding offers no write of it. */
    private static MemorySegment memory(Object read) {
        try {
            java.lang.reflect.Field f = read.getClass().getDeclaredField("array");
            f.setAccessible(true);
            return (MemorySegment) f.get(read);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void slice(MemorySegment array, long from, long length) {
        assertEquals(0L, array.get(ValueLayout.JAVA_LONG, Adbc.ARRAY_OFFSET), "the driver's own is no slice");
        array.set(ValueLayout.JAVA_LONG, Adbc.ARRAY_OFFSET, from);
        array.set(ValueLayout.JAVA_LONG, Adbc.ARRAY_LENGTH, length);
    }

    private static void copied(ArrowChunk chunk, int from, int n) {
        for (int column : new int[] {0, 1, 7}) {
            ArrowVector v = chunk.column(column);
            byte[] out = new byte[n << 3];
            v.longs(from, n, out);
            for (int i = 0; i < n; i++) {
                assertEquals(v.valid(from + i) ? v.getLong(from + i) : 0L, little(out, i << 3));
            }
        }
        for (int column : new int[] {2, 8}) {
            ArrowVector v = chunk.column(column);
            byte[] bits = new byte[(n + 7) >>> 3];
            v.bits(from, n, bits);
            byte[] validity = new byte[(n + 7) >>> 3];
            Arrays.fill(validity, (byte) 0xFF);
            v.validity(from, n, validity);
            int nulls = 0;
            for (int i = 0; i < n; i++) {
                boolean valid = v.valid(from + i);
                nulls += valid ? 0 : 1;
                assertEquals(valid && v.getBoolean(from + i), (bits[i >>> 3] >>> (i & 7) & 1) == 1);
                assertEquals(valid, (validity[i >>> 3] >>> (i & 7) & 1) == 1);
            }
            assertEquals(nulls, v.nulls(from, n));
        }
        for (int column : new int[] {3, 9}) {
            ArrowVector v = chunk.column(column);
            byte[] ends = new byte[(n + 1) << 2];
            byte[] text = new byte[(int) v.textBytes(from, n)];
            v.texts(from, n, ends, text);
            for (int i = 0; i < n; i++) {
                if (v.valid(from + i)) {
                    int at = int32(ends, i << 2);
                    assertArrayEquals(v.getBytes(from + i),
                            Arrays.copyOfRange(text, at, int32(ends, (i + 1) << 2)));
                }
            }
        }
        ArrowVector decimal = chunk.column(4);
        byte[] wide = new byte[n << 4];
        decimal.decimals(from, n, wide);
        ArrowVector real = chunk.column(5);
        byte[] doubles = new byte[n << 3];
        real.doubles(from, n, doubles);
        ArrowVector list = chunk.column(6);
        byte[] ends = new byte[(n + 1) << 2];
        list.lists(from, n, ends);
        assertEquals(2L * n, list.listElements(from, n));
        for (int i = 0; i < n; i++) {
            assertEquals(new java.math.BigInteger(reversed(decimal.getFixed(from + i))).longValueExact(),
                    little(wide, i << 4));
            assertEquals(real.getDouble(from + i), Double.longBitsToDouble(little(doubles, i << 3)));
            assertEquals(2 * (i + 1), int32(ends, (i + 1) << 2));
            assertEquals(chunk.column(0).getLong(from + i) + 1,
                    list.child(0).getLong(list.elementsFrom(from) + 2 * i + 1));
        }
    }

    private static long little(byte[] bytes, int at) {
        return java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).getLong(at);
    }

    private static int int32(byte[] bytes, int at) {
        return java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(at);
    }

    @Test
    void everyKindOfParameter() throws Exception {
        connected(c -> {
            List<Object> row = rows(c, "SELECT ?, ?, ?, ?, ?, ?, ?, ?",
                    new ArrowValue.One(ArrowValue.Type.INT64, 41L), new ArrowValue.One(ArrowValue.Type.FLOAT64, 1.5),
                    new ArrowValue.One(ArrowValue.Type.BOOLEAN, true),
                    new ArrowValue.One(ArrowValue.Type.TEXT, "it''s \u00e9\u0000x"),
                    new ArrowValue.One(ArrowValue.Type.DATE, 19_724),
                    new ArrowValue.One(ArrowValue.Type.TIMESTAMP, 1_704_191_400_123_456L),
                    new ArrowValue.One(ArrowValue.Type.DECIMAL, new BigDecimal("-12345678901234567890.12")),
                    new ArrowValue.One(ArrowValue.Type.TEXT, null)).get(0);
            assertEquals(Arrays.asList(41L, 1.5, true, "it''s \u00e9\u0000x", 19_724L, 1_704_191_400_123_456L,
                    new BigDecimal("-12345678901234567890.12"), null), row);
            assertEquals(List.of(List.of(2L)), rows(c, "SELECT count(*) FROM range(10) t(i) WHERE i = ANY(?)",
                    new ArrowValue.Many(ArrowValue.Type.INT64, Arrays.asList(3L, null, 7L, 70L))));
            assertEquals(List.of(List.of(0L)), rows(c, "SELECT count(*) FROM range(10) t(i) WHERE 'x' || i = ANY(?)",
                    new ArrowValue.Many(ArrowValue.Type.TEXT, List.of())));
            assertEquals(List.of(List.of(1L)), rows(c, "SELECT count(*) FROM range(10) t(i) WHERE 'x' || i = ANY(?)",
                    new ArrowValue.Many(ArrowValue.Type.TEXT, List.of("", "x4", "none"))));
        });
        assertThrows(IllegalArgumentException.class, () -> new ArrowValue.One(ArrowValue.Type.INT64, "1"));
    }

    @Test
    void aScriptAChangeAndATransaction() throws Exception {
        connected(c -> {
            assertEquals(List.of(List.of(3L)), rows(c,
                    "CREATE TABLE t(i BIGINT); INSERT INTO t VALUES (1), (2), (3); SELECT count(*) FROM t"));
            assertEquals(2, update(c, "DELETE FROM t WHERE i > 1"));
            c.setAutoCommit(false);
            update(c, "INSERT INTO t VALUES (9)");
            c.rollback();
            update(c, "INSERT INTO t VALUES (4)");
            c.commit();
            c.setAutoCommit(true);
            assertEquals(List.of(List.of(1L), List.of(4L)), rows(c, "SELECT i FROM t ORDER BY i"));
        });
    }

    @Test
    void oneAnswerAtATimeOnAConnection_andItsCloseLetsAnOpenOneGo() throws Exception {
        try (AdbcDatabase database = driver.open(Map.of()); AdbcConnection c = database.connect();
                AdbcStatement st = c.statement(); AdbcStatement other = c.statement()) {
            st.sql("SELECT i FROM range(10000000) t(i)");
            AdbcResult open = st.query();
            assertTrue(open.next() != null);
            assertThrows(IllegalStateException.class, () -> other.sql("SELECT 1"));
            assertThrows(IllegalStateException.class, () -> c.setAutoCommit(false));
            open.close();
            other.sql("SELECT 1");
            c.setAutoCommit(false);
            c.rollback();
            AdbcResult left = st.query();
            assertTrue(left.next() != null);
            c.close();
            assertEquals(null, left.next(), "let go with its connection");
        }
    }

    /** A read-only connection reads as any other, each statement what was committed before it, and is refused a change to
     *  its database, in auto-commit and in a transaction of its caller's. A temporary table is its own to make. */
    @Test
    void aReadOnlyConnectionReads_andIsRefusedAChange() throws Exception {
        try (AdbcDatabase database = driver.open(Map.of("arrow_lossless_conversion", "true"));
                AdbcConnection writer = database.connect(); AdbcConnection c = database.connect(true)) {
            update(writer, "CREATE TABLE t(v BIGINT)");
            update(writer, "INSERT INTO t SELECT range FROM range(5000)");
            for (String change : List.of("INSERT INTO t VALUES (1)", "UPDATE t SET v = 1", "DELETE FROM t",
                    "DROP TABLE t", "CREATE TABLE u(v BIGINT)", "SELECT 1; DELETE FROM t", "DELETE FROM t; SELECT 1")) {
                AdbcException refused = assertThrows(AdbcException.class, () -> rows(c, change), change);
                assertTrue(refused.getMessage().contains("launched in read-only mode"), refused.getMessage());
            }
            assertEquals(5000L, count(c, "t"));
            try (AdbcStatement st = c.statement()) {
                st.sql("SELECT v FROM t");
                try (AdbcResult r = st.query(); ArrowChunk first = r.next()) {
                    assertEquals(0L, count(writer, "t WHERE v < 0"), "let go before its end");
                }
            }
            update(writer, "DELETE FROM t WHERE v = 0");
            assertEquals(4999L, count(c, "t"), "no transaction is left open between its statements");
            update(c, "CREATE TEMP TABLE mine AS SELECT 7::BIGINT AS v");
            assertEquals(1L, count(c, "mine"));

            c.setAutoCommit(false);
            assertEquals(4999L, count(c, "t"));
            update(writer, "DELETE FROM t WHERE v = 1");
            assertEquals(4999L, count(c, "t"), "one transaction, what it first read");
            assertThrows(AdbcException.class, () -> update(c, "DELETE FROM t"));
            c.rollback();
            c.setAutoCommit(true);
            assertEquals(4998L, count(c, "t"));
        }
    }

    private static long count(AdbcConnection c, String from) throws AdbcException {
        return (Long) rows(c, "SELECT count(*)::BIGINT FROM " + from).get(0).get(0);
    }

    @Test
    void theCurrentSchemaIsAskedOfTheDatabase() throws Exception {
        connected(c -> {
            assertEquals("main", c.currentSchema());
            String longer = "s".repeat(700);   // past the first room given it
            update(c, "CREATE SCHEMA " + longer);
            update(c, "SET schema = '" + longer + "'");
            assertEquals(longer, c.currentSchema());
        });
    }

    @Test
    void columnsDescribedWithoutARun() throws Exception {
        connected(c -> {
            try (AdbcStatement st = c.statement()) {
                st.sql("SELECT 1::BIGINT AS a, 2.5::DECIMAL(10,2) AS b, TIMESTAMP '2024-01-02' AS c");
                List<ArrowField> fields = st.describe();
                assertEquals(List.of("a", "b", "c"), fields.stream().map(ArrowField::name).toList());
                assertEquals(ArrowField.Kind.INTEGER, fields.get(0).kind());
                assertEquals(64, fields.get(0).width());
                assertEquals(List.of(10, 2), List.of(fields.get(1).precision(), fields.get(1).scale()));
                assertEquals(ArrowField.Unit.MICROSECOND, fields.get(2).unit());
                assertNull(fields.get(2).zone());
            }
        });
    }

    @Test
    void aFailureIsTheDatabasesOwnWhereverItComes() throws Exception {
        connected(c -> {
            AdbcException before = assertThrows(AdbcException.class, () -> rows(c, "SELECT * FROM nowhere"));
            assertTrue(String.valueOf(before.getMessage()).contains("nowhere"), before.getMessage());
            assertFalse(before.cancelled());
            // a cell that fails long after the first chunk: the read ends with it, its rows before handed on
            try (AdbcStatement st = c.statement()) {
                st.sql("SELECT CASE WHEN i = 200000 THEN error('late') ELSE i END FROM range(300000) t(i)");
                try (AdbcResult r = st.query()) {
                    AdbcException late = assertThrows(AdbcException.class, () -> rows(r));
                    // (DuckDB now and then answers the interrupt that failure raised for its other threads in its
                    // place: core's route runs the statement again for it)
                    assertTrue(List.of("INTERRUPT Error: Interrupted!", "Invalid Input Error: late")
                            .contains(String.valueOf(late.getMessage())), late.getMessage());
                    assertFalse(late.cancelled());
                    assertTrue(late.status() != 0, "a failure after the first chunk has its status too");
                }
            }
            assertEquals(List.of(List.of(1L)), rows(c, "SELECT 1::BIGINT"));
            AdbcException cut = assertThrows(AdbcException.class, () -> rows(c, "SELECT 1\u0000 + 1"));
            assertTrue(String.valueOf(cut.getMessage()).contains("U+0000"), cut.getMessage());
        });
        AdbcException option = assertThrows(AdbcException.class,
                () -> driver.open(Map.of("no_such_setting", "secret")).close());
        assertFalse(String.valueOf(option.getMessage()).contains("secret"), option.getMessage());
    }

    @Test
    void aCancelFromAnotherThreadEndsTheRead() throws Exception {
        connected(c -> {
            try (AdbcStatement st = c.statement()) {
                st.sql("SELECT sum(a.i * b.i) FROM range(1000000) a(i), range(1000000) b(i)");
                CompletableFuture<Void> cancel = CompletableFuture.runAsync(() -> {
                    try {
                        st.cancel();
                    } catch (AdbcException e) {
                        throw new IllegalStateException(e);
                    }
                }, CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS));
                long began = System.nanoTime();
                AdbcException ended = assertThrows(AdbcException.class, () -> {
                    try (AdbcResult r = st.query()) {
                        rows(r);
                    }
                });
                cancel.get(10, TimeUnit.SECONDS);
                assertTrue(ended.cancelled(), ended.status() + " " + ended.getMessage());
                assertTrue(System.nanoTime() - began < 10_000_000_000L, "the read outlived its cancel");
            }
            assertEquals(List.of(List.of(1L)), rows(c, "SELECT 1::BIGINT"));
        });
        connected(c -> {
            AdbcStatement st = c.statement();
            st.close();
            st.close();
            st.cancel();   // closed: nothing to stop
        });
    }

    @Test
    void aLibraryThatIsNoDriverIsRefusedByName() {
        AdbcException e = assertThrows(AdbcException.class,
                () -> AdbcDriver.load(Runfile.property("legend.duckdb.library.rlocation"), "no_such_init"));
        assertTrue(String.valueOf(e.getMessage()).contains("no_such_init"), e.getMessage());
    }
}
