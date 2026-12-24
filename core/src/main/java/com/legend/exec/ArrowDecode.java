// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.ArrowChunk;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowVector;
import com.legend.executionplan.ExecutionPlan;
import com.legend.result.Batch;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ANY DATABASE'S ARROW, READ INTO THE BATCH (2026-12-20; the rules are the serving path's phases 6 and 7's,
 * read over Arrow's layout, which every ADBC driver answers in): a statement's rows
 * read off its chunks ({@link ArrowChunk}: one vector a column) into the batch ({@link Batch}) by the plan's columns,
 * by {@link JdbcDecode.Reader}'s rules, so a plan answers the same cells whichever way its database is read. It names no
 * database: what a driver's column is, its Arrow type says ({@link ArrowField}), and the few types a database has that
 * Arrow has no name for are its route's to read ({@link AdbcRoute#own}). How a column's cells reach the batch is chosen
 * once a statement, from its slot's kind and the type the driver answers ({@code Reader.plan}), one of two ways.
 *
 * <p>COPIED WHOLE, vector to buffer, no object a cell ({@link ArrowVector#fixed} and its kin), where the batch holds
 * the column's kind in buffers and the driver answers the type in a layout they take: an Integer over an integer of up
 * to 64 bits, a Float over a double, a Boolean, a text (a Variant under no slot is one), a decimal at its declared
 * scale, a timestamp in its column's own unit (ruling D20); a list (where each row's elements end, and the elements a
 * column of their own), a struct (a column a field) and a map (where each row's entries end, and keys and values a
 * column each), each part chosen as a column is, so they nest; and a Variant under a JSON slot as the database's text
 * of it, where every cell of the rows is a document lite's writer would write back byte for byte
 * ({@link com.legend.json.Json.CompactCheck}).
 *
 * <p>EACH CELL AS ITS CARRIER, every other column (a fixed-length list, an object carried as JSON text and a tagged
 * column among them), and the rows of a whole one its layout does not hold (a null struct over a field that is not
 * null, which Arrow allows; a Variant's rows with a document written another way; a text's rows of more than a
 * column's bytes): the cell is first the object a JDBC driver hands for its type ({@link #object}) or, under a text
 * slot, that object's text ({@link #text}); then {@link JdbcDecode#decode} reads it to the carrier, nothing computed
 * (Charter C1.2).
 *
 * <p>A type neither Arrow's vocabulary nor the route reads is refused by name, never guessed (AGENTS.md invariant 4): a
 * union among them, and a list, a struct or a map under a text slot.
 */
final class ArrowDecode {

    private ArrowDecode() {
    }

    /**
     * One statement's read of its rows: how each column's cells reach the batch is chosen once, from its slot's kind
     * and the type the result answers, before the first row ({@link JdbcDecode.Reader}'s rule), then every chunk is
     * read by it, a batch a chunk (two or more where the chunk holds more rows than the batch's capacity).
     */
    static final class Reader {
        /** The batch's columns: the plan's. */
        private final List<ExecutionPlan.Column> held;
        /** The columns each cell is decoded by: the plan's, but a column whose kind is the wire's as its result
         *  reports it ({@code WireTypes.decodedAs}). */
        private final List<ExecutionPlan.Column> columns;
        private final List<ArrowField> answered;
        /** What the database adds to what Arrow says of a column. */
        private final AdbcRoute route;
        private final DatabaseConnector.Decoding driver;
        /** How each column's cells reach the batch. */
        private final Plan[] plans;
        /** The physical column of each name, the first of it (JDBC's {@code findColumn}): a tagged column's slots. */
        private final Map<String, Integer> byName = new HashMap<>();
        /** The reader's check of a Variant's text ({@link Fill#VARIANT}): one reader is one thread's. */
        private final com.legend.json.Json.CompactCheck json = new com.legend.json.Json.CompactCheck();

        /** How a column's cells reach the batch: its vector copied whole into the column's buffers, or each cell as
         *  its carrier. */
        private enum Fill {
            /** Each cell decoded to its carrier ({@link JdbcDecode#decode}). */
            CARRIER,
            /** A tagged column: the tag and its slot's cell, read with the row. */
            TAGGED,
            /** A signed integer of 1, 2, 4 or 8 bytes, or an unsigned one of 1, 2 or 4, as the batch's int64. */
            LONG,
            /** A DECIMAL of no places under an Integer's slot (Snowflake's every integer is one, of 38 digits): its
             *  values as the batch's int64, one past 64 bits its exact carrier beside the buffer. */
            WHOLE,
            DOUBLE, BOOLEAN, TEXT,
            /** A DECIMAL at the column's declared scale: its unscaled integers as the batch's 128-bit ones. */
            DECIMAL,
            /** A DECIMAL at another scale than the column declares: each cell its exact carrier, beside the buffer
             *  (as {@code JdbcDecode.Reader} holds a cell whose scale is not the column's). */
            DECIMAL_CELLS,
            TIMESTAMP,
            /** A LIST: where each row's elements end, and the elements a column of their own, filled as their own
             *  plan says ({@link Plan#parts}' one). */
            LIST,
            /** A STRUCT: a column a field, each filled as its own plan says. */
            STRUCT,
            /** A MAP: where each row's entries end, and the entries' keys and values a column each. */
            MAP,
            /** A Variant under a JSON slot, whose cell is its JSON text as lite's writer writes the document read
             *  from it ({@link JdbcDecode#decode}'s JSON arm): the text the database answers, whole, where every cell of
             *  the rows is such a document already ({@link com.legend.json.Json.CompactCheck}: what a database's own
             *  JSON functions write); else each cell read and written, as its carrier. */
            VARIANT
        }

        /** How one column's cells reach the batch: a batch's own column, or a structure's part (a list's element, a
         *  struct's field, a map's key or value), chosen once a statement. */
        private static final class Plan {
            final Fill fill;
            final ExecutionPlan.Column column;
            final JdbcDecode.Kind kind;
            /** Whether the column is a structure's part: its cell is then read as the object the structure holds
             *  ({@link #object}: what {@link JdbcDecode#decode} reads a structure's item from), whatever its slot. */
            final boolean part;
            /** How the batch holds the column; null where each cell is its carrier. */
            final Batch.@com.legend.base.Nullable Layout layout;
            /** A list's element; a struct's fields; a map's key and value. */
            final Plan[] parts;

            Plan(Fill fill, ExecutionPlan.Column column, JdbcDecode.Kind kind, boolean part,
                    Batch.@com.legend.base.Nullable Layout layout, Plan... parts) {
                this.fill = fill;
                this.column = column;
                this.kind = kind;
                this.part = part;
                this.layout = layout;
                this.parts = parts;
            }

            Batch.Layout layout() {
                return java.util.Objects.requireNonNull(layout, "a column filled whole has a layout");
            }
        }

        /** Where a column's cells go: the column is laid out when its fill has seen the rows it reads (a struct
         *  whose rows the batch's layout cannot hold is laid out as its carriers instead). */
        private interface Place {
            Batch.Whole as(Batch.Layout layout);

            /** As its carriers: a batch's own column as the batch lays one of its type out, a part as cells. */
            default Batch.Whole carried() {
                return as(Batch.Layout.CARRIED);
            }
        }

        /**
         * The read of a result that answers {@code answered}: {@code held} the batch's columns, {@code read} the
         * columns each cell is decoded by (the same list but for a column whose kind is the wire's).
         */
        Reader(List<ExecutionPlan.Column> held, List<ExecutionPlan.Column> read, List<ArrowField> answered,
                DatabaseConnector.Decoding driver, AdbcRoute route) {
            this.held = List.copyOf(held);
            this.columns = List.copyOf(read);
            this.answered = List.copyOf(answered);
            this.driver = driver;
            this.route = route;
            int n = columns.size();
            this.plans = new Plan[n];
            for (int i = 0; i < answered.size(); i++) {
                byName.putIfAbsent(answered.get(i).name().toLowerCase(java.util.Locale.ROOT), i);
            }
            // a tagged column's slots stand beside it: the i-th column is then not the i-th result column
            boolean plainColumns = com.legend.result.RowDecode.physicalColumns(columns) == n;
            int at = 0;   // the physical column
            for (int i = 0; i < n; i++) {
                ExecutionPlan.Column c = columns.get(i);
                JdbcDecode.Kind kind = JdbcDecode.Kind.of(com.legend.result.RowDecode.slotWord(c.slot()));
                ArrowField t = answered.get(at);
                at += com.legend.result.RowDecode.physicalColumns(List.of(c));
                if (kind == JdbcDecode.Kind.TAGGED) {
                    plans[i] = new Plan(Fill.TAGGED, c, kind, false, null);
                } else if (!plainColumns || !c.equals(this.held.get(i))) {
                    // a column decoded by the wire's kind is its carrier
                    plans[i] = new Plan(Fill.CARRIER, c, kind, false, null);
                } else {
                    plans[i] = plan(c, t, false);
                }
            }
        }

        /** How {@code c}'s cells, which the driver answers as {@code t}, reach the batch: whole where the batch holds
         *  the column's kind in buffers and the driver answers the type in a layout they take, else each cell as its
         *  carrier. {@code part} for a structure's part. A list's, a struct's and a map's parts are each planned so
         *  in turn (the serving path's phase 7, 2026-12-15: until then every structure was a carrier a cell, a list
         *  of boxed elements). The slot and the driver's own type decide, never the column's multiplicity: a cell is
         *  read by its slot alone ({@link JdbcDecode#decode}), so a value's many elements, one a row under their
         *  own slot (a class's instances as structs, a property's values), are read whole as a relation's column
         *  is (until 2026-12-15 a many-valued column was a carrier a cell under every slot). */
        private Plan plan(ExecutionPlan.Column c, ArrowField t, boolean part) {
            String word = com.legend.result.RowDecode.slotWord(c.slot());
            JdbcDecode.Kind kind = JdbcDecode.Kind.of(word);
            String type = c.type();
            if (t.dictionary() != null || route.own(t) != null) {
                // a place among values, or a type of the database's own: each cell read and decoded
                return new Plan(Fill.CARRIER, c, kind, part, null);
            }
            switch (kind) {
                case ARRAY -> {
                    if (t.kind() == ArrowField.Kind.LIST) {
                        return new Plan(Fill.LIST, c, kind, part, Batch.Layout.LIST, plan(
                                com.legend.result.RowDecode.element(c), t.children().get(0), true));
                    }
                }
                case STRUCT -> {
                    List<ExecutionPlan.Column> fields = t.kind() == ArrowField.Kind.STRUCT
                            ? com.legend.result.RowDecode.fields(c) : List.of();
                    if (!fields.isEmpty() && t.children().size() == fields.size()) {
                        Plan[] parts = new Plan[fields.size()];
                        List<String> names = new ArrayList<>(parts.length);
                        for (int j = 0; j < parts.length; j++) {
                            parts[j] = plan(fields.get(j), t.children().get(j), true);
                            names.add(fields.get(j).name());
                        }
                        return new Plan(Fill.STRUCT, c, kind, part, Batch.Layout.struct(names), parts);
                    }
                }
                case MAP -> {
                    if (t.kind() == ArrowField.Kind.MAP) {
                        List<ArrowField> entry = t.children().get(0).children();
                        ExecutionPlan.Column[] kv = com.legend.result.RowDecode.mapSlots(c);
                        return new Plan(Fill.MAP, c, kind, part, Batch.Layout.MAP,
                                plan(kv[0], entry.get(0), true), plan(kv[1], entry.get(1), true));
                    }
                }
                case JSON -> {
                    if (type.equals(com.legend.result.RowDecode.VARIANT) && t.kind() == ArrowField.Kind.TEXT) {
                        return new Plan(Fill.VARIANT, c, kind, part, Batch.Layout.UTF8);
                    }
                }
                case BY_PURE_TYPE -> {
                    // a Variant under no slot is its JSON text as the database holds it (JdbcDecode.byPureType)
                    if (type.equals(com.legend.result.RowDecode.VARIANT) && t.kind() == ArrowField.Kind.TEXT) {
                        return new Plan(Fill.TEXT, c, kind, part, Batch.Layout.UTF8);
                    }
                }
                case INTEGRAL -> {
                    if (type.equals("Integer") && fitsALong(t)) {
                        return new Plan(Fill.LONG, c, kind, part, Batch.Layout.INT64);
                    }
                    if (type.equals("Integer") && t.kind() == ArrowField.Kind.DECIMAL && t.scale() == 0
                            && t.width() == 128) {
                        return new Plan(Fill.WHOLE, c, kind, part, Batch.Layout.INT64);
                    }
                }
                case FLOATING -> {
                    if (type.equals("Float") && t.kind() == ArrowField.Kind.FLOAT && t.width() == 64) {
                        return new Plan(Fill.DOUBLE, c, kind, part, Batch.Layout.FLOAT64);
                    }
                }
                case BOOLEAN -> {
                    if (type.equals("Boolean") && t.kind() == ArrowField.Kind.BOOLEAN) {
                        return new Plan(Fill.BOOLEAN, c, kind, part, Batch.Layout.BOOL);
                    }
                }
                case TEXT -> {
                    if (JdbcDecode.Reader.heldAsCells(type) && t.kind() == ArrowField.Kind.TEXT && !json(t)) {
                        return new Plan(Fill.TEXT, c, kind, part, Batch.Layout.UTF8);
                    }
                }
                case DECIMAL -> {
                    int scale = JdbcDecode.declaredScale(c);
                    if (JdbcDecode.Reader.heldAsCells(type) && com.legend.result.RowDecode.numericPure(type)
                            && scale >= 0 && !driver.dropsDecimalZeros() && t.kind() == ArrowField.Kind.DECIMAL
                            && t.width() <= 128) {
                        return new Plan(t.scale() == scale ? Fill.DECIMAL : Fill.DECIMAL_CELLS, c, kind, part,
                                Batch.Layout.decimal(scale));
                    }
                }
                case TEMPORAL -> {
                    // (whether a JDBC driver answers java.time says nothing here: Arrow answers the count itself)
                    Batch.Unit unit = word.equals("TIMESTAMP") ? unitOf(t) : null;
                    if (JdbcDecode.Reader.heldAsCells(type) && unit != null) {
                        return new Plan(Fill.TIMESTAMP, c, kind, part, Batch.Layout.timestamp(unit));
                    }
                }
                default -> { }
            }
            return new Plan(Fill.CARRIER, c, kind, part, null);
        }

        /** Whether the driver answers an integer in a width a batch's 64-bit column holds exactly (a signed one to 64
         *  bits, an unsigned one to 32): an unsigned one of 64 is its exact carrier. */
        private static boolean fitsALong(ArrowField t) {
            return t.kind() == ArrowField.Kind.INTEGER || t.kind() == ArrowField.Kind.UNSIGNED && t.width() <= 32;
        }

        /** The unit a timestamp's column is answered in, the column's own (ruling D20); null for any other type. One of a
         *  zone is counted from the epoch at UTC whatever zone it names, which is the wall clock its cells are read as
         *  ({@code JdbcDecode}'s rule of a zoned value). */
        private static Batch.@com.legend.base.Nullable Unit unitOf(ArrowField t) {
            ArrowField.Unit unit = t.unit();
            if (t.kind() != ArrowField.Kind.TIMESTAMP || unit == null) {
                return null;
            }
            return switch (unit) {
                case SECOND -> Batch.Unit.SECOND;
                case MILLISECOND -> Batch.Unit.MILLISECOND;
                case MICROSECOND -> Batch.Unit.MICROSECOND;
                case NANOSECOND -> Batch.Unit.NANOSECOND;
            };
        }

        /** A batch of no rows: what an answer of none hands on, which says how its columns are held (D20). */
        Batch empty() {
            Batch.Builder b = Batch.builder(held, 1);
            for (int i = 0; i < plans.length; i++) {
                Batch.Layout layout = plans[i].layout;
                if (layout != null) {
                    b.whole(i, layout);
                }
            }
            return b.build();
        }

        /** {@code chunk}'s rows handed to {@code batches}, in order, as batches of up to {@code capacity} rows; the
         *  run's control checked before each batch (a stopped run reads no further). The count of rows handed. */
        int batches(ArrowChunk chunk, int capacity, Statements.Batches batches, com.legend.base.RunControl control)
                throws java.io.IOException {
            int rows = chunk.size();
            if (rows == 0) {
                return 0;
            }
            Node[] nodes = new Node[answered.size()];
            for (int i = 0; i < nodes.length; i++) {
                nodes[i] = new Node(chunk.column(i), route);
            }
            for (int from = 0; from < rows; from += capacity) {
                control.check();
                int n = rows - from < capacity ? rows - from : capacity;
                Batch.Builder b = Batch.builder(held, n);
                int at = 0;   // the physical column
                for (int i = 0; i < plans.length; i++) {
                    Plan p = plans[i];
                    ExecutionPlan.Column c = columns.get(i);
                    int column = i;
                    try {
                        if (p.fill == Fill.TAGGED) {
                            Batch.Whole w = b.whole(i);
                            for (int r = 0; r < n; r++) {
                                w.setCellAt(r, tagged(nodes, at, from + r, c));
                            }
                        } else {
                            fill(new Place() {
                                @Override
                                public Batch.Whole as(Batch.Layout layout) {
                                    return b.whole(column, layout);
                                }

                                @Override
                                public Batch.Whole carried() {
                                    return b.whole(column);
                                }
                            }, p, nodes[at], from, n);
                        }
                    } catch (SQLException | java.time.DateTimeException e) {
                        throw new IllegalStateException("column '" + c.name() + "': " + nodes[at].type()
                                + " cell is not read: " + e.getMessage(), e);
                    }
                    at += com.legend.result.RowDecode.physicalColumns(List.of(c));
                }
                b.filled(n);
                batches.batch(b.build());
            }
            return rows;
        }

        /** The cells of rows {@code [from, from + n)} of {@code node}, read as {@code p} says, written as rows
         *  {@code [0, n)} of the column {@code place} lays out. */
        private void fill(Place place, Plan p, Node node, int from, int n) throws SQLException {
            ArrowVector v = node.vector;
            switch (p.fill) {
                case LONG -> {
                    Batch.Whole w = place.as(p.layout());
                    v.longs(from, n, w.values());
                    nulls(w, v, from, n);
                }
                case WHOLE -> {
                    Batch.Whole w = place.as(p.layout());
                    whole(w, v, from, n);
                    nulls(w, v, from, n);
                }
                case DOUBLE, TIMESTAMP -> {
                    Batch.Whole w = place.as(p.layout());
                    v.fixed(8, from, n, w.values());
                    nulls(w, v, from, n);
                }
                case BOOLEAN -> {
                    Batch.Whole w = place.as(p.layout());
                    v.bits(from, n, w.bits());
                    nulls(w, v, from, n);
                }
                case TEXT -> {
                    long bytes = v.textBytes(from, n);
                    if (bytes > Integer.MAX_VALUE - 16) {
                        // more text than a column's one buffer holds: each cell its carrier, as the driver's read
                        // held them and as a Variant's rows are (phase 6 refused such rows of a batch's own column
                        // by name; a part's, one list's elements among them, no smaller batch would have read)
                        carried(place.carried(), p, node, from, n);
                    } else {
                        Batch.Whole w = place.as(p.layout());
                        v.texts(from, n, w.ends(), w.text((int) bytes));
                        nulls(w, v, from, n);
                    }
                }
                case DECIMAL -> {
                    Batch.Whole w = place.as(p.layout());
                    if (v.field().precision() <= 18) {
                        v.decimals(from, n, w.values());
                    } else {
                        wide(w, v, from, n);
                    }
                    nulls(w, v, from, n);
                }
                case DECIMAL_CELLS -> {
                    Batch.Whole w = place.as(p.layout());
                    for (int r = 0; r < n; r++) {
                        w.setCellAt(r, v.valid(from + r) ? decimal(v, from + r) : null);
                    }
                }
                case LIST -> list(place, p, node, from, n);
                case STRUCT -> struct(place, p, node, from, n);
                case MAP -> map(place, p, node, from, n);
                case VARIANT -> variant(place, p, node, from, n);
                case CARRIER -> carried(place.carried(), p, node, from, n);
                case TAGGED -> throw new IllegalStateException("column '" + p.column.name() + "': a tagged cell is"
                        + " read with its row");
            }
        }

        /** Each cell of rows {@code [from, from + n)} as its carrier ({@link #carrier}). */
        private void carried(Batch.Whole w, Plan p, Node node, int from, int n) throws SQLException {
            for (int r = 0; r < n; r++) {
                w.setCellAt(r, carrier(node, from + r, p));
            }
        }

        /** Row {@code row} of {@code node} as the carrier of {@code p}'s column: the object a JDBC driver
         *  handed for it (a text slot's own cell: the text it handed), decoded by the column's slot. */
        private @com.legend.base.Nullable Object carrier(Node node, int row, Plan p) throws SQLException {
            if (!node.vector.valid(row)) {
                return null;
            }
            return JdbcDecode.decode(p.part || p.kind.readsObject() ? object(node, row) : text(node, row), p.column,
                    p.kind, driver);
        }

        /** The most elements (a list's, a map's entries) a batch holds in one column of their own (a column's
         *  buffer is a byte array, sixteen bytes a decimal). */
        private static final long MOST_ELEMENTS = Integer.MAX_VALUE >> 5;

        /** The count of elements the lists (or the maps' entries) of rows {@code [from, from + n)} hold, which stand one
         *  after another (Arrow's layout), where a column of their own takes them whole; -1 where they are more than
         *  {@link #MOST_ELEMENTS}, such rows read a cell at a time, as their carriers ({@link #carried}). */
        private static int elements(ArrowVector v, int from, int n) {
            long elements = v.listElements(from, n);
            return elements <= MOST_ELEMENTS ? (int) elements : -1;
        }

        /** A LIST column's rows {@code [from, from + n)}: where each row's elements end, and the elements, a vector of
         *  their own, filled as their own plan says, whole where it says so. */
        private void list(Place place, Plan p, Node node, int from, int n) throws SQLException {
            ArrowVector v = node.vector;
            int count = elements(v, from, n);
            if (count < 0) {
                carried(place.carried(), p, node, from, n);
                return;
            }
            Batch.Whole w = place.as(p.layout());
            int first = v.elementsFrom(from);
            v.lists(from, n, w.ends());
            nulls(w, v, from, n);
            Plan element = p.parts[0];
            fill(layout -> w.elements(element.column, layout, count), element, node.child(), first, count);
        }

        /** A STRUCT column's rows {@code [from, from + n)}: each field's vector filled as its own plan says. A null
         *  struct over a field that is not null, which Arrow allows, is read a cell at a time, as its carriers: a field
         *  is never read where the driver says there is no struct. */
        private void struct(Place place, Plan p, Node node, int from, int n) throws SQLException {
            ArrowVector v = node.vector;
            int nulls = v.nulls(from, n);
            if (nulls != 0) {
                for (int r = 0; r < n; r++) {
                    int row = from + r;
                    if (v.valid(row)) {
                        continue;
                    }
                    for (int j = 0; j < p.parts.length; j++) {
                        if (node.field(j).vector.valid(row)) {
                            carried(place.carried(), p, node, from, n);
                            return;
                        }
                    }
                }
            }
            Batch.Whole w = place.as(p.layout());
            if (nulls != 0) {
                v.validity(from, n, w.validity(nulls));
            }
            for (int j = 0; j < p.parts.length; j++) {
                Plan field = p.parts[j];
                int index = j;
                fill(layout -> w.field(index, field.column, layout), field, node.field(j), from, n);
            }
        }

        /** A MAP column's rows {@code [from, from + n)}: where each row's entries end, and the entries' keys and
         *  values, two vectors of their own, each filled as its own plan says. */
        private void map(Place place, Plan p, Node node, int from, int n) throws SQLException {
            ArrowVector v = node.vector;
            int count = elements(v, from, n);
            if (count < 0) {
                carried(place.carried(), p, node, from, n);
                return;
            }
            Batch.Whole w = place.as(p.layout());
            int first = v.elementsFrom(from);
            v.lists(from, n, w.ends());
            nulls(w, v, from, n);
            Plan key = p.parts[0];
            Plan value = p.parts[1];
            fill(layout -> w.keys(key.column, layout, count), key, node.child().field(0), first, count);
            fill(layout -> w.mapValues(value.column, layout, count), value, node.child().field(1), first, count);
        }

        /** A Variant column's rows {@code [from, from + n)} under a JSON slot: the database's text of them, whole, where
         *  every cell is a document lite's writer would write back as it stands; else each cell as its carrier,
         *  read and written ({@link Fill#VARIANT}). */
        private void variant(Place place, Plan p, Node node, int from, int n) throws SQLException {
            ArrowVector v = node.vector;
            long bytes = v.textBytes(from, n);
            if (bytes <= Integer.MAX_VALUE - 16) {
                byte[] ends = new byte[(n + 1) << 2];
                byte[] text = new byte[(int) bytes];
                v.texts(from, n, ends, text);
                boolean nulls = v.nulls(from, n) != 0;
                boolean compact = true;
                int at = 0;
                for (int r = 0; r < n && compact; r++) {
                    int end = (ends[(r + 1) << 2] & 0xFF) | (ends[((r + 1) << 2) + 1] & 0xFF) << 8
                            | (ends[((r + 1) << 2) + 2] & 0xFF) << 16 | (ends[((r + 1) << 2) + 3] & 0xFF) << 24;
                    compact = nulls && !v.valid(from + r) || json.compact(text, at, end);
                    at = end;
                }
                if (compact) {
                    Batch.Whole w = place.as(p.layout());
                    w.texts(ends, text, (int) bytes);
                    nulls(w, v, from, n);
                    return;
                }
            }
            carried(place.carried(), p, node, from, n);
        }

        /** The column's validity written where rows {@code [from, from + n)} of {@code v} hold a null. */
        private static void nulls(Batch.Whole w, ArrowVector v, int from, int n) {
            int nulls = v.nulls(from, n);
            if (nulls != 0) {
                v.validity(from, n, w.validity(nulls));
            }
        }

        /** A decimal of no places as whole numbers of 64 bits: its low 64 where the high 64 are its sign alone, else its
         *  exact carrier, as {@link JdbcDecode#decode} reads one. */
        private static void whole(Batch.Whole w, ArrowVector v, int from, int n) {
            java.nio.ByteBuffer values = java.nio.ByteBuffer.wrap(w.values()).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            for (int r = 0; r < n; r++) {
                int row = from + r;
                if (!v.valid(row)) {
                    continue;
                }
                long low = v.getLower(row);
                if (v.getUpper(row) == low >> 63) {
                    values.putLong(r << 3, low);
                } else {
                    w.setCellAt(r, decimal(v, row).toBigIntegerExact());
                }
            }
        }

        /** A decimal of more than 18 digits declared: its values copied as they are answered, the batch's own layout; a
         *  value of more than 18 digits is held as its exact carrier beside the buffer, its bytes there zero (as
         *  {@code JdbcDecode.Reader} holds one: the batch's read of a decimal cell reads 64 bits). */
        private static void wide(Batch.Whole w, ArrowVector v, int from, int n) {
            byte[] values = w.values();
            v.fixed(16, from, n, values);
            for (int r = 0; r < n; r++) {
                int row = from + r;
                if (!v.valid(row)) {
                    continue;
                }
                long low = v.getLower(row);
                if (v.getUpper(row) != low >> 63 || low <= -EIGHTEEN_DIGITS || low >= EIGHTEEN_DIGITS) {
                    java.util.Arrays.fill(values, r << 4, (r + 1) << 4, (byte) 0);
                    w.setCellAt(r, decimal(v, row));
                }
            }
        }

        /** Ten to the eighteenth: an integer below it, either sign, has at most 18 digits. */
        private static final long EIGHTEEN_DIGITS = 1_000_000_000_000_000_000L;

        /** A tagged column (docs/RESULTS_AND_RENDERERS_2026_10_22.md §5a) at physical column {@code at}: its cell the
         *  tag, the slot's index; the value in that slot's column beside it, read with the slot's own type
         *  ({@code JdbcDecode.tagged}'s rule). */
        private @com.legend.base.Nullable Object tagged(Node[] nodes, int at, int row, ExecutionPlan.Column c)
                throws SQLException {
            Object tag = cell(nodes[at], row, com.legend.result.RowDecode.tagOf(c));
            if (tag == null) {
                return null;
            }
            int index = ((Number) tag).intValue();
            ExecutionPlan.Column slot = com.legend.result.RowDecode.taggedSlot(c, index);
            Integer slotAt = byName.get(slot.name().toLowerCase(java.util.Locale.ROOT));
            if (slotAt == null) {
                throw new IllegalStateException("the row's tagged column '" + c.name() + "' names slot " + slot.name()
                        + ", and the statement answers no column of that name");
            }
            Object value = cell(nodes[slotAt], row, slot);
            if (value == null) {
                throw new IllegalStateException("the row's tagged column '" + c.name() + "' names slot "
                        + slot.name() + ", and that slot's column is null");
            }
            return new com.legend.result.TaggedCell(index, java.util.Objects.requireNonNull(
                    com.legend.result.RowDecode.presented(value, slot)));
        }

        /** {@code node}'s cell at {@code row} as the cell of {@code c}, read by its own kind. */
        private @com.legend.base.Nullable Object cell(Node node, int row, ExecutionPlan.Column c) throws SQLException {
            if (!node.vector.valid(row)) {
                return null;
            }
            JdbcDecode.Kind kind = JdbcDecode.Kind.of(com.legend.result.RowDecode.slotWord(c.slot()));
            Object v = kind.readsObject() ? object(node, row) : text(node, row);
            return JdbcDecode.decode(v, c, kind, driver);
        }
    }

    /** A vector and its route's reading of its type, with its parts' vectors read once a chunk, as they are first
     *  needed. */
    static final class Node {
        final ArrowVector vector;
        private final AdbcRoute route;
        /** How a cell of the database's own type is read; null where Arrow names the type. */
        final AdbcRoute.@com.legend.base.Nullable Cell own;
        /** A list's elements, a map's entries, a struct's fields, then the values the cells are places among, each
         *  read when first needed (null until then). */
        private final Node[] parts;

        Node(ArrowVector vector, AdbcRoute route) {
            this.vector = vector;
            this.route = route;
            this.own = route.own(vector.field());
            this.parts = new Node[vector.field().children().size() + 1];
        }

        /** A list's elements' vector, or a map's entries'. */
        Node child() {
            return field(0);
        }

        /** A struct's field {@code i}'s vector. */
        Node field(int i) {
            Node n = parts[i];
            if (n == null) {
                n = new Node(vector.child(i), route);
                parts[i] = n;
            }
            return n;
        }

        /** The values the cells are places among. */
        Node dictionary() {
            int last = parts.length - 1;
            Node d = parts[last];
            if (d == null) {
                d = new Node(vector.dictionary(), route);
                parts[last] = d;
            }
            return d;
        }

        /** The database's name and the type's, as a message says them: {@code <database>'s BIGINT[]}. */
        String type() {
            return route.connector().type() + "'s " + route.typeName(vector.field());
        }
    }

    /** Whether a text column holds JSON documents, as the driver declares one ({@code arrow.json}). */
    private static boolean json(ArrowField f) {
        return "arrow.json".equals(f.extension());
    }

    /**
     * Row {@code row} of {@code n} as the object a JDBC driver hands for its type, null for SQL's null: a timestamp of
     * any precision as a {@link LocalDateTime}, a zoned one at UTC, a JSON cell as its text
     * ({@link JdbcDecode.JsonText}), a list as its elements ({@link JdbcDecode.Items}), a struct as its attributes, a
     * map as its ordered entries, bytes as a {@link Blob}, a place among values as the value, and a cell of the
     * database's own type as its route reads it.
     */
    static @com.legend.base.Nullable Object object(Node n, int row) {
        ArrowVector v = n.vector;
        if (!v.valid(row)) {
            return null;
        }
        if (n.own != null) {
            return n.own.read(v, row);
        }
        ArrowField t = v.field();
        if (t.dictionary() != null) {
            return object(n.dictionary(), Math.toIntExact(v.getLong(row)));
        }
        return switch (t.kind()) {
            case BOOLEAN -> v.getBoolean(row);
            case INTEGER -> switch (t.width()) {
                case 8 -> (Object) (byte) v.getLong(row);
                case 16 -> (short) v.getLong(row);
                case 32 -> (int) v.getLong(row);
                default -> v.getLong(row);
            };
            case UNSIGNED -> switch (t.width()) {
                case 8 -> (Object) (short) v.getLong(row);
                case 16 -> (int) v.getLong(row);
                case 32 -> v.getLong(row);
                default -> unsigned(v.getLong(row));
            };
            case FLOAT -> t.width() == 64 ? (Object) v.getDouble(row) : (Object) (float) v.getDouble(row);
            case DECIMAL -> decimal(v, row);
            case TEXT -> json(t) ? new JdbcDecode.JsonText(v.getString(row)) : v.getString(row);
            case BINARY -> {
                bytesAlone(n);
                yield new Blob(v.getBytes(row));
            }
            case FIXED_BINARY -> {
                if ("arrow.uuid".equals(t.extension())) {
                    yield v.getUuid(row);
                }
                bytesAlone(n);
                yield new Blob(v.getFixed(row));
            }
            case DATE -> LocalDate.ofEpochDay(v.getLong(row));
            case DATE_MILLIS -> LocalDate.ofEpochDay(Math.floorDiv(v.getLong(row), 86_400_000L));
            case TIME -> LocalTime.ofNanoOfDay(v.getLong(row) * nanosOf(t));
            case TIMESTAMP -> {
                LocalDateTime at = instant(v.getLong(row), 1_000_000_000L / nanosOf(t), nanosOf(t));
                yield t.zone() == null ? (Object) at : OffsetDateTime.of(at, ZoneOffset.UTC);
            }
            case LIST, FIXED_LIST -> {
                Node child = n.child();
                int first = v.elementsFrom(row);
                int length = v.elements(row);
                List<Object> items = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    items.add(object(child, first + i));
                }
                yield new JdbcDecode.Items(items);
            }
            case STRUCT -> {
                encodedAlone(n);
                List<Object> attributes = new ArrayList<>(t.children().size());
                for (int i = 0; i < t.children().size(); i++) {
                    attributes.add(object(n.field(i), row));
                }
                yield attributes.toArray();
            }
            case MAP -> {
                Node entries = n.child();
                Node keys = entries.field(0);
                Node values = entries.field(1);
                int first = v.elementsFrom(row);
                int length = v.elements(row);
                Map<Object, Object> out = new LinkedHashMap<>();
                for (int i = 0; i < length; i++) {
                    out.put(object(keys, first + i), object(values, first + i));
                }
                yield out;
            }
            default -> throw notRead(n);
        };
    }

    private static com.legend.error.NotImplementedException notRead(Node n) {
        return notRead(n.type());
    }

    /** A cell of {@code type} (its database's name for it, owner first) that lite reads no value of. */
    static com.legend.error.NotImplementedException notRead(String type) {
        return new com.legend.error.NotImplementedException(type + " cell is not read: cast it in the SQL to a type"
                + " the plan reads");
    }

    /** Bytes that are some other type's, as the driver names it (a geometry's, a type of the database's own its route
     *  reads no cell of), refused by name: read as a blob they would answer, and answer wrongly. */
    private static void bytesAlone(Node n) {
        if (n.vector.field().extension() != null) {
            throw notRead(n);
        }
    }

    /** A struct that is another type's encoding, as the driver names it (a VARIANT's metadata and value), refused by
     *  name: read as its parts it would answer the encoding, not the value. */
    private static void encodedAlone(Node n) {
        if (n.vector.field().extension() != null) {
            throw notRead(n);
        }
    }

    /**
     * Row {@code row} of {@code n} as a text slot reads it, null for SQL's null: the text of the object
     * ({@link #object}), a timestamp's as {@link java.sql.Timestamp} writes it, bytes as {@link Blob#text}. A list, a
     * struct, a map or a union is refused by name: a text slot reads a scalar.
     */
    static @com.legend.base.Nullable String text(Node n, int row) {
        ArrowVector v = n.vector;
        if (!v.valid(row)) {
            return null;
        }
        ArrowField t = v.field();
        if (n.own == null && t.dictionary() == null) {
            switch (t.kind()) {
                case TEXT -> {
                    return v.getString(row);
                }
                case TIMESTAMP -> {
                    if (t.zone() == null) {
                        return java.sql.Timestamp.valueOf((LocalDateTime) java.util.Objects.requireNonNull(
                                object(n, row))).toString();
                    }
                }
                case STRUCT -> {
                    encodedAlone(n);
                    throw notText(n);
                }
                case LIST, FIXED_LIST, MAP, UNION -> throw notText(n);
                default -> { }
            }
        }
        Object o = object(n, row);
        return o instanceof Blob b ? b.text() : o instanceof JdbcDecode.JsonText j ? j.text() : String.valueOf(o);
    }

    private static com.legend.error.NotImplementedException notText(Node n) {
        return new com.legend.error.NotImplementedException(n.type() + " cell is not read as text: a text slot reads a"
                + " scalar");
    }

    /** A blob's bytes, as no reader takes them: every slot refuses it but a text slot, which reads its text. */
    record Blob(byte[] bytes) {
        @Override
        public String toString() {
            return "BLOB of " + bytes.length + " bytes";
        }

        /** The blob as text: a printable ASCII character but a backslash or a quote as itself, any other byte as
         *  {@code \xHH} (as DuckDB writes one: {@code JdbcDecodeDuckDbTest} holds it against its driver for every
         *  byte). */
        String text() {
            StringBuilder out = new StringBuilder(bytes.length);
            for (byte b : bytes) {
                // a backslash (0x5C), a single quote (0x27) and a double quote (0x22) are written as their bytes too
                if (b >= 32 && b <= 126 && b != 0x5C && b != 0x27 && b != 0x22) {
                    out.append((char) b);
                } else {
                    out.append("\\x").append(HEX.charAt((b >> 4) & 0xF)).append(HEX.charAt(b & 0xF));
                }
            }
            return out.toString();
        }

        private static final String HEX = "0123456789ABCDEF";
    }

    /** The nanoseconds one count of a time's or a timestamp's unit is. */
    private static long nanosOf(ArrowField t) {
        return switch (java.util.Objects.requireNonNull(t.unit())) {
            case SECOND -> 1_000_000_000L;
            case MILLISECOND -> 1_000_000L;
            case MICROSECOND -> 1_000L;
            case NANOSECOND -> 1L;
        };
    }

    /** {@code count} of a unit of which {@code aSecond} make a second, each {@code nanos} nanoseconds, since
     *  1970-01-01 00:00. */
    private static LocalDateTime instant(long count, long aSecond, long nanos) {
        return LocalDateTime.ofEpochSecond(Math.floorDiv(count, aSecond), (int) (Math.floorMod(count, aSecond) * nanos),
                ZoneOffset.UTC);
    }

    /** 64 bits as the whole number they are unsigned. */
    static BigInteger unsigned(long bits) {
        BigInteger b = BigInteger.valueOf(bits & Long.MAX_VALUE);
        return bits < 0 ? b.setBit(63) : b;
    }

    /** A decimal's value: its unscaled integer, of 32, 64, 128 or 256 bits, and its scale. */
    private static BigDecimal decimal(ArrowVector v, int row) {
        ArrowField t = v.field();
        if (t.width() == 128) {
            long low = v.getLower(row);
            long high = v.getUpper(row);
            return high == low >> 63 ? BigDecimal.valueOf(low, t.scale())
                    : new BigDecimal(BigInteger.valueOf(high).shiftLeft(64).add(unsigned(low)), t.scale());
        }
        byte[] little = v.getFixed(row);
        byte[] big = new byte[little.length];
        for (int i = 0; i < big.length; i++) {
            big[i] = little[little.length - 1 - i];
        }
        return new BigDecimal(new BigInteger(big), t.scale());
    }
}
