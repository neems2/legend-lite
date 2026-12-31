// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.builtin.Pure;
import com.legend.compiler.element.type.ExprType;
import com.legend.compiler.element.type.Type;
import com.legend.compiler.spec.typed.TypedCBoolean;
import com.legend.compiler.spec.typed.TypedCDate;
import com.legend.compiler.spec.typed.TypedCDecimal;
import com.legend.compiler.spec.typed.TypedCFloat;
import com.legend.compiler.spec.typed.TypedCInteger;
import com.legend.compiler.spec.typed.TypedCString;
import com.legend.compiler.spec.typed.TypedCTime;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedEnumValue;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.compiler.spec.typed.TypedVariable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A query as a plan: the steps that make its rows, in order, over columns that each have a number from the step
 * they are born at. A step says what it reads and what it makes, and holds no SQL: {@link PlanWriter} writes the
 * plan's one statement. {@link #of} answers null for a query with a step the plan does not have yet, and the fold
 * rules write that query.
 */
final class Plan {

    /** One step of a plan. */
    sealed interface Step permits Source, Filter, Compute, Join, Distinct, Order, Cut {
    }

    /** A step that rows begin at; {@code number} says which of the plan's reads it is, the first being 0. */
    sealed interface Source extends Step permits Read, Combine {
        int number();
    }

    /** A table's rows. */
    static final class Read implements Source {
        final TypedTableReference table;
        final int number;

        Read(TypedTableReference table, int number) {
            this.table = table;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /** The rows of several queries put together: {@code branches} are those queries' plans, in the order
     *  {@code rows} has them. Every row of each is kept, or, where {@code once} is the step that says so, each
     *  different row once. */
    static final class Combine implements Source {
        final TypedConcatenate rows;
        final List<Plan> branches;
        final @com.legend.base.Nullable TypedDistinct once;
        final int number;

        Combine(TypedConcatenate rows, List<Plan> branches, @com.legend.base.Nullable TypedDistinct once, int number) {
            this.rows = rows;
            this.branches = branches;
            this.once = once;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /**
     * The rows so far, each beside the rows of its other side the condition holds for. {@code side} is that side's
     * own steps: a table's read, the tables joined to it, the conditions on its rows. Above the step a column of the
     * side is known by {@code prefix} and the name the side knows it by. {@code whole} is the side's whole row,
     * listed where the side is more than one table.
     */
    static final class Join implements Step {
        final List<Step> side;
        final String kind;
        final Value condition;
        final boolean users;
        final @com.legend.base.Nullable String frame;
        final String prefix;
        final @com.legend.base.Nullable Whole whole;

        Join(List<Step> side, String kind, Value condition, boolean users,
             @com.legend.base.Nullable String frame, String prefix, @com.legend.base.Nullable Whole whole) {
            this.side = side;
            this.kind = kind;
            this.condition = condition;
            this.users = users;
            this.frame = frame;
            this.prefix = prefix;
            this.whole = whole;
        }
    }

    /**
     * Every column of a joined row, in the row's order: the name the row knows each by and its number. The first
     * {@code first} are the row's first table's own; {@code type} is the row's type, which says what each carries.
     */
    static final class Whole {
        final String[] names;
        final int[] ids;
        final int first;
        final ExprType type;

        Whole(String[] names, int[] ids, int first, ExprType type) {
            this.names = names;
            this.ids = ids;
            this.first = first;
            this.type = type;
        }
    }

    /** The rows its condition holds for. */
    static final class Filter implements Step {
        final Value condition;

        Filter(Value condition) {
            this.condition = condition;
        }
    }

    /** New columns, each a value over the row under the step. */
    static final class Compute implements Step {
        final List<Value> values;
        final int[] makes;

        Compute(List<Value> values, int[] makes) {
            this.values = values;
            this.makes = makes;
        }
    }

    /** Each different row once. */
    static final class Distinct implements Step {
    }

    /** The rows in the order of its keys, the first key deciding first; {@code reads} is each key's column. */
    static final class Order implements Step {
        final List<TypedSort.TypedSortKey> keys;
        final int[] reads;

        Order(List<TypedSort.TypedSortKey> keys, int[] reads) {
            this.keys = keys;
            this.reads = reads;
        }
    }

    /** The rows after the first {@code skip}, and at most {@code keep} of those; -1 where the step says neither. */
    static final class Cut implements Step {
        final long skip;
        final long keep;

        Cut(long skip, long keep) {
            this.skip = skip;
            this.keep = keep;
        }
    }

    /**
     * A value in its typed form, the variables it reads rows through with each one's row, and the columns it reads
     * of them. A step's value reads one row; a join's condition reads its two sides'.
     */
    static final class Value {
        final TypedSpec body;
        final List<String> through;
        final List<Row> rows;
        final int[] reads;

        Value(TypedSpec body, List<String> through, List<Row> rows, int[] reads) {
            this.body = body;
            this.through = through;
            this.rows = rows;
            this.reads = reads;
        }
    }

    /** A row as a step sees it: its columns' numbers by the names the step knows them by. */
    abstract static class Row {
        /** The number of the column this row knows as {@code name}; -1 where it has none. */
        abstract int find(String name);

        /** How many columns the row has. Only the rows of tables and joins are counted and listed. */
        int width() {
            throw new IllegalStateException("not the rows of a table or a join");
        }

        /** Every column of the row into {@code names} and {@code ids} from {@code at} on, each name after
         *  {@code prefix}: where the next row's columns go. */
        int list(String prefix, String[] names, int[] ids, int at) {
            throw new IllegalStateException("not the rows of a table or a join");
        }
    }

    /** The row a plan's rows begin with, a table's or that of rows put together: a column takes its number when it is
     *  first read, so a wide table costs what is read of it. */
    private static final class TableRow extends Row {
        private final Draft draft;
        private final int read;
        private final List<Type.Column> declared;
        private final HashMap<String, Integer> given = new HashMap<>();
        /** Where each column stands, by name: filled once a wide table is read widely, empty until then. */
        private final HashMap<String, Integer> slots = new HashMap<>();

        TableRow(Draft draft, int read, List<Type.Column> declared) {
            this.draft = draft;
            this.read = read;
            this.declared = declared;
        }

        @Override
        int find(String name) {
            Integer id = given.get(name);
            if (id != null) {
                return id;
            }
            int slot = slot(name);
            if (slot < 0) {
                return -1;
            }
            int n = draft.column(name, read, slot);
            given.put(name, n);
            return n;
        }

        @Override
        int width() {
            return declared.size();
        }

        /** Whether {@code rows} begin with this table's columns, in its order. */
        boolean leads(Type.RelationType rows) {
            if (rows.columns().size() < declared.size()) {
                return false;
            }
            for (int i = 0; i < declared.size(); i++) {
                if (!rows.columns().get(i).name().equals(declared.get(i).name())) {
                    return false;
                }
            }
            return true;
        }

        @Override
        int list(String prefix, String[] names, int[] ids, int at) {
            for (int i = 0; i < declared.size(); i++) {
                String name = declared.get(i).name();
                names[at + i] = prefix + name;
                ids[at + i] = find(name);
            }
            return at + declared.size();
        }

        private int slot(String name) {
            if (declared.size() > WIDE && given.size() >= WIDE) {
                if (slots.isEmpty()) {
                    for (int i = 0; i < declared.size(); i++) {
                        slots.putIfAbsent(declared.get(i).name(), i);
                    }
                }
                Integer slot = slots.get(name);
                return slot == null ? -1 : slot;
            }
            for (int i = 0; i < declared.size(); i++) {
                if (declared.get(i).name().equals(name)) {
                    return i;
                }
            }
            return -1;
        }
    }

    /** The columns a project or a select gives, in its order. */
    private static final class Listed extends Row {
        final LinkedHashMap<String, Integer> columns = new LinkedHashMap<>();

        @Override
        int find(String name) {
            Integer id = columns.get(name);
            return id == null ? -1 : id;
        }
    }

    /** A row with the columns an extend adds over it. */
    private static final class Extended extends Row {
        final Row under;
        final Map<String, Integer> added = new HashMap<>();

        Extended(Row under) {
            this.under = under;
        }

        @Override
        int find(String name) {
            Integer id = added.get(name);
            return id != null ? id : under.find(name);
        }
    }

    /** The rows of a join: its left side's, then its right side's under the join's prefix. */
    private static final class Joined extends Row {
        final Row left;
        final Row right;
        final String prefix;

        Joined(Row left, Row right, String prefix) {
            this.left = left;
            this.right = right;
            this.prefix = prefix;
        }

        @Override
        int find(String name) {
            int id = left.find(name);
            if (id >= 0) {
                return id;
            }
            return name.startsWith(prefix) ? right.find(name.substring(prefix.length())) : -1;
        }

        @Override
        int width() {
            return left.width() + right.width();
        }

        @Override
        int list(String before, String[] names, int[] ids, int at) {
            return right.list(before + prefix, names, ids, left.list(before, names, ids, at));
        }
    }

    /** A table with more columns than this, once as many of them are read, is read through an index of their names. */
    private static final int WIDE = 12;

    final List<Step> steps;
    private final String[] names;
    private final int[] from;
    private final int[] slots;
    private final int reads;
    private final int[] answer;
    private final int whole;
    private final boolean named;

    private Plan(Draft draft, int[] answer, int whole, boolean named) {
        this.steps = List.copyOf(draft.steps);
        this.names = Arrays.copyOf(draft.names, draft.columns);
        this.from = Arrays.copyOf(draft.from, draft.columns);
        this.slots = Arrays.copyOf(draft.slots, draft.columns);
        this.reads = draft.reads;
        this.answer = answer;
        this.whole = whole;
        this.named = named;
    }

    /** How many tables the plan reads. */
    int reads() {
        return reads;
    }

    /** How many columns the plan has numbered. */
    int columns() {
        return names.length;
    }

    /** The name column {@code id} was born with. */
    String nameOf(int id) {
        return names[id];
    }

    /** Whether column {@code id} is one its rows begin with, a table's or that of rows put together, and not made. */
    boolean ofATable(int id) {
        return from[id] >= 0;
    }

    /** Which of the plan's reads the table's own column {@code id} is of. */
    int readOf(int id) {
        return from[id];
    }

    /** Where the table's own column {@code id} stands in its table's row. */
    int slotOf(int id) {
        return slots[id];
    }

    /** The answer's columns, in the order of the query's type; those of {@link #whole} have no number here. */
    int[] answer() {
        return answer;
    }

    /** How many of the answer's leading columns are the first table's whole row, which no step of the query listed. */
    int whole() {
        return whole;
    }

    /** Whether the answer's columns were picked by name from rows that had them, and not made by a step. */
    boolean named() {
        return named;
    }

    // ------------------------------------------------------------------ the plan of a query

    /**
     * {@code query} as a plan, or null where it has a step the plan does not have yet. Today's plan is what one
     * select holds, in a select's own order: a table or the rows of several queries put together, the tables joined
     * to it one after another, the conditions on the rows, one list of columns over them, each different row once,
     * the rows in an order, the rows cut. Nothing is lowered and no name is taken here, so a null costs the query
     * nothing.
     */
    static @com.legend.base.Nullable Plan of(Lowerer lowerer, TypedSpec query) {
        TypedSpec root = query;
        while (root instanceof TypedFrom from) {
            root = from.source();
        }
        Type.RelationType asked = Type.schemaView(root.info().type());
        if (asked == null || nests(asked)) {
            return null;
        }
        // a select's last parts, read from its end: the rows cut, in an order, each different row once
        TypedSpec node = root;
        Cut cut = null;
        if (node instanceof TypedLimit limit) {
            long keep = count(limit.count());
            if (keep < 0) {
                return null;
            }
            cut = new Cut(-1, keep);
            node = limit.source();
        }
        if (node instanceof TypedDrop drop) {
            long skip = count(drop.count());
            if (skip < 0) {
                return null;
            }
            cut = new Cut(skip, cut == null ? -1 : cut.keep);
            node = drop.source();
        } else if (cut == null && node instanceof TypedSlice slice) {
            long start = count(slice.start());
            long stop = count(slice.stop());
            if (start < 0 || stop < start) {
                return null;
            }
            cut = new Cut(start == 0 ? -1 : start, stop - start);
            node = slice.source();
        }
        TypedSort sort = node instanceof TypedSort s ? s : null;
        if (sort != null) {
            node = sort.source();
        }
        TypedDistinct distinct = node instanceof TypedDistinct d ? d : null;
        if (distinct != null) {
            node = distinct.source();
        }
        // the one list of columns, where the query has one, is under those
        TypedSpec rows = switch (node) {
            case TypedProject p -> p.source();
            case TypedExtend e -> e.source();
            case TypedSelect sel when Fold.restrictOverWholeRowDistinct(sel) == null -> sel.source();
            default -> node;
        };
        Draft draft = new Draft(lowerer);
        // each different row of rows put together, whole, is how those rows are put together and no step after
        TypedDistinct once = distinct != null && rows == node && node instanceof TypedConcatenate
                && Lowerer.wholeRow(distinct) ? distinct : null;
        if (once != null) {
            distinct = null;
        }
        Row row = once != null ? draft.combine((TypedConcatenate) node, once, draft.steps)
                : draft.chain(rows, draft.steps);
        if (row != null && rows != node) {
            row = draft.listing(node, row);
        }
        boolean named = node instanceof TypedSelect && rows != node;
        // a distinct that names its columns lists them, each one the rows under it have
        if (row != null && distinct != null && !distinct.columns().isEmpty()) {
            row = draft.narrowed(distinct.columns(), row);
            named = true;
        }
        if (row == null) {
            return null;
        }
        if (distinct != null) {
            draft.steps.add(new Distinct());
        }
        if (sort != null) {
            Order order = draft.order(sort, row);
            if (order == null) {
                return null;
            }
            draft.steps.add(order);
        }
        if (cut != null) {
            draft.steps.add(cut);
        }
        Row passed = row instanceof Extended x ? x.under : row;
        while (passed instanceof Joined j) {
            passed = j.left;
        }
        // the first table's whole row, where no step listed it, is given as it is: none of it is numbered for that
        int whole = passed instanceof TableRow t && t.leads(asked) ? t.declared.size() : 0;
        int[] answer = new int[asked.columns().size()];
        Arrays.fill(answer, 0, whole, -1);
        for (int i = whole; i < answer.length; i++) {
            answer[i] = row.find(asked.columns().get(i).name());
            if (answer[i] < 0) {
                return null;
            }
        }
        return new Plan(draft, answer, whole, named);
    }

    /** A count the query wrote as a whole number, or -1: a count that is worked out is not the plan's yet. */
    private static long count(TypedSpec count) {
        if (count instanceof TypedCInteger c && !(c.value() instanceof java.math.BigInteger)) {
            return Math.max(-1, c.value().longValue());
        }
        return -1;
    }

    /** Whether a column of {@code rows} is itself a row, which a statement gives as several columns. */
    private static boolean nests(Type.RelationType rows) {
        for (Type.Column c : rows.columns()) {
            if (c.type() instanceof Type.RelationType) {
                return true;
            }
        }
        return false;
    }

    /** A plan while it is made: its steps so far, and the columns numbered so far. */
    private static final class Draft {
        private final Lowerer lowerer;
        final ArrayList<Step> steps = new ArrayList<>();
        String[] names = new String[16];
        int[] from = new int[16];
        int[] slots = new int[16];
        int columns;
        int reads;
        /** The made columns that are another column under a new name: a value that is one read of its row. */
        final BitSet renames = new BitSet();

        Draft(Lowerer lowerer) {
            this.lowerer = lowerer;
        }

        /** A new column's number: {@code name}, at {@code slot} of the row of read {@code read}, or made (-1, -1). */
        int column(String name, int read, int slot) {
            if (columns == names.length) {
                names = Arrays.copyOf(names, columns * 2);
                from = Arrays.copyOf(from, columns * 2);
                slots = Arrays.copyOf(slots, columns * 2);
            }
            names[columns] = name;
            from[columns] = read;
            slots[columns] = slot;
            return columns++;
        }

        /** {@code table}'s read added to {@code into}: its row, or null where a column of it is itself a row. */
        @com.legend.base.Nullable Row read(TypedTableReference table, List<Step> into) {
            Type.RelationType declared = Type.schemaView(table.info().type());
            if (declared == null || nests(declared)) {
                return null;
            }
            Read read = new Read(table, reads++);
            into.add(read);
            return new TableRow(this, read.number, declared.columns());
        }

        /** {@code together}'s rows added to {@code into}, each different one once where {@code once} says so: their
         *  row, or null where one of its queries is no plan. */
        @com.legend.base.Nullable Row combine(TypedConcatenate together, @com.legend.base.Nullable TypedDistinct once,
                List<Step> into) {
            Type.RelationType declared = Type.schemaView(together.info().type());
            ArrayList<Plan> branches = new ArrayList<>();
            if (declared == null || nests(declared) || !branches(together, branches)) {
                return null;
            }
            Combine combine = new Combine(together, List.copyOf(branches), once, reads++);
            into.add(combine);
            return new TableRow(this, combine.number, declared.columns());
        }

        /** The plans of {@code together}'s queries into {@code out}, in the order its union has them; false where a
         *  query is no plan. */
        private boolean branches(TypedConcatenate together, List<Plan> out) {
            ArrayList<TypedSpec> queries = new ArrayList<>();
            Lowerer.together(together, queries);
            for (TypedSpec query : queries) {
                Plan plan = Plan.of(lowerer, query);
                if (plan == null) {
                    return false;
                }
                out.add(plan);
            }
            return true;
        }

        /**
         * The steps of {@code node}'s rows added to {@code into}, and the row they give: a table's read, the
         * conditions on its rows, the tables joined to them one after another, and the conditions on those. Null
         * where the plan has no such step; a condition between two joins, which makes the first a table of its own,
         * is not the plan's yet.
         */
        @com.legend.base.Nullable Row chain(TypedSpec node, List<Step> into) {
            ArrayList<TypedSpec> over = new ArrayList<>();
            TypedSpec s = node;
            while (!(s instanceof TypedTableReference || s instanceof TypedConcatenate)) {
                TypedSpec under = switch (s) {
                    case TypedFilter f when f.stamp() == TypedFilter.Stamp.NONE -> f.source();
                    case TypedJoin j -> j.left();
                    default -> null;
                };
                if (under == null) {
                    return null;
                }
                over.add(s);
                s = under;
            }
            Row row = s instanceof TypedConcatenate together ? combine(together, null, into)
                    : read((TypedTableReference) s, into);
            boolean joined = false;
            boolean heldSince = false;
            for (int i = over.size() - 1; i >= 0 && row != null; i--) {
                if (over.get(i) instanceof TypedJoin j) {
                    row = heldSince ? null : join(j, row, into);
                    joined = true;
                } else {
                    Filter held = held((TypedFilter) over.get(i), row);
                    if (held == null) {
                        return null;
                    }
                    into.add(held);
                    heldSince = joined;
                }
            }
            return row;
        }

        /** The query's one list of columns, {@code node}, as the step over {@code row}: the row it gives. */
        @com.legend.base.Nullable Row listing(TypedSpec node, Row row) {
            return switch (node) {
                case TypedProject p -> compute(p.columns(), row, new Listed());
                case TypedExtend e -> compute(e.columns(), row, new Extended(row));
                case TypedSelect sel -> narrowed(sel.columns(), row);
                default -> throw new IllegalStateException("not a list of columns: " + node.getClass().getSimpleName());
            };
        }

        /** {@code row} narrowed to {@code columns}, in their order. */
        @com.legend.base.Nullable Row narrowed(List<String> columns, Row row) {
            Listed out = new Listed();
            for (String name : columns) {
                int id = row.find(name);
                if (id < 0) {
                    return null;
                }
                out.columns.put(name, id);
            }
            return out;
        }

        /**
         * {@code sort} as the step over {@code row}. A key is a column of a table, under whatever name the row has
         * it: such a key is written where the rows are made, which a key that is worked out may not be.
         */
        @com.legend.base.Nullable Order order(TypedSort sort, Row row) {
            int[] keys = new int[sort.keys().size()];
            for (int i = 0; i < keys.length; i++) {
                int id = row.find(sort.keys().get(i).column());
                if (id < 0 || (from[id] < 0 && !renames.get(id))) {
                    return null;
                }
                keys[i] = id;
            }
            return new Order(sort.keys(), keys);
        }

        private @com.legend.base.Nullable Filter held(TypedFilter f, Row row) {
            if (f.predicate().parameters().size() != 1) {
                return null;
            }
            Value condition = value(f.predicate(), LambdaBinding.last(f.predicate()), List.of(row));
            return condition == null ? null : new Filter(condition);
        }

        /**
         * {@code j} as a step over {@code left}, added to {@code into}. The plan's join keeps every row of its left
         * side or only the matched ones, and names its right side's columns under a prefix.
         */
        private @com.legend.base.Nullable Row join(TypedJoin j, Row left, List<Step> into) {
            String kind = j.kind().value();
            if (j.prefix().isEmpty() || !(kind.equals("LEFT") || kind.equals("INNER"))
                    || j.condition().parameters().size() != 2) {
                return null;
            }
            ArrayList<Step> side = new ArrayList<>();
            Row right = chain(j.right(), side);
            if (right == null) {
                return null;
            }
            Value on = value(j.condition(), LambdaBinding.last(j.condition()), List.of(left, right));
            if (on == null) {
                return null;
            }
            Whole whole = null;
            if (right instanceof Joined joined) {
                String[] names = new String[right.width()];
                int[] ids = new int[names.length];
                right.list("", names, ids, 0);
                Row first = joined;
                while (first instanceof Joined f) {
                    first = f.left;
                }
                whole = new Whole(names, ids, first.width(), j.right().info());
            }
            into.add(new Join(List.copyOf(side), kind, on, j.userCondition(), j.frameName(), j.prefix().get(), whole));
            return new Joined(left, right, j.prefix().get());
        }

        private @com.legend.base.Nullable Row compute(List<TypedFuncCol> columns, Row row, Row out) {
            Map<String, Integer> named = out instanceof Listed l ? l.columns : ((Extended) out).added;
            List<Value> values = new ArrayList<>(columns.size());
            int[] makes = new int[columns.size()];
            for (int i = 0; i < makes.length; i++) {
                TypedFuncCol c = columns.get(i);
                if (Fold.isManyScalarCol(c)) {
                    return null;
                }
                TypedSpec body = CastPolicy.cellRootUnwrapWire(LambdaBinding.last(c.fn()));
                Value v = value(c.fn(), body, List.of(row));
                if (v == null) {
                    return null;
                }
                values.add(v);
                makes[i] = column(c.name(), -1, -1);
                if (oneRead(body) instanceof TypedPropertyAccess read && read.source() instanceof TypedVariable through
                        && v.through.contains(through.name()) && v.reads.length == 1 && from[v.reads[0]] >= 0) {
                    renames.set(makes[i]);
                }
            }
            // a step's values read the row under it, never each other: its columns are named once all are made
            for (int i = 0; i < makes.length; i++) {
                named.put(columns.get(i).name(), makes[i]);
            }
            steps.add(new Compute(List.copyOf(values), makes));
            return out;
        }

        /** {@code body} past the marks that say its value is one and write nothing themselves. */
        private static TypedSpec oneRead(TypedSpec body) {
            TypedSpec s = body;
            while (s instanceof TypedNativeCall c && c.args().size() == 1
                    && Pure.Lite.TRUST_ONE.equals(c.callee().qualifiedName())) {
                s = c.args().get(0);
            }
            return s;
        }

        /** {@code fn}'s one statement as a value, each of its parameters reading the row of {@code rows} it stands at. */
        private @com.legend.base.Nullable Value value(TypedLambda fn, TypedSpec body, List<Row> rows) {
            if (fn.body().size() != 1 || fn.parameters().size() > rows.size()) {
                return null;
            }
            List<String> through = fn.parameters();
            Reads reads = new Reads(lowerer, through, rows);
            return reads.of(body) ? new Value(body, through, rows, Arrays.copyOf(reads.ids, reads.count)) : null;
        }
    }

    /**
     * What a value reads of its row, found in its typed form before any of it is written. A value is the plan's
     * where every part of it is a kind listed here and its row is read only a column at a time: a table query inside
     * it, a read of the whole row, a total, or a variable nothing here binds leave the query to the fold rules.
     */
    private static final class Reads {
        private final Lowerer lowerer;
        private final List<String> through;
        private final List<Row> rows;
        private final ArrayList<String> inner = new ArrayList<>();
        int[] ids = new int[4];
        int count;

        Reads(Lowerer lowerer, List<String> through, List<Row> rows) {
            this.lowerer = lowerer;
            this.through = through;
            this.rows = rows;
        }

        boolean of(TypedSpec v) {
            return switch (v) {
                case TypedCInteger i -> true;
                case TypedCString s -> true;
                case TypedCBoolean b -> true;
                case TypedCFloat f -> true;
                case TypedCDecimal d -> true;
                case TypedCDate d -> true;
                case TypedCTime t -> true;
                case TypedEnumValue e -> true;
                case TypedTypeRef t -> true;
                case TypedVariable var -> inner.contains(var.name())
                        || (!through.contains(var.name()) && lowerer.letBound(var.name()));
                case TypedPropertyAccess p when p.source() instanceof TypedVariable var
                        && through.contains(var.name()) && !inner.contains(var.name()) ->
                        column(p, rows.get(through.indexOf(var.name())));
                case TypedPropertyAccess p -> of(p.source());
                // a total with no rule of its own as a value is its group's to write, and a calendar's total likewise
                case TypedNativeCall c -> (Scalars.ruled(c) || Aggregates.reducerOrNull(c.callee()) == null)
                        && CalendarAgg.calendarCallOf(c) == null && all(c.children());
                case TypedIf i -> all(i.children());
                case TypedCollection c -> all(c.children());
                case TypedCast c -> all(c.children());
                case TypedLambda l -> lambda(l);
                default -> false;
            };
        }

        private boolean column(TypedPropertyAccess p, Row row) {
            if (p.info().type() instanceof Type.RelationType) {
                return false;
            }
            int id = row.find(p.property());
            if (id < 0) {
                return false;
            }
            if (count == ids.length) {
                ids = Arrays.copyOf(ids, count * 2);
            }
            ids[count++] = id;
            return true;
        }

        private boolean lambda(TypedLambda l) {
            for (String name : l.parameters()) {
                if (through.contains(name)) {
                    return false;
                }
            }
            int was = inner.size();
            inner.addAll(l.parameters());
            boolean all = all(l.body());
            while (inner.size() > was) {
                inner.remove(inner.size() - 1);
            }
            return all;
        }

        private boolean all(List<TypedSpec> parts) {
            for (TypedSpec part : parts) {
                if (!of(part)) {
                    return false;
                }
            }
            return true;
        }
    }
}
