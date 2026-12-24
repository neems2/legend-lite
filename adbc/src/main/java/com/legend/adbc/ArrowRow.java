// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE;
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import com.legend.base.Nullable;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A statement's parameters as Arrow asks for them: one row, a column a parameter, in memory of the statement's own.
 * Arrow hands a structure over with the function that releases it, so a driver may move one and release it when it is
 * done: this row's do what the interface asks, mark it released, and free nothing, its memory being freed with the
 * statement. That function is the binding's one call from C into Java, and this class the one that makes it.
 */
record ArrowRow(MemorySegment schema, MemorySegment array) {

    static ArrowRow of(Arena arena, List<ArrowValue> values) throws AdbcException {
        List<MemorySegment> schemas = new ArrayList<>(values.size());
        List<MemorySegment> arrays = new ArrayList<>(values.size());
        for (ArrowValue value : values) {
            switch (value) {
                case ArrowValue.One one -> {
                    // (a list of one null: List.of holds none)
                    List<@Nullable Object> cell = Collections.singletonList(one.value());
                    schemas.add(schema(arena, format(one.type(), cell), List.of()));
                    arrays.add(column(arena, one.type(), cell));
                }
                case ArrowValue.None none -> {
                    schemas.add(schema(arena, "n", List.of()));
                    arrays.add(array(arena, 1, 1, List.of(), List.of()));
                }
                case ArrowValue.Many many -> {
                    schemas.add(schema(arena, "+l", List.of(schema(arena, format(many.element(), many.values()),
                            List.of()))));
                    MemorySegment ends = arena.allocate(JAVA_INT, 2);
                    ends.setAtIndex(JAVA_INT, 1, many.values().size());
                    arrays.add(array(arena, 1, 0, List.of(MemorySegment.NULL, ends),
                            List.of(column(arena, many.element(), many.values()))));
                }
            }
        }
        return new ArrowRow(schema(arena, "+s", schemas),
                array(arena, 1, 0, List.of(MemorySegment.NULL), arrays));
    }

    /** {@code type}'s Arrow format for {@code cells}: a decimal's the digits and the scale its values need. */
    private static String format(ArrowValue.Type type, List<? extends @Nullable Object> cells) throws AdbcException {
        if (type != ArrowValue.Type.DECIMAL) {
            return type.format;
        }
        int scale = scale(cells);
        int digits = 1;
        for (Object cell : cells) {
            if (cell instanceof BigDecimal d) {
                digits = Math.max(digits, Math.max(d.setScale(scale).precision(), scale));
            }
        }
        if (digits > 38) {
            throw new AdbcException(0, null, "a decimal parameter of " + digits + " digits: a 128-bit decimal holds 38");
        }
        return "d:" + digits + "," + scale;
    }

    private static int scale(List<? extends @Nullable Object> cells) {
        int scale = 0;
        for (Object cell : cells) {
            if (cell instanceof BigDecimal d) {
                scale = Math.max(scale, d.scale());
            }
        }
        return scale;
    }

    /** {@code cells} as a column of {@code type}. */
    private static MemorySegment column(Arena arena, ArrowValue.Type type, List<? extends @Nullable Object> cells) {
        int n = cells.size();
        int nulls = (int) cells.stream().filter(java.util.Objects::isNull).count();
        MemorySegment validity = MemorySegment.NULL;
        if (nulls > 0) {
            validity = arena.allocate((n + 7L) >>> 3);
            for (int i = 0; i < n; i++) {
                if (cells.get(i) != null) {
                    set(validity, i);
                }
            }
        }
        List<MemorySegment> buffers = new ArrayList<>();
        buffers.add(validity);
        switch (type) {
            case BOOLEAN -> {
                MemorySegment bits = arena.allocate((n + 7L) >>> 3);
                for (int i = 0; i < n; i++) {
                    if (cells.get(i) instanceof Boolean b && b) {
                        set(bits, i);
                    }
                }
                buffers.add(bits);
            }
            case INT64, TIMESTAMP -> {
                MemorySegment values = arena.allocate(JAVA_LONG, n);
                for (int i = 0; i < n; i++) {
                    values.setAtIndex(JAVA_LONG, i, cells.get(i) instanceof Long v ? v : 0L);
                }
                buffers.add(values);
            }
            case FLOAT64 -> {
                MemorySegment values = arena.allocate(JAVA_DOUBLE, n);
                for (int i = 0; i < n; i++) {
                    values.setAtIndex(JAVA_DOUBLE, i, cells.get(i) instanceof Double v ? v : 0d);
                }
                buffers.add(values);
            }
            case DATE -> {
                MemorySegment values = arena.allocate(JAVA_INT, n);
                for (int i = 0; i < n; i++) {
                    values.setAtIndex(JAVA_INT, i, cells.get(i) instanceof Integer v ? v : 0);
                }
                buffers.add(values);
            }
            case DECIMAL -> {
                int scale = scale(cells);
                MemorySegment values = arena.allocate(16L * n, 16);
                for (int i = 0; i < n; i++) {
                    if (cells.get(i) instanceof BigDecimal d) {
                        BigInteger v = d.setScale(scale).unscaledValue();
                        values.set(JAVA_LONG, 16L * i, v.longValue());
                        values.set(JAVA_LONG, 16L * i + 8, v.shiftRight(64).longValue());
                    }
                }
                buffers.add(values);
            }
            case TEXT -> {
                MemorySegment ends = arena.allocate(JAVA_INT, n + 1L);
                List<byte[]> texts = new ArrayList<>(n);
                int at = 0;
                for (int i = 0; i < n; i++) {
                    byte[] text = cells.get(i) instanceof String s ? s.getBytes(StandardCharsets.UTF_8) : new byte[0];
                    texts.add(text);
                    at = Math.addExact(at, text.length);
                    ends.setAtIndex(JAVA_INT, i + 1L, at);
                }
                MemorySegment bytes = arena.allocate(Math.max(at, 1));
                long to = 0;
                for (byte[] text : texts) {
                    MemorySegment.copy(text, 0, bytes, JAVA_BYTE, to, text.length);
                    to += text.length;
                }
                buffers.add(ends);
                buffers.add(bytes);
            }
        }
        return array(arena, n, nulls, buffers, List.of());
    }

    private static void set(MemorySegment bits, int i) {
        bits.set(JAVA_BYTE, i >>> 3, (byte) (bits.get(JAVA_BYTE, i >>> 3) | 1 << (i & 7)));
    }

    private static MemorySegment schema(Arena arena, String format, List<MemorySegment> children) {
        MemorySegment s = arena.allocate(Adbc.SCHEMA_BYTES, 8);
        s.set(ADDRESS, Adbc.SCHEMA_FORMAT, arena.allocateFrom(format));
        s.set(ADDRESS, Adbc.SCHEMA_NAME, arena.allocateFrom(""));
        s.set(JAVA_LONG, Adbc.SCHEMA_FLAGS, Adbc.FLAG_NULLABLE);
        s.set(JAVA_LONG, Adbc.SCHEMA_CHILD_COUNT, children.size());
        s.set(ADDRESS, Adbc.SCHEMA_CHILDREN, pointers(arena, children));
        s.set(ADDRESS, Adbc.SCHEMA_RELEASE, Released.SCHEMA);
        return s;
    }

    private static MemorySegment array(Arena arena, long length, long nulls, List<MemorySegment> buffers,
            List<MemorySegment> children) {
        MemorySegment a = arena.allocate(Adbc.ARRAY_BYTES, 8);
        a.set(JAVA_LONG, Adbc.ARRAY_LENGTH, length);
        a.set(JAVA_LONG, Adbc.ARRAY_NULL_COUNT, nulls);
        a.set(JAVA_LONG, Adbc.ARRAY_BUFFER_COUNT, buffers.size());
        a.set(JAVA_LONG, Adbc.ARRAY_CHILD_COUNT, children.size());
        a.set(ADDRESS, Adbc.ARRAY_BUFFERS, pointers(arena, buffers));
        a.set(ADDRESS, Adbc.ARRAY_CHILDREN, pointers(arena, children));
        a.set(ADDRESS, Adbc.ARRAY_RELEASE, Released.ARRAY);
        return a;
    }

    private static MemorySegment pointers(Arena arena, List<MemorySegment> to) {
        if (to.isEmpty()) {
            return MemorySegment.NULL;
        }
        MemorySegment all = arena.allocate(ADDRESS, to.size());
        for (int i = 0; i < to.size(); i++) {
            all.setAtIndex(ADDRESS, i, to.get(i));
        }
        return all;
    }

    /** The two functions a structure of this row is released by, made once a process. */
    private static final class Released {

        static final MemorySegment SCHEMA = function("schema");
        static final MemorySegment ARRAY = function("array");

        private static MemorySegment function(String method) {
            try {
                return Adbc.LINKER.upcallStub(MethodHandles.lookup().findStatic(Released.class, method,
                        MethodType.methodType(void.class, MemorySegment.class)), FunctionDescriptor.ofVoid(ADDRESS),
                        Arena.global());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        static void schema(MemorySegment s) {
            s.reinterpret(Adbc.SCHEMA_BYTES).set(ADDRESS, Adbc.SCHEMA_RELEASE, MemorySegment.NULL);
        }

        static void array(MemorySegment a) {
            a.reinterpret(Adbc.ARRAY_BYTES).set(ADDRESS, Adbc.ARRAY_RELEASE, MemorySegment.NULL);
        }
    }
}
