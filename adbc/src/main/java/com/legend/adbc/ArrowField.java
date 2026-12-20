// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import com.legend.base.Nullable;
import java.lang.foreign.MemorySegment;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A column of an answer, or a part of one, as Arrow's C schema declares it ({@code ArrowSchema}), read into Java: its
 * name, what its cells are ({@link Kind} and the facts beside it), and its parts. Every driver declares in this one
 * vocabulary; what a driver adds of its database's own is in {@link #metadata}.
 *
 * @param format    the type as Arrow's C data interface spells it ({@code "l"}, {@code "d:10,2"}, {@code "tsu:"})
 * @param kind      what the cells are
 * @param width     an integer's, a float's, a decimal's or a boolean's bits (a boolean's 1, or 8 where the driver
 *                  answers Arrow's {@code arrow.bool8}); a text's or a list's offsets' bits (32 or 64); a fixed-width
 *                  binary's bytes; a fixed-length list's elements; 0 for any other
 * @param precision a decimal's digits, else 0
 * @param scale     a decimal's digits after the point, else 0
 * @param unit      a time's, a timestamp's or a duration's unit, else null
 * @param zone      a timestamp's zone, null for one of no zone and for any other kind
 * @param children  a list's element; a struct's fields; a map's one struct of key and value
 * @param dictionary the values, where the cells are places among them ({@code kind} is then the places' own)
 */
public record ArrowField(String name, String format, Kind kind, int width, int precision, int scale,
        @Nullable Unit unit, @Nullable String zone, boolean nullable, Map<String, String> metadata,
        List<ArrowField> children, @Nullable ArrowField dictionary) {

    /** What a column's cells are. */
    public enum Kind {
        NULL, BOOLEAN, INTEGER, UNSIGNED, FLOAT, DECIMAL, TEXT, BINARY, FIXED_BINARY, DATE, DATE_MILLIS, TIME,
        TIMESTAMP, DURATION, INTERVAL_MONTHS, INTERVAL_DAYS_MILLIS, INTERVAL_MONTHS_DAYS_NANOS, LIST, FIXED_LIST,
        STRUCT, MAP,
        /** A union: named, no cell of it read. */
        UNION,
        /** Any other type this binding reads no cell of (a run-end-encoded column, a view): named, never guessed. */
        OTHER
    }

    /** A time's unit. */
    public enum Unit { SECOND, MILLISECOND, MICROSECOND, NANOSECOND }

    private static final String EXTENSION = "ARROW:extension:name";

    public ArrowField {
        metadata = Map.copyOf(metadata);
        children = List.copyOf(children);
    }

    /** The extension type's name the driver gave the column ({@code ARROW:extension:name}: {@code arrow.json},
     *  {@code arrow.uuid}, {@code arrow.opaque}); null where it is none. */
    public @Nullable String extension() {
        return metadata.get(EXTENSION);
    }

    /** {@code schema} and its parts, copied out of the driver's memory. */
    static ArrowField of(MemorySegment schema) {
        MemorySegment s = schema.reinterpret(Adbc.SCHEMA_BYTES);
        String format = String.valueOf(Adbc.text(s.get(ADDRESS, Adbc.SCHEMA_FORMAT)));
        String name = Adbc.text(s.get(ADDRESS, Adbc.SCHEMA_NAME));
        int count = Math.toIntExact(s.get(JAVA_LONG, Adbc.SCHEMA_CHILD_COUNT));
        List<ArrowField> children = new ArrayList<>(count);
        if (count > 0) {
            MemorySegment at = s.get(ADDRESS, Adbc.SCHEMA_CHILDREN).reinterpret(8L * count);
            for (int i = 0; i < count; i++) {
                children.add(of(at.getAtIndex(ADDRESS, i)));
            }
        }
        MemorySegment dictionary = s.get(ADDRESS, Adbc.SCHEMA_DICTIONARY);
        return parsed(name == null ? "" : name, format,
                (s.get(JAVA_LONG, Adbc.SCHEMA_FLAGS) & Adbc.FLAG_NULLABLE) != 0,
                metadata(s.get(ADDRESS, Adbc.SCHEMA_METADATA)), children,
                dictionary.equals(MemorySegment.NULL) ? null : of(dictionary));
    }

    private static ArrowField parsed(String name, String format, boolean nullable, Map<String, String> metadata,
            List<ArrowField> children, @Nullable ArrowField dictionary) {
        Kind kind = Kind.OTHER;
        int width = 0;
        int precision = 0;
        int scale = 0;
        Unit unit = null;
        String zone = null;
        switch (format) {
            case "n" -> kind = Kind.NULL;
            case "b" -> {
                kind = Kind.BOOLEAN;
                width = 1;
            }
            case "c", "s", "i", "l" -> {
                kind = Kind.INTEGER;
                width = 8 << "csil".indexOf(format);
            }
            case "C", "S", "I", "L" -> {
                kind = Kind.UNSIGNED;
                width = 8 << "CSIL".indexOf(format);
            }
            case "e", "f", "g" -> {
                kind = Kind.FLOAT;
                width = 16 << "efg".indexOf(format);
            }
            case "u", "U" -> {
                kind = Kind.TEXT;
                width = format.equals("u") ? 32 : 64;
            }
            case "z", "Z" -> {
                kind = Kind.BINARY;
                width = format.equals("z") ? 32 : 64;
            }
            case "tdD" -> kind = Kind.DATE;
            case "tdm" -> kind = Kind.DATE_MILLIS;
            case "tts", "ttm", "ttu", "ttn" -> {
                kind = Kind.TIME;
                unit = unitOf(format.charAt(2));
                width = format.equals("tts") || format.equals("ttm") ? 32 : 64;
            }
            case "tDs", "tDm", "tDu", "tDn" -> {
                kind = Kind.DURATION;
                unit = unitOf(format.charAt(2));
            }
            case "tiM" -> kind = Kind.INTERVAL_MONTHS;
            case "tiD" -> kind = Kind.INTERVAL_DAYS_MILLIS;
            case "tin" -> kind = Kind.INTERVAL_MONTHS_DAYS_NANOS;
            case "+l", "+L" -> {
                kind = Kind.LIST;
                width = format.equals("+l") ? 32 : 64;
            }
            case "+s" -> kind = Kind.STRUCT;
            case "+m" -> {
                kind = Kind.MAP;
                width = 32;
            }
            default -> {
                if (format.startsWith("d:")) {
                    String[] facts = format.substring(2).split(",");
                    kind = Kind.DECIMAL;
                    precision = Integer.parseInt(facts[0]);
                    scale = Integer.parseInt(facts[1]);
                    width = facts.length > 2 ? Integer.parseInt(facts[2]) : 128;
                } else if (format.startsWith("ts") && format.length() >= 4 && format.charAt(3) == ':') {
                    kind = Kind.TIMESTAMP;
                    unit = unitOf(format.charAt(2));
                    zone = format.length() == 4 ? null : format.substring(4);
                } else if (format.startsWith("w:")) {
                    kind = Kind.FIXED_BINARY;
                    width = Integer.parseInt(format.substring(2));
                } else if (format.startsWith("+w:")) {
                    kind = Kind.FIXED_LIST;
                    width = Integer.parseInt(format.substring(3));
                } else if (format.startsWith("+u")) {
                    kind = Kind.UNION;
                }
            }
        }
        if (format.equals("c") && "arrow.bool8".equals(metadata.get(EXTENSION))) {
            kind = Kind.BOOLEAN;   // Arrow's own extension: a byte a boolean, 0 false and any other true
        }
        return new ArrowField(name, format, kind, width, precision, scale, unit, zone, nullable, metadata, children,
                dictionary);
    }

    private static Unit unitOf(char c) {
        return switch (c) {
            case 's' -> Unit.SECOND;
            case 'm' -> Unit.MILLISECOND;
            case 'u' -> Unit.MICROSECOND;
            case 'n' -> Unit.NANOSECOND;
            default -> throw new IllegalStateException("Arrow has no time unit '" + c + "'");
        };
    }

    /** The schema's key and value pairs: a count, then each text by its length, 32-bit numbers in the platform's own
     *  byte order. */
    private static Map<String, String> metadata(MemorySegment at) {
        if (at.equals(MemorySegment.NULL)) {
            return Map.of();
        }
        MemorySegment all = at.reinterpret(Long.MAX_VALUE);
        Map<String, String> out = new LinkedHashMap<>();
        int pairs = all.get(JAVA_INT_UNALIGNED, 0);
        long p = 4;
        for (int i = 0; i < pairs; i++) {
            String key = counted(all, p);
            p += 4 + all.get(JAVA_INT_UNALIGNED, p);
            out.put(key, counted(all, p));
            p += 4 + all.get(JAVA_INT_UNALIGNED, p);
        }
        return out;
    }

    private static String counted(MemorySegment all, long at) {
        byte[] text = new byte[all.get(JAVA_INT_UNALIGNED, at)];
        MemorySegment.copy(all, JAVA_BYTE, at + 4, text, 0, text.length);
        return new String(text, StandardCharsets.UTF_8);
    }
}
