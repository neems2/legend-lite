// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.duckdb.Duck;
import com.legend.duckdb.DuckChunk;
import com.legend.duckdb.DuckResult;
import com.legend.duckdb.DuckType;
import com.legend.duckdb.DuckVector;
import com.legend.executionplan.ExecutionPlan;
import com.legend.values.PureDateLiteral;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DUCKDB'S DECODE, READ THROUGH ITS C LIBRARY (the serving path's step 8; docs/records/serving-path-2026-12-11/PLAN.md
 * D16): a typed row's cell read off DuckDB's chunk ({@link DuckChunk}: one vector a column, read in place) by the
 * plan's column, as {@link JdbcDecode} reads it off DuckDB's JDBC driver -- the same rules, so a plan answers the same
 * cells on either. Each vector's value is first the object DuckDB's JDBC driver handed for it ({@link #object}: its
 * {@code getObject}, a timestamp as the {@code java.time} the reader re-read it as, a JSON cell as its text
 * ({@link JdbcDecode.JsonText}), a list as its elements ({@link JdbcDecode.Items}), a struct as its attributes, a map
 * as its ordered entries) or, under a text slot, the text that driver's {@code getString} gave ({@link #text}); then
 * {@link JdbcDecode#decode} reads it to the carrier, nothing computed (Charter C1.2). The common cases -- an integral
 * slot over an integer, a floating slot over a double, a text slot over a text, a date-time slot over a timestamp --
 * are read to the carrier at once, the value the decode would give, without the object between.
 *
 * <p>A type the driver's objects carry nothing for here is refused by name, never guessed (AGENTS.md invariant 4): a
 * UNION (its members' types are not read), and a list, an array, a struct, a map or a union under a text slot (the
 * driver wrote its own text for them, which no plan reads).
 */
final class DuckDbDecode {

    private DuckDbDecode() {
    }

    /**
     * One statement's read of its rows: each column's read chosen once from its slot's kind and the type the result
     * answers, before the first row ({@link JdbcDecode.Reader}'s rule), then every chunk's rows read by them.
     */
    static final class Reader {
        private final List<ExecutionPlan.Column> columns;
        private final List<DuckResult.Column> answered;
        private final DatabaseConnector.Decoding driver;
        private final JdbcDecode.Kind[] kinds;
        private final Read[] reads;
        /** The physical column of each name, the first of it (JDBC's {@code findColumn}): a tagged column's slots. */
        private final Map<String, Integer> byName = new HashMap<>();

        Reader(List<ExecutionPlan.Column> columns, List<DuckResult.Column> answered,
                DatabaseConnector.Decoding driver) {
            this.columns = List.copyOf(columns);
            this.answered = List.copyOf(answered);
            this.driver = driver;
            this.kinds = new JdbcDecode.Kind[columns.size()];
            this.reads = new Read[columns.size()];
            for (int i = 0; i < answered.size(); i++) {
                byName.putIfAbsent(answered.get(i).name().toLowerCase(java.util.Locale.ROOT), i);
            }
            for (int i = 0; i < kinds.length; i++) {
                ExecutionPlan.Column c = columns.get(i);
                kinds[i] = JdbcDecode.Kind.of(com.legend.result.RowDecode.slotWord(c.slot()));
                reads[i] = kinds[i] == JdbcDecode.Kind.TAGGED ? TAGGED : read(c, kinds[i], answered.get(i).type(), driver);
            }
        }

        /** Each of {@code chunk}'s rows' cells, one per column, handed to {@code cells} in order; the run's control
         *  checked before each row (a stopped run reads no further row). */
        void rows(DuckChunk chunk, Statements.Cells cells, com.legend.base.RunControl control)
                throws java.io.IOException {
            int n = chunk.size();
            DuckVector[] vectors = new DuckVector[answered.size()];
            for (int i = 0; i < vectors.length; i++) {
                vectors[i] = chunk.vector(i);
            }
            Node[] nodes = new Node[answered.size()];
            for (int row = 0; row < n; row++) {
                control.check();
                List<Object> out = new ArrayList<>(kinds.length);
                for (int i = 0; i < kinds.length; i++) {
                    ExecutionPlan.Column c = columns.get(i);
                    try {
                        if (reads[i] == TAGGED) {
                            out.add(tagged(vectors, nodes, i, row, c));
                        } else {
                            if (nodes[i] == null) {
                                nodes[i] = new Node(vectors[i], answered.get(i).type());
                            }
                            out.add(nodes[i].vector.valid(row) ? reads[i].cell(nodes[i], row) : null);
                        }
                    } catch (SQLException | java.time.DateTimeException e) {
                        throw new IllegalStateException("column '" + c.name() + "': DuckDB's "
                                + answered.get(i).type().sqlName() + " cell is not read: " + e.getMessage(), e);
                    }
                }
                cells.row(out);
            }
        }

        /** A tagged column (docs/RESULTS_AND_RENDERERS_2026_10_22.md §5a) at physical column {@code i}: its cell the
         *  tag, the slot's index; the value in that slot's column beside it, read with the slot's own type
         *  ({@code JdbcDecode.tagged}'s rule). */
        private @com.legend.base.Nullable Object tagged(DuckVector[] vectors, Node[] nodes, int i, int row,
                ExecutionPlan.Column c) throws SQLException {
            Object tag = cell(vectors, nodes, i, row, com.legend.result.RowDecode.tagOf(c));
            if (tag == null) {
                return null;
            }
            int index = ((Number) tag).intValue();
            ExecutionPlan.Column slot = com.legend.result.RowDecode.taggedSlot(c, index);
            Integer at = byName.get(slot.name().toLowerCase(java.util.Locale.ROOT));
            if (at == null) {
                throw new IllegalStateException("the row's tagged column '" + c.name() + "' names slot " + slot.name()
                        + ", and the statement answers no column of that name");
            }
            Object value = cell(vectors, nodes, at, row, slot);
            if (value == null) {
                throw new IllegalStateException("the row's tagged column '" + c.name() + "' names slot "
                        + slot.name() + ", and that slot's column is null");
            }
            return new com.legend.result.TaggedCell(index, java.util.Objects.requireNonNull(
                    com.legend.result.RowDecode.presented(value, slot)));
        }

        /** Physical column {@code at}'s cell at {@code row} as the cell of {@code c}, read by its own kind. */
        private @com.legend.base.Nullable Object cell(DuckVector[] vectors, Node[] nodes, int at, int row,
                ExecutionPlan.Column c) throws SQLException {
            if (nodes[at] == null) {
                nodes[at] = new Node(vectors[at], answered.get(at).type());
            }
            Node node = nodes[at];
            if (!node.vector.valid(row)) {
                return null;
            }
            JdbcDecode.Kind kind = JdbcDecode.Kind.of(com.legend.result.RowDecode.slotWord(c.slot()));
            Object v = kind.readsObject() ? object(node, row) : text(node, row);
            return JdbcDecode.decode(v, c, kind, driver);
        }
    }

    /** A column's read of a valid cell (a null is read before it). */
    @FunctionalInterface
    private interface Read {
        @com.legend.base.Nullable Object cell(Node node, int row) throws SQLException;
    }

    /** A tagged column's mark: read with its row, never alone ({@link Reader#tagged}). */
    private static final Read TAGGED = (n, row) -> {
        throw new IllegalStateException("a tagged cell is read with its row (its slot columns stand beside it)");
    };

    /** The read of a column of {@code c}, of slot kind {@code kind}, over cells of DuckDB's {@code type}: the carrier
     *  at once where the decode would give it from the driver's object unchanged, else the driver's object (or text)
     *  through {@link JdbcDecode#decode}. */
    private static Read read(ExecutionPlan.Column c, JdbcDecode.Kind kind, DuckType type,
            DatabaseConnector.Decoding driver) {
        int id = type.id();
        switch (kind) {
            case INTEGRAL -> {
                switch (id) {
                    case Duck.BIGINT, Duck.UINTEGER -> {
                        return id == Duck.BIGINT ? (n, row) -> n.vector.getLong(row)
                                : (n, row) -> Integer.toUnsignedLong(n.vector.getInt(row));
                    }
                    case Duck.INTEGER -> {
                        return (n, row) -> (long) n.vector.getInt(row);
                    }
                    case Duck.SMALLINT -> {
                        return (n, row) -> (long) n.vector.getShort(row);
                    }
                    case Duck.TINYINT -> {
                        return (n, row) -> (long) n.vector.getByte(row);
                    }
                    default -> {
                    }
                }
            }
            case FLOATING -> {
                if (id == Duck.DOUBLE) {
                    return (n, row) -> n.vector.getDouble(row);
                }
            }
            case BOOLEAN -> {
                if (id == Duck.BOOLEAN) {
                    return (n, row) -> n.vector.getBoolean(row);
                }
            }
            case TEXT -> {
                if (id == Duck.VARCHAR) {
                    return (n, row) -> n.vector.getString(row);
                }
            }
            case TEMPORAL -> {
                if (id == Duck.TIMESTAMP) {
                    return (n, row) -> PureDateLiteral.fromDatabaseTimestamp(micros(n.vector.getLong(row)));
                }
                if (id == Duck.DATE) {
                    return (n, row) -> PureDateLiteral.fromLocalDate(LocalDate.ofEpochDay(n.vector.getInt(row)));
                }
            }
            default -> {
            }
        }
        if (kind.readsObject()) {
            return (n, row) -> JdbcDecode.decode(object(n, row), c, kind, driver);
        }
        return (n, row) -> JdbcDecode.decode(text(n, row), c, kind, driver);
    }

    /**
     * A vector and its type, with its children's vectors read once a chunk (a list's elements, a struct's fields, a
     * map's keys and values, an array's elements), as they are first needed.
     */
    static final class Node {
        final DuckVector vector;
        final DuckType type;
        private @com.legend.base.Nullable Node child;
        /** A struct's fields' vectors, each read when first needed (null until then). */
        private final Node[] fields;

        Node(DuckVector vector, DuckType type) {
            this.vector = vector;
            this.type = type;
            this.fields = new Node[type.fields().size()];
        }

        /** A list's, an array's or a map's entries' vector. */
        Node child() {
            Node c = child;
            if (c == null) {
                c = switch (type.id()) {
                    case Duck.LIST -> new Node(vector.listChild(), java.util.Objects.requireNonNull(type.element()));
                    case Duck.ARRAY -> new Node(vector.arrayChild(), java.util.Objects.requireNonNull(type.element()));
                    // a map is a list of (key, value) structs
                    case Duck.MAP -> new Node(vector.listChild(), new DuckType(Duck.STRUCT, null, 0, 0, 0, List.of(),
                            null, 0, type.fields()));
                    default -> throw new IllegalStateException("DuckDB's " + type.sqlName() + " has no elements");
                };
                child = c;
            }
            return c;
        }

        /** A struct's field {@code i}'s vector. */
        Node field(int i) {
            Node n = fields[i];
            if (n == null) {
                n = new Node(vector.structChild(i), type.fields().get(i).type());
                fields[i] = n;
            }
            return n;
        }
    }

    /**
     * Row {@code row} of {@code n} as DuckDB's JDBC driver's {@code getObject} answered it (1.5, measured
     * 2026-12-14; {@code JdbcDecodeDuckDbTest} holds the two reads equal), null for SQL's null: a timestamp of any
     * precision as the {@link LocalDateTime} the reader re-read it as, a zoned one at UTC, a JSON cell as its text
     * ({@link JdbcDecode.JsonText}), a list or an array as its elements ({@link JdbcDecode.Items}), a struct as its
     * attributes, a map as its ordered entries, an interval as DuckDB's own text of it, a blob as its bytes
     * ({@link Blob}).
     */
    static @com.legend.base.Nullable Object object(Node n, int row) {
        DuckVector v = n.vector;
        if (!v.valid(row)) {
            return null;
        }
        DuckType t = n.type;
        return switch (t.id()) {
            case Duck.BOOLEAN -> v.getBoolean(row);
            case Duck.TINYINT -> v.getByte(row);
            case Duck.SMALLINT -> v.getShort(row);
            case Duck.INTEGER -> v.getInt(row);
            case Duck.BIGINT -> v.getLong(row);
            case Duck.UTINYINT -> (short) Byte.toUnsignedInt(v.getByte(row));
            case Duck.USMALLINT -> Short.toUnsignedInt(v.getShort(row));
            case Duck.UINTEGER -> Integer.toUnsignedLong(v.getInt(row));
            case Duck.UBIGINT -> unsigned(v.getLong(row));
            case Duck.HUGEINT_T -> BigInteger.valueOf(v.getUpper(row)).shiftLeft(64).add(unsigned(v.getLower(row)));
            case Duck.UHUGEINT -> unsigned(v.getUpper(row)).shiftLeft(64).add(unsigned(v.getLower(row)));
            case Duck.FLOAT -> v.getFloat(row);
            case Duck.DOUBLE -> v.getDouble(row);
            case Duck.DECIMAL_T -> decimal(v, t, row);
            case Duck.VARCHAR -> t.json() ? new JdbcDecode.JsonText(v.getString(row)) : v.getString(row);
            case Duck.DATE -> LocalDate.ofEpochDay(v.getInt(row));
            case Duck.TIME -> LocalTime.ofNanoOfDay(v.getLong(row) * 1_000L);
            case Duck.TIMESTAMP -> micros(v.getLong(row));
            case Duck.TIMESTAMP_S -> LocalDateTime.ofEpochSecond(v.getLong(row), 0, ZoneOffset.UTC);
            case Duck.TIMESTAMP_MS -> nanos(Math.floorDiv(v.getLong(row), 1_000L),
                    Math.floorMod(v.getLong(row), 1_000L) * 1_000_000L);
            case Duck.TIMESTAMP_NS -> nanos(Math.floorDiv(v.getLong(row), 1_000_000_000L),
                    Math.floorMod(v.getLong(row), 1_000_000_000L));
            case Duck.TIMESTAMP_TZ -> OffsetDateTime.of(micros(v.getLong(row)), ZoneOffset.UTC);
            case Duck.TIME_TZ -> timeTz(v.getLong(row));
            case Duck.INTERVAL_T -> interval(v.intervalMonths(row), v.intervalDays(row), v.intervalMicros(row));
            case Duck.BLOB -> new Blob(v.getBytes(row));
            case Duck.UUID -> new java.util.UUID(v.getUpper(row) ^ Long.MIN_VALUE, v.getLower(row));
            case Duck.ENUM -> t.dictionary().get(switch (t.internal()) {
                case Duck.UTINYINT -> Byte.toUnsignedInt(v.getByte(row));
                case Duck.USMALLINT -> Short.toUnsignedInt(v.getShort(row));
                default -> v.getInt(row);
            });
            case Duck.BIT -> bits(v.getBytes(row));
            case Duck.LIST -> {
                Node child = n.child();
                long offset = v.listOffset(row);
                int length = (int) v.listLength(row);
                List<Object> items = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    items.add(object(child, (int) (offset + i)));
                }
                yield new JdbcDecode.Items(items);
            }
            case Duck.ARRAY -> {
                Node child = n.child();
                int size = (int) t.size();
                List<Object> items = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    items.add(object(child, row * size + i));
                }
                yield new JdbcDecode.Items(items);
            }
            case Duck.STRUCT -> {
                List<Object> attributes = new ArrayList<>(t.fields().size());
                for (int i = 0; i < t.fields().size(); i++) {
                    attributes.add(object(n.field(i), row));
                }
                yield attributes.toArray();
            }
            case Duck.MAP -> {
                Node entries = n.child();
                Node keys = entries.field(0);
                Node values = entries.field(1);
                long offset = v.listOffset(row);
                int length = (int) v.listLength(row);
                Map<Object, Object> out = new LinkedHashMap<>();
                for (int i = 0; i < length; i++) {
                    out.put(object(keys, (int) (offset + i)), object(values, (int) (offset + i)));
                }
                yield out;
            }
            default -> throw new com.legend.error.NotImplementedException("DuckDB's " + t.sqlName() + " cell is not"
                    + " read: cast it in the SQL to a type the plan reads");
        };
    }

    /**
     * Row {@code row} of {@code n} as DuckDB's JDBC driver's {@code getString} answered it, null for SQL's null: the
     * text of the object it answered ({@link #object}), a timestamp's as {@link java.sql.Timestamp} wrote it, a
     * blob's bytes as UTF-8. A list, an array, a struct, a map or a union is refused by name: that driver wrote its
     * own text for each, which a text slot never asks of DuckDB.
     */
    static @com.legend.base.Nullable String text(Node n, int row) {
        if (!n.vector.valid(row)) {
            return null;
        }
        return switch (n.type.id()) {
            case Duck.VARCHAR -> n.vector.getString(row);
            case Duck.TIMESTAMP, Duck.TIMESTAMP_S, Duck.TIMESTAMP_MS, Duck.TIMESTAMP_NS ->
                    java.sql.Timestamp.valueOf((LocalDateTime) java.util.Objects.requireNonNull(object(n, row)))
                            .toString();
            case Duck.LIST, Duck.ARRAY, Duck.STRUCT, Duck.MAP, Duck.UNION ->
                    throw new com.legend.error.NotImplementedException("DuckDB's " + n.type.sqlName() + " cell is"
                            + " not read as text: a text slot reads a scalar");
            default -> {
                Object o = object(n, row);
                yield o instanceof Blob b ? new String(b.bytes(), StandardCharsets.UTF_8)
                        : o instanceof JdbcDecode.JsonText j ? j.text() : String.valueOf(o);
            }
        };
    }

    /** A blob's bytes, as no reader takes them: every slot refuses it but a text slot, which reads its text. */
    record Blob(byte[] bytes) {
        @Override
        public String toString() {
            return "BLOB of " + bytes.length + " bytes";
        }
    }

    /** The JDBC type a column of DuckDB's {@code type} reports as (DuckDB's JDBC driver's, 1.5): what the wire table
     *  reads ({@link WireTypes#sqlTypeOf}). */
    static int jdbcType(DuckType type) {
        return switch (type.id()) {
            case Duck.BOOLEAN -> java.sql.Types.BOOLEAN;
            case Duck.TINYINT -> java.sql.Types.TINYINT;
            case Duck.SMALLINT, Duck.UTINYINT -> java.sql.Types.SMALLINT;
            case Duck.INTEGER, Duck.USMALLINT -> java.sql.Types.INTEGER;
            case Duck.BIGINT, Duck.UINTEGER -> java.sql.Types.BIGINT;
            case Duck.FLOAT -> java.sql.Types.FLOAT;
            case Duck.DOUBLE -> java.sql.Types.DOUBLE;
            case Duck.DECIMAL_T -> java.sql.Types.DECIMAL;
            case Duck.VARCHAR -> type.json() ? java.sql.Types.OTHER : java.sql.Types.VARCHAR;
            case Duck.DATE -> java.sql.Types.DATE;
            case Duck.TIME -> java.sql.Types.TIME;
            case Duck.TIMESTAMP, Duck.TIMESTAMP_S, Duck.TIMESTAMP_MS, Duck.TIMESTAMP_NS -> java.sql.Types.TIMESTAMP;
            case Duck.TIMESTAMP_TZ -> java.sql.Types.TIMESTAMP_WITH_TIMEZONE;
            case Duck.TIME_TZ -> java.sql.Types.TIME_WITH_TIMEZONE;
            case Duck.BLOB -> java.sql.Types.BLOB;
            case Duck.LIST, Duck.ARRAY -> java.sql.Types.ARRAY;
            case Duck.STRUCT -> java.sql.Types.STRUCT;
            case Duck.BIT -> java.sql.Types.BIT;
            default -> java.sql.Types.OTHER;
        };
    }

    /** A column as it reports itself ({@link Statements.Reported}): its name, DuckDB's name for its type, the SQL
     *  vocabulary's type its JDBC type names, and nullable (DuckDB reports every column so). */
    static Statements.Reported reported(DuckResult.Column column) {
        DuckType t = column.type();
        return new Statements.Reported(column.name(), t.sqlName(),
                WireTypes.sqlTypeOf(jdbcType(t), t.id() == Duck.DECIMAL_T ? t.width() : 0, t.scale()), true);
    }

    private static LocalDateTime micros(long micros) {
        return nanos(Math.floorDiv(micros, 1_000_000L), Math.floorMod(micros, 1_000_000L) * 1_000L);
    }

    private static LocalDateTime nanos(long seconds, long nanos) {
        return LocalDateTime.ofEpochSecond(seconds, (int) nanos, ZoneOffset.UTC);
    }

    private static BigInteger unsigned(long bits) {
        BigInteger b = BigInteger.valueOf(bits & Long.MAX_VALUE);
        return bits < 0 ? b.setBit(63) : b;
    }

    /** A DECIMAL's value: its unscaled integer, stored at the width its precision takes, and its scale. */
    private static BigDecimal decimal(DuckVector v, DuckType t, int row) {
        return switch (t.internal()) {
            case Duck.SMALLINT -> BigDecimal.valueOf(v.getShort(row), t.scale());
            case Duck.INTEGER -> BigDecimal.valueOf(v.getInt(row), t.scale());
            case Duck.BIGINT -> BigDecimal.valueOf(v.getLong(row), t.scale());
            case Duck.HUGEINT_T -> new BigDecimal(BigInteger.valueOf(v.getUpper(row)).shiftLeft(64)
                    .add(unsigned(v.getLower(row))), t.scale());
            default -> throw new IllegalStateException("DuckDB's DECIMAL(" + t.width() + "," + t.scale()
                    + ") stored as type " + t.internal() + " is not read");
        };
    }

    /** A TIME WITH TIME ZONE: its microseconds of the day in the high 40 bits, and in the low 24 its offset, stored
     *  as 15:59:59 minus it (DuckDB's {@code dtime_tz_t}). */
    private static OffsetTime timeTz(long bits) {
        long micros = bits >>> 24;
        int offset = 57_599 - (int) (bits & 0xFF_FFFFL);
        return OffsetTime.of(LocalTime.ofNanoOfDay(micros * 1_000L), ZoneOffset.ofTotalSeconds(offset));
    }

    /** A BIT string's text: its first byte the count of padding bits before the first, the bits after it from the
     *  high bit down (DuckDB's {@code bitstring_t}). */
    private static String bits(byte[] bytes) {
        int padding = bytes[0];
        int count = (bytes.length - 1) * 8 - padding;
        StringBuilder out = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            int at = i + padding;
            out.append((bytes[1 + at / 8] >> (7 - at % 8) & 1) == 1 ? '1' : '0');
        }
        return out.toString();
    }

    /** An INTERVAL as DuckDB writes it ({@code IntervalToStringCast}, the text its JDBC driver handed): years and
     *  months, days, then the time of day, each only where it is not zero, and {@code 00:00:00} for none. */
    static String interval(int months, int days, long micros) {
        StringBuilder out = new StringBuilder();
        if (months != 0) {
            int years = months / 12;
            int rest = months - years * 12;
            if (years != 0) {
                out.append(years).append(" year").append(years == 1 || years == -1 ? "" : "s");
            }
            if (rest != 0) {
                if (!out.isEmpty()) {
                    out.append(' ');
                }
                out.append(rest).append(" month").append(rest == 1 || rest == -1 ? "" : "s");
            }
        }
        if (days != 0) {
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(days).append(" day").append(days == 1 || days == -1 ? "" : "s");
        }
        if (micros != 0) {
            if (!out.isEmpty()) {
                out.append(' ');
            }
            BigInteger left = BigInteger.valueOf(micros);
            if (micros < 0) {
                out.append('-');
                left = left.negate();
            }
            long all = left.longValue();
            long hours = all / 3_600_000_000L;
            all -= hours * 3_600_000_000L;
            long minutes = all / 60_000_000L;
            all -= minutes * 60_000_000L;
            long seconds = all / 1_000_000L;
            all -= seconds * 1_000_000L;
            out.append(hours < 10 ? "0" : "").append(hours).append(':').append(minutes < 10 ? "0" : "").append(minutes)
                    .append(':').append(seconds < 10 ? "0" : "").append(seconds);
            if (all != 0) {
                String digits = Long.toString(all);
                String fraction = "000000".substring(digits.length()) + digits;
                int end = fraction.length();
                while (fraction.charAt(end - 1) == '0') {
                    end--;
                }
                out.append('.').append(fraction, 0, end);
            }
        } else if (out.isEmpty()) {
            out.append("00:00:00");
        }
        return out.toString();
    }
}
