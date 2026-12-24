// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcResult;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowChunk;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowVector;
import com.legend.adbc.ArrowVector.Interval;
import com.legend.sql.SqlType;

import java.math.BigInteger;
import java.time.LocalTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.List;

/**
 * WHAT DUCKDB ADDS TO THE ROUTE THROUGH ADBC: its words for its types, the types Arrow has no name for, and how its driver
 * answers a change. DuckDB's library is its own ADBC driver ({@value #ENTRY_POINT}), opened so that every type keeps
 * what it is ({@value #LOSSLESS}): a 128-bit integer its sixteen bytes and not a decimal of 38 digits, a JSON named so.
 */
final class DuckDbRoute implements AdbcRoute {

    static final DuckDbRoute INSTANCE = new DuckDbRoute();

    /** The function DuckDB's library fills ADBC's table by. */
    static final String ENTRY_POINT = "duckdb_adbc_init";
    /** DuckDB's setting under which a column Arrow has no type for is answered as its own bytes, named. */
    static final String LOSSLESS = "arrow_lossless_conversion";
    /** DuckDB's setting under which a chunk's texts, blobs and lists have 64-bit places: with 32 it refuses a chunk of
     *  more than 2 GiB of one column's text. */
    static final String LARGE_BUFFERS = "arrow_large_buffer_size";

    private DuckDbRoute() {
    }

    /** What DuckDB says of a statement that was interrupted, by a caller or by itself. Read as its text, the one thing
     *  that tells it: its driver gives an interrupt the status of any failure (it compares the text without the prefix;
     *  1.5.6). {@code DuckDbStreamedFailureTest} holds it to what a cancelled statement answers. */
    static final String INTERRUPTED = "INTERRUPT Error: Interrupted!";

    /** {@inheritDoc} DuckDB does (1.5.5 and 1.5.6): a part of a streamed statement fails on another thread, and the answer
     *  hands on the interrupt that failure raised for the statement's other parts in place of the failure (the interrupt
     *  check of {@code SimpleBufferedData::ExecuteTaskInternal} reads the flag {@code Executor::PushError} sets for a
     *  worker's failure, and throws before the failure is asked for). Measured through its C interface 2026-12-15, 68 of
     *  1,500 streamed runs under load, and through its ADBC driver 2026-12-20, 133 of 3,000. */
    @Override
    public boolean interruptedItself(com.legend.adbc.AdbcException failure) {
        return !failure.cancelled() && INTERRUPTED.equals(failure.getMessage());
    }

    /** What the driver writes before DuckDB's own words where the COMMIT it sends for its caller fails. */
    private static final String ITS_COMMIT = "Failed to execute query \"COMMIT\": ";

    @Override
    public String message(AdbcException failure) {
        String said = AdbcRoute.super.message(failure);
        return said.startsWith(ITS_COMMIT) ? said.substring(ITS_COMMIT.length()) : said;
    }

    /** How DuckDB's words begin where a transaction met another's change: to the same row, to the same table or name in
     *  the catalog, or a key the other took. */
    private static final List<String> CLASHES = List.of("Conflict on ", "Transaction conflict: ",
            "Catalog write-write conflict ", "Attempting to modify table ",
            "PRIMARY KEY or UNIQUE constraint violation: ");

    /** {@inheritDoc} DuckDB has no write wait for another: the later of two on one row fails, as it runs or as it
     *  commits. Its driver gives the failure no kind but in its words, which open with it; and a COMMIT that failed for
     *  any reason, a log it cannot write too, is of that kind. So the words are read, and any not known here are no
     *  clash. */
    @Override
    public boolean clashed(AdbcException failure) {
        String words = message(failure);
        String kind = "TransactionContext Error: ";
        if (!words.startsWith(kind)) {
            return false;
        }
        String cause = words.substring(kind.length());
        String commit = "Failed to commit: ";
        String met = cause.startsWith(commit) ? cause.substring(commit.length()) : cause;
        return CLASHES.stream().anyMatch(met::startsWith);
    }

    @Override
    public DatabaseConnector connector() {
        return DuckDbConnector.INSTANCE;
    }

    /** DuckDB's own name of an opaque column's type ({@code {"type_name":"hugeint","vendor_name":"DuckDB"}}), in upper
     *  case; null for a column of any other. */
    private static @com.legend.base.Nullable String opaque(ArrowField f) {
        if (!"arrow.opaque".equals(f.extension())) {
            return null;
        }
        String facts = String.valueOf(f.metadata().get("ARROW:extension:metadata"));
        String key = "\"type_name\":\"";
        int from = facts.indexOf(key);
        int to = from < 0 ? -1 : facts.indexOf('"', from + key.length());
        if (to < 0) {
            throw new IllegalStateException("DuckDB names no type for its column '" + f.name() + "': " + facts);
        }
        return facts.substring(from + key.length(), to).toUpperCase(java.util.Locale.ROOT);
    }

    @Override
    public String typeName(ArrowField f) {
        String own = opaque(f);
        if (own != null) {
            return own.equals("TIME_TZ") ? "TIME WITH TIME ZONE" : own;
        }
        if (f.dictionary() != null) {
            return "ENUM";
        }
        List<ArrowField> parts = f.children();
        return switch (f.kind()) {
            case BOOLEAN -> "BOOLEAN";
            case INTEGER -> switch (f.width()) {
                case 8 -> "TINYINT";
                case 16 -> "SMALLINT";
                case 32 -> "INTEGER";
                case 64 -> "BIGINT";
                default -> throw unknown(f);
            };
            case UNSIGNED -> switch (f.width()) {
                case 8 -> "UTINYINT";
                case 16 -> "USMALLINT";
                case 32 -> "UINTEGER";
                case 64 -> "UBIGINT";
                default -> throw unknown(f);
            };
            case FLOAT -> switch (f.width()) {
                case 32 -> "FLOAT";
                case 64 -> "DOUBLE";
                default -> throw unknown(f);
            };
            case DECIMAL -> "DECIMAL(" + f.precision() + "," + f.scale() + ")";
            case TEXT -> "arrow.json".equals(f.extension()) ? "JSON" : "VARCHAR";
            case BINARY -> "geoarrow.wkb".equals(f.extension()) ? "GEOMETRY" : "BLOB";
            case FIXED_BINARY -> "UUID";
            case DATE -> "DATE";
            case TIME -> f.unit() == ArrowField.Unit.NANOSECOND ? "TIME_NS" : "TIME";
            case TIMESTAMP -> zonedNanos(f) ? "TIMESTAMPTZ_NS"
                    : f.zone() != null ? "TIMESTAMP WITH TIME ZONE"
                    : switch (java.util.Objects.requireNonNull(f.unit())) {
                        case SECOND -> "TIMESTAMP_S";
                        case MILLISECOND -> "TIMESTAMP_MS";
                        case MICROSECOND -> "TIMESTAMP";
                        case NANOSECOND -> "TIMESTAMP_NS";
                    };
            case INTERVAL_MONTHS_DAYS_NANOS -> "INTERVAL";
            case LIST -> typeName(parts.get(0)) + "[]";
            case FIXED_LIST -> typeName(parts.get(0)) + "[" + f.width() + "]";
            case STRUCT -> VARIANT.equals(f.extension()) ? "VARIANT" : "STRUCT(" + String.join(", ", parts.stream()
                    .map(p -> quoted(p.name()) + " " + typeName(p)).toList()) + ")";
            case MAP -> "MAP(" + typeName(parts.get(0).children().get(0)) + ", "
                    + typeName(parts.get(0).children().get(1)) + ")";
            case UNION -> "UNION";
            // a column of nulls alone: DuckDB quotes the name, a keyword
            case NULL -> "\"NULL\"";
            // none DuckDB answers today: named as Arrow names it, for the refusal of its cells
            case DATE_MILLIS, DURATION, INTERVAL_MONTHS, INTERVAL_DAYS_MILLIS, OTHER ->
                    "column of Arrow type '" + f.format() + "'";
        };
    }

    private static IllegalStateException unknown(ArrowField f) {
        return new IllegalStateException("DuckDB answers column '" + f.name() + "' as a " + f.kind() + " of " + f.width()
                + " bits, which no type of its is");
    }

    /** A struct field's name as DuckDB writes it in a type: bare where it is a plain lower-case word, else quoted. */
    private static String quoted(String name) {
        return name.matches("[a-z_][a-z0-9_]*") ? name : "\"" + name.replace("\"", "\"\"") + "\"";
    }

    /** The Arrow extension DuckDB's driver gives a VARIANT: its metadata and value, encoded. */
    private static final String VARIANT = "arrow.parquet.variant";

    /** A zoned date-time in nanoseconds, DuckDB's TIMESTAMPTZ_NS: lite reads none, as its catalog takes none. */
    private static boolean zonedNanos(ArrowField f) {
        return f.kind() == ArrowField.Kind.TIMESTAMP && f.zone() != null && f.unit() == ArrowField.Unit.NANOSECOND;
    }

    /** {@inheritDoc} None for a TIMESTAMPTZ_NS, so a raw grid refuses its column as it refuses any type lite names no
     *  Pure type for. */
    @Override
    public @com.legend.base.Nullable SqlType sqlType(ArrowField f) {
        return zonedNanos(f) ? null : AdbcRoute.super.sqlType(f);
    }

    @Override
    public @com.legend.base.Nullable Cell own(ArrowField f) {
        if (f.kind() == ArrowField.Kind.INTERVAL_MONTHS_DAYS_NANOS) {
            return (v, row) -> interval(v.getInterval(row));
        }
        if (zonedNanos(f)) {
            String type = connector().type() + "'s " + typeName(f);
            return (v, row) -> {
                throw ArrowDecode.notRead(type);
            };
        }
        String own = opaque(f);
        if (own == null) {
            return null;
        }
        return switch (own) {
            case "HUGEINT" -> (v, row) -> BigInteger.valueOf(v.getUpper(row)).shiftLeft(64)
                    .add(ArrowDecode.unsigned(v.getLower(row)));
            case "UHUGEINT" -> (v, row) -> ArrowDecode.unsigned(v.getUpper(row)).shiftLeft(64)
                    .add(ArrowDecode.unsigned(v.getLower(row)));
            case "TIME_TZ" -> DuckDbRoute::timeTz;
            case "BIT" -> (v, row) -> bits(v.getBytes(row));
            case "BIGNUM" -> (v, row) -> bignum(v.getBytes(row));
            default -> null;
        };
    }

    /** {@inheritDoc} DuckDB's driver answers a change as the one row of its {@code Count} (a CREATE TABLE as that column of
     *  no row), and a statement of no answer as a column {@code Success} of no row. A query of one of those very shapes is
     *  then told as a change: what this route cannot tell apart, and of a statement run for its effect alone. */
    @Override
    public boolean answeredRows(List<ArrowField> fields, long rows) {
        if (fields.isEmpty() || rows <= 1 && counts(fields)) {
            return false;
        }
        ArrowField first = fields.get(0);
        return !(rows == 0 && fields.size() == 1 && first.name().equals("Success")
                && first.kind() == ArrowField.Kind.BOOLEAN);
    }

    private static boolean counts(List<ArrowField> fields) {
        return fields.size() == 1 && fields.get(0).name().equals("Count")
                && fields.get(0).kind() == ArrowField.Kind.INTEGER && fields.get(0).width() == 64;
    }

    /** {@inheritDoc} Read from the row DuckDB answers a change with: its driver's own count says "unknown" for a change
     *  of no row (DuckDB 1.5.6), where the row says 0. */
    @Override
    public long change(AdbcStatement statement) throws AdbcException {
        try (AdbcResult answer = statement.query()) {
            boolean counted = counts(answer.fields());
            long changed = 0;
            for (ArrowChunk next; (next = answer.next()) != null; ) {
                try (ArrowChunk chunk = next) {
                    for (int row = 0; counted && row < chunk.size(); row++) {
                        changed += chunk.column(0).getLong(row);
                    }
                }
            }
            return changed;
        }
    }

    /** An interval as DuckDB writes one as text: its years, months and days, then its time of day
     *  ({@code JdbcDecodeDuckDbTest} holds it against DuckDB's own). */
    static String interval(Interval i) {
        if (i.nanos() % 1_000L != 0) {
            // DuckDB counts whole microseconds: a remainder is its driver's nanoseconds wrapped past 64 bits
            throw ArrowDecode.notRead("DuckDB's INTERVAL (its time past 292 years)");
        }
        StringBuilder out = new StringBuilder();
        part(out, i.months() / 12, "year");
        part(out, i.months() % 12, "month");
        part(out, i.days(), "day");
        long micros = i.nanos() / 1_000L;
        if (micros != 0 || out.isEmpty()) {
            out.append(out.isEmpty() ? "" : " ").append(micros < 0 ? "-" : "");
            long all = Math.abs(micros);
            long fraction = all % 1_000_000L;
            long seconds = all / 1_000_000L;
            out.append(two(seconds / 3600)).append(':').append(two(seconds / 60 % 60)).append(':')
                    .append(two(seconds % 60));
            if (fraction != 0) {
                String digits = Long.toString(1_000_000L + fraction).substring(1);
                int end = digits.length();
                while (digits.charAt(end - 1) == '0') {
                    end--;
                }
                out.append('.').append(digits, 0, end);
            }
        }
        return out.toString();
    }

    private static void part(StringBuilder out, int count, String name) {
        if (count != 0) {
            out.append(out.isEmpty() ? "" : " ").append(count).append(' ').append(name)
                    .append(count == 1 || count == -1 ? "" : "s");
        }
    }

    private static String two(long n) {
        return n < 10 ? "0" + n : Long.toString(n);
    }

    /** A TIME WITH TIME ZONE: its microseconds of the day in the high 40 of its 64 bits, and in the low 24 its offset,
     *  stored as 15:59:59 minus it (DuckDB's {@code dtime_tz_t}). */
    private static OffsetTime timeTz(ArrowVector v, int row) {
        long bits = java.nio.ByteBuffer.wrap(v.getFixed(row)).order(java.nio.ByteOrder.nativeOrder()).getLong();
        int offset = 57_599 - (int) (bits & 0xFF_FFFFL);
        return OffsetTime.of(LocalTime.ofNanoOfDay((bits >>> 24) * 1_000L), ZoneOffset.ofTotalSeconds(offset));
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

    /** DuckDB's BIGNUM as the whole number it is: three bytes of header (the first bit set for a number not negative,
     *  the rest the count of bytes that follow), then the magnitude's bytes, the most significant first; a negative
     *  number has every bit of both inverted. */
    private static BigInteger bignum(byte[] held) {
        if (held.length < 4) {
            throw new IllegalStateException("DuckDB's BIGNUM cell holds " + held.length + " bytes, fewer than its"
                    + " header and one byte of magnitude");
        }
        boolean negative = (held[0] & 0x80) == 0;
        byte[] magnitude = new byte[held.length - 3];
        for (int i = 0; i < magnitude.length; i++) {
            magnitude[i] = negative ? (byte) ~held[i + 3] : held[i + 3];
        }
        // (zero is held as a number not negative, so a negative sign never meets a magnitude of none)
        return new BigInteger(negative ? -1 : 1, magnitude);
    }
}
