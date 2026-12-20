// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_DOUBLE_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_FLOAT_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_LONG_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_SHORT_UNALIGNED;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * One column of a chunk, or a part of one, read in place ({@code ArrowArray}): whether a row is null, a row's value,
 * and rows copied whole into a caller's bytes, little-endian, in the layouts Arrow gives a column (a validity bitmap
 * whose set bit is a value, eight bytes an integer, a bit a boolean, a text column's ends and bytes). A null row's
 * bytes are written as zero, never as whatever the driver left under it. Every row is the column's own, from 0: where
 * an array is a slice of a longer one (its {@code offset}) is this class's to know.
 */
public final class ArrowVector {

    private static final ValueLayout.OfLong LE_LONG = JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt LE_INT = JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private final MemorySegment array;
    private final ArrowField field;
    /** Where row 0 stands in the buffers. */
    private final long base;
    /** The validity bitmap, NULL where no row is null. */
    private final MemorySegment validity;
    /** The values, or a text's, a binary's or a list's offsets; NULL for a kind with no buffer of its own. */
    private final MemorySegment data;
    /** A text's or a binary's bytes, else NULL. */
    private final MemorySegment bytes;

    /** {@code array}'s cells, of {@code field}, row 0 being the array's own row {@code from} (a slice's parts are read
     *  from where the slice begins). */
    ArrowVector(MemorySegment array, ArrowField field, long from) {
        this.array = array.reinterpret(Adbc.ARRAY_BYTES);
        this.field = field;
        this.base = this.array.get(JAVA_LONG, Adbc.ARRAY_OFFSET) + from;
        int count = Math.toIntExact(this.array.get(JAVA_LONG, Adbc.ARRAY_BUFFER_COUNT));
        MemorySegment buffers = this.array.get(ADDRESS, Adbc.ARRAY_BUFFERS).reinterpret(8L * count);
        boolean noNulls = this.array.get(JAVA_LONG, Adbc.ARRAY_NULL_COUNT) == 0;
        this.validity = count == 0 || noNulls ? MemorySegment.NULL : whole(buffers.getAtIndex(ADDRESS, 0));
        this.data = count > 1 ? whole(buffers.getAtIndex(ADDRESS, 1)) : MemorySegment.NULL;
        this.bytes = count > 2 ? whole(buffers.getAtIndex(ADDRESS, 2)) : MemorySegment.NULL;
    }

    private static MemorySegment whole(MemorySegment buffer) {
        return buffer.equals(MemorySegment.NULL) ? MemorySegment.NULL : buffer.reinterpret(Long.MAX_VALUE);
    }

    /** What the cells are. */
    public ArrowField field() {
        return field;
    }

    // ---- one row -------------------------------------------------------------------------------------------------

    /** Whether row {@code row} holds a value. */
    public boolean valid(int row) {
        if (field.kind() == ArrowField.Kind.NULL) {
            return false;
        }
        return validity.equals(MemorySegment.NULL) || bit(validity, base + row);
    }

    private static boolean bit(MemorySegment bits, long at) {
        return (bits.get(JAVA_BYTE, at >>> 3) >>> (at & 7) & 1) != 0;
    }

    public boolean getBoolean(int row) {
        return field.width() == 8 ? data.get(JAVA_BYTE, base + row) != 0 : bit(data, base + row);
    }

    /** An integer's value, a date's days, a time's or a timestamp's count of its units. An unsigned one of 64 bits
     *  past a long's range is its 64 bits, for the caller to read as unsigned. */
    public long getLong(int row) {
        return whole(base + row, integerBytes(), field.kind() == ArrowField.Kind.UNSIGNED);
    }

    private long whole(long at, int width, boolean unsigned) {
        return switch (width) {
            case 1 -> unsigned ? data.get(JAVA_BYTE, at) & 0xFFL : data.get(JAVA_BYTE, at);
            case 2 -> unsigned ? data.get(JAVA_SHORT_UNALIGNED, at << 1) & 0xFFFFL : data.get(JAVA_SHORT_UNALIGNED, at << 1);
            case 4 -> unsigned ? data.get(JAVA_INT_UNALIGNED, at << 2) & 0xFFFF_FFFFL : data.get(JAVA_INT_UNALIGNED, at << 2);
            default -> data.get(JAVA_LONG_UNALIGNED, at << 3);
        };
    }

    /** The bytes a cell of a whole number takes: an integer's, a date's, a time's, a timestamp's, a duration's. */
    private int integerBytes() {
        return switch (field.kind()) {
            case INTEGER, UNSIGNED, TIME -> field.width() >>> 3;
            case DATE, INTERVAL_MONTHS -> 4;
            case DATE_MILLIS, TIMESTAMP, DURATION -> 8;
            default -> throw new IllegalStateException("Arrow type '" + field.format() + "' holds no whole number");
        };
    }

    /** A float's value: a half, a single or a double, each exactly a double. */
    public double getDouble(int row) {
        long at = base + row;
        return switch (field.width()) {
            case 16 -> Float.float16ToFloat(data.get(JAVA_SHORT_UNALIGNED, at << 1));
            case 32 -> data.get(JAVA_FLOAT_UNALIGNED, at << 2);
            default -> data.get(JAVA_DOUBLE_UNALIGNED, at << 3);
        };
    }

    /** A single's value as it is held. */
    public float getFloat(int row) {
        return data.get(JAVA_FLOAT_UNALIGNED, (base + row) << 2);
    }

    /** A decimal's unscaled value, or a fixed-width binary's, as its bytes in the platform's order. */
    public byte[] getFixed(int row) {
        int width = field.kind() == ArrowField.Kind.DECIMAL ? field.width() >>> 3 : field.width();
        byte[] out = new byte[width];
        MemorySegment.copy(data, JAVA_BYTE, (base + row) * width, out, 0, width);
        return out;
    }

    /** Row {@code row} of Arrow's own UUID ({@code arrow.uuid}): sixteen bytes, the first digit's first. */
    public java.util.UUID getUuid(int row) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(getFixed(row));
        return new java.util.UUID(b.getLong(), b.getLong());
    }

    /** The low 64 bits of a 128-bit cell. */
    public long getLower(int row) {
        return data.get(LE_LONG, (base + row) << 4);
    }

    /** The high 64 bits of a 128-bit cell. */
    public long getUpper(int row) {
        return data.get(LE_LONG, ((base + row) << 4) + 8);
    }

    /** An interval of months, days and nanoseconds ({@code "tin"}), or of days and milliseconds ({@code "tiD"}, its
     *  months 0 and its milliseconds as nanoseconds). */
    public Interval getInterval(int row) {
        long at = base + row;
        if (field.kind() == ArrowField.Kind.INTERVAL_MONTHS_DAYS_NANOS) {
            long cell = at << 4;
            return new Interval(data.get(JAVA_INT_UNALIGNED, cell), data.get(JAVA_INT_UNALIGNED, cell + 4),
                    data.get(JAVA_LONG_UNALIGNED, cell + 8));
        }
        long cell = at << 3;
        return new Interval(0, data.get(JAVA_INT_UNALIGNED, cell),
                data.get(JAVA_INT_UNALIGNED, cell + 4) * 1_000_000L);
    }

    /** An interval as Arrow holds one: three counts, none turned into another. */
    public record Interval(int months, int days, long nanos) {
    }

    /** A text's or a binary's bytes. */
    public byte[] getBytes(int row) {
        long from = offset(row);
        byte[] out = new byte[Math.toIntExact(offset(row + 1) - from)];
        MemorySegment.copy(bytes, JAVA_BYTE, from, out, 0, out.length);
        return out;
    }

    public String getString(int row) {
        return new String(getBytes(row), StandardCharsets.UTF_8);
    }

    /** Where row {@code row}'s text, bytes or elements begin (and the row before's end). */
    private long offset(int row) {
        long at = base + row;
        return field.width() == 64 ? data.get(JAVA_LONG_UNALIGNED, at << 3) : data.get(JAVA_INT_UNALIGNED, at << 2);
    }

    /** A list's, a fixed-length list's or a map's first element among {@link #child(int) child 0}'s rows. */
    public int elementsFrom(int row) {
        return field.kind() == ArrowField.Kind.FIXED_LIST ? Math.multiplyExact(row, field.width())
                : Math.toIntExact(offset(row));
    }

    /** How many elements row {@code row}'s list, or entries its map, holds. */
    public int elements(int row) {
        return field.kind() == ArrowField.Kind.FIXED_LIST ? field.width()
                : Math.toIntExact(offset(row + 1) - offset(row));
    }

    /** A part's cells: a list's elements (0), a struct's field, a map's entries (0, a struct of key and value). A
     *  struct's and a fixed-length list's parts begin where this one's row 0 does; a list's and a map's are found by
     *  {@link #elementsFrom}. */
    public ArrowVector child(int index) {
        MemorySegment children = array.get(ADDRESS, Adbc.ARRAY_CHILDREN).reinterpret(8L * field.children().size());
        long from = switch (field.kind()) {
            case STRUCT -> base;
            case FIXED_LIST -> base * field.width();
            default -> 0;
        };
        return new ArrowVector(children.getAtIndex(ADDRESS, index), field.children().get(index), from);
    }

    /** The values the cells are places among ({@link ArrowField#dictionary}). */
    public ArrowVector dictionary() {
        ArrowField values = field.dictionary();
        if (values == null) {
            throw new IllegalStateException("Arrow column '" + field.name() + "' has no dictionary");
        }
        return new ArrowVector(array.get(ADDRESS, Adbc.ARRAY_DICTIONARY), values, 0);
    }

    // ---- rows [from, from + n) copied whole ----------------------------------------------------------------------

    /** How many of the rows are null. */
    public int nulls(int from, int n) {
        if (field.kind() == ArrowField.Kind.NULL) {
            return n;
        }
        if (validity.equals(MemorySegment.NULL)) {
            return 0;
        }
        int nulls = 0;
        long row = base + from;
        long end = row + n;
        while (row < end) {
            int bit = (int) (row & 7);
            int take = (int) Math.min(8 - bit, end - row);
            int mask = ((1 << take) - 1) << bit;
            nulls += take - Integer.bitCount(validity.get(JAVA_BYTE, row >>> 3) & mask);
            row += take;
        }
        return nulls;
    }

    /** The rows' validity as bits {@code [0, n)} of {@code out}, which the caller hands with every bit set: only a
     *  null row's bit is cleared. */
    public void validity(int from, int n, byte[] out) {
        if (field.kind() == ArrowField.Kind.NULL) {
            for (int i = 0; i < n; i++) {
                out[i >>> 3] &= (byte) ~(1 << (i & 7));
            }
            return;
        }
        if (validity.equals(MemorySegment.NULL)) {
            return;
        }
        long first = base + from;
        if ((first & 7) == 0) {
            int whole = n >>> 3;
            MemorySegment.copy(validity, JAVA_BYTE, first >>> 3, out, 0, whole);
            int rest = n & 7;
            if (rest != 0) {
                out[whole] = (byte) (validity.get(JAVA_BYTE, (first >>> 3) + whole) | 0xFF << rest);
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            if (!bit(validity, first + i)) {
                out[i >>> 3] &= (byte) ~(1 << (i & 7));
            }
        }
    }

    /** The rows of a column of {@code width} bytes a row, as they are held (an integer, a double or a timestamp at 8;
     *  a 128-bit decimal at 16, its low half first). */
    public void fixed(int width, int from, int n, byte[] out) {
        MemorySegment.copy(data, JAVA_BYTE, width * (base + from), out, 0, width * n);
        if (nulls(from, n) != 0) {
            for (int i = 0; i < n; i++) {
                if (!valid(from + i)) {
                    java.util.Arrays.fill(out, i * width, (i + 1) * width, (byte) 0);
                }
            }
        }
    }

    /** The rows of a whole-number column, each as eight bytes: sign-extended, or an unsigned one's value. */
    public void longs(int from, int n, byte[] out) {
        int width = integerBytes();
        if (width == 8) {
            fixed(8, from, n, out);
            return;
        }
        boolean unsigned = field.kind() == ArrowField.Kind.UNSIGNED;
        MemorySegment to = MemorySegment.ofArray(out);
        boolean nulls = nulls(from, n) != 0;
        for (int i = 0; i < n; i++) {
            int row = from + i;
            to.set(LE_LONG, (long) i << 3, nulls && !valid(row) ? 0 : whole(base + row, width, unsigned));
        }
    }

    /** The rows of a float column, each as a double's eight bytes. */
    public void doubles(int from, int n, byte[] out) {
        if (field.width() == 64) {
            fixed(8, from, n, out);
            return;
        }
        MemorySegment to = MemorySegment.ofArray(out);
        boolean nulls = nulls(from, n) != 0;
        for (int i = 0; i < n; i++) {
            int row = from + i;
            to.set(LE_LONG, (long) i << 3,
                    nulls && !valid(row) ? 0 : Double.doubleToRawLongBits(getDouble(row)));
        }
    }

    /** The rows of a decimal column of 32, 64 or 128 bits, each as sixteen bytes, sign-extended. */
    public void decimals(int from, int n, byte[] out) {
        if (field.width() == 128) {
            fixed(16, from, n, out);
            return;
        }
        MemorySegment to = MemorySegment.ofArray(out);
        boolean nulls = nulls(from, n) != 0;
        for (int i = 0; i < n; i++) {
            int row = from + i;
            long at = base + row;
            long v = nulls && !valid(row) ? 0
                    : field.width() == 32 ? data.get(JAVA_INT_UNALIGNED, at << 2) : data.get(JAVA_LONG_UNALIGNED, at << 3);
            to.set(LE_LONG, (long) i << 4, v);
            to.set(LE_LONG, ((long) i << 4) + 8, v >> 63);
        }
    }

    /** The rows of a boolean column as bits {@code [0, n)} of {@code out}, which the caller hands with every bit
     *  clear: a true row's bit is set. */
    public void bits(int from, int n, byte[] out) {
        boolean nulls = nulls(from, n) != 0;
        long first = base + from;
        if (!nulls && field.width() == 1 && (first & 7) == 0) {
            int whole = n >>> 3;
            MemorySegment.copy(data, JAVA_BYTE, first >>> 3, out, 0, whole);
            int rest = n & 7;
            if (rest != 0) {
                out[whole] = (byte) (data.get(JAVA_BYTE, (first >>> 3) + whole) & (1 << rest) - 1);
            }
            return;
        }
        for (int i = 0; i < n; i++) {
            if (getBoolean(from + i) && !(nulls && !valid(from + i))) {
                out[i >>> 3] |= (byte) (1 << (i & 7));
            }
        }
    }

    /** How many bytes the rows' texts take together: what stands between the first's beginning and the last's end
     *  (a null row may hold bytes, which no row's text is). */
    public long textBytes(int from, int n) {
        return offset(from + n) - offset(from);
    }

    /** The rows of a text column: their bytes one after another in {@code out} (which holds {@link #textBytes} of
     *  them), and where row {@code i}'s end as the {@code i + 1}-th int32 of {@code ends} (the first is the caller's
     *  0). */
    public void texts(int from, int n, byte[] ends, byte[] out) {
        long first = ends(from, n, ends);
        if (out.length != 0) {
            MemorySegment.copy(bytes, JAVA_BYTE, first, out, 0, (int) textBytes(from, n));
        }
    }

    /** How many elements the rows' lists, or entries their maps, hold together, standing one after another among
     *  child 0's rows from {@link #elementsFrom}{@code (from)}; a null row may hold some, which no row's are. */
    public long listElements(int from, int n) {
        return field.kind() == ArrowField.Kind.FIXED_LIST ? (long) field.width() * n : offset(from + n) - offset(from);
    }

    /** Where row {@code i}'s elements end among {@link #listElements}, as the {@code i + 1}-th int32 of {@code ends}
     *  (the first is the caller's 0). */
    public void lists(int from, int n, byte[] ends) {
        if (field.kind() != ArrowField.Kind.FIXED_LIST) {
            ends(from, n, ends);
            return;
        }
        MemorySegment to = MemorySegment.ofArray(ends);
        for (int i = 1; i <= n; i++) {
            to.set(LE_INT, (long) i << 2, i * field.width());
        }
    }

    /** The rows' ends counted from the first's beginning, which is answered. */
    private long ends(int from, int n, byte[] ends) {
        MemorySegment to = MemorySegment.ofArray(ends);
        long first = offset(from);
        for (int i = 1; i <= n; i++) {
            to.set(LE_INT, (long) i << 2, (int) (offset(from + i) - first));
        }
        return first;
    }
}
