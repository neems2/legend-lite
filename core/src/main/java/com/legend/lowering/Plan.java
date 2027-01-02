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
import com.legend.compiler.spec.typed.TypedAggCol;
import com.legend.compiler.spec.typed.TypedAggregate;
import com.legend.compiler.spec.typed.TypedCast;
import com.legend.compiler.spec.typed.TypedCollection;
import com.legend.compiler.spec.typed.TypedConcatenate;
import com.legend.compiler.spec.typed.TypedDeployedRead;
import com.legend.compiler.spec.typed.TypedDistinct;
import com.legend.compiler.spec.typed.TypedDrop;
import com.legend.compiler.spec.typed.TypedEnumValue;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedExtendAgg;
import com.legend.compiler.spec.typed.TypedExtendWindow;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedGraphTree;
import com.legend.compiler.spec.typed.TypedGroupBy;
import com.legend.compiler.spec.typed.TypedHeldTable;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedJoin;
import com.legend.compiler.spec.typed.TypedCollectionRelation;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedLimit;
import com.legend.compiler.spec.typed.TypedMap;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedRename;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSerializeGraph;
import com.legend.compiler.spec.typed.TypedSlice;
import com.legend.compiler.spec.typed.TypedSort;
import com.legend.compiler.spec.typed.TypedSortBy;
import com.legend.compiler.spec.typed.TypedSourceUrl;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedTds;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.compiler.spec.typed.TypedViewRelation;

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
 * plan's one statement. A plan's steps are what one select holds; the rows of a plan are what the plan of the steps
 * after them begins at ({@link Rows}). {@link #of} answers null for a query with a step the plan does not have yet,
 * and the fold rules write that query.
 */
final class Plan {

    /** One step of a plan. */
    sealed interface Step permits Source, Filter, Compute, Window, Join, Spread, Group, Choice, Constants, Distinct, Order,
            OrderBy,
            Cut {
    }

    /** A step that rows begin at; {@code number} says which of the plan's reads it is, the first being 0. */
    sealed interface Source extends Step permits Read, Document, Written, Combine, Rows, Shared, Kept, Deployed {
        int number();
    }

    /**
     * The rows of a plan under this one, as a table of their own: a step that cannot be said in the select those
     * rows are made in reads them here.
     */
    static final class Rows implements Source {
        final Plan plan;
        final int number;
        /** Whether the order those rows are in is said again over them, where each of its keys is a column they
         *  show: the rows are put in the order of another value, and theirs decides among the rows it leaves equal. */
        final boolean ordered;

        Rows(Plan plan, int number, boolean ordered) {
            this.plan = plan;
            this.number = number;
            this.ordered = ordered;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /** The rows written in the query itself. */
    /**
     * The rows of a relation the statement reads more than once, read by the name its statement's head gives them.
     * {@code node} is the relation: it has one plan however often it is read, which every plan that reads it holds.
     */
    static final class Shared implements Source {
        final TypedSpec node;
        final int number;

        Shared(TypedSpec node, int number) {
            this.node = node;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /** The relations a statement reads more than once, and the one plan of each. */
    static final class Shares {
        private final java.util.Set<TypedSpec> nodes;
        private final Map<TypedSpec, Plan> plans = new java.util.IdentityHashMap<>();
        private final java.util.Set<TypedSpec> asked = java.util.Collections.newSetFromMap(
                new java.util.IdentityHashMap<>());

        Shares(java.util.Set<TypedSpec> nodes) {
            this.nodes = nodes;
        }

        /** The plan of {@code node}, one of the relations, made the first time it is asked for; null where it has
         *  none. */
        @com.legend.base.Nullable Plan of(Lowerer lowerer, TypedSpec node) {
            if (asked.add(node)) {
                Plan plan = Plan.of(lowerer, node, null, null, this, node);
                if (plan != null) {
                    plans.put(node, plan);
                }
                return plan;
            }
            return plans.get(node);
        }

        /** Whether a plan reads {@code node} by the name its statement gives it: one of the relations, but one the
         *  statement surely writes where each read of it stands, whose steps are then the steps of whatever reads
         *  it. */
        boolean names(Lowerer lowerer, TypedSpec node) {
            if (!nodes.contains(node)) {
                return false;
            }
            Plan plan = of(lowerer, node);
            return plan == null || !plan.whereRead();
        }
    }

    static final class Written implements Source {
        final TypedTds rows;
        final int number;

        Written(TypedTds rows, int number) {
            this.rows = rows;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /** The rows of the document at a URL. */
    static final class Document implements Source {
        final TypedSourceUrl at;
        final int number;

        Document(TypedSourceUrl at, int number) {
            this.at = at;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /** The rows of a table the statement's session holds. */
    static final class Kept implements Source {
        final TypedHeldTable table;
        final int number;

        Kept(TypedHeldTable table, int number) {
            this.table = table;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
    }

    /** The rows deployed for an access point. */
    static final class Deployed implements Source {
        final TypedDeployedRead read;
        final int number;

        Deployed(TypedDeployedRead read, int number) {
            this.read = read;
            this.number = number;
        }

        @Override
        public int number() {
            return number;
        }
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
     * The rows so far, each beside each value of a list it holds: {@code list} is the list, read of the row, and
     * {@code rows} says what the value and its place in the list are called. {@code number} is which of the plan's
     * reads the values are.
     */
    static final class Spread implements Step {
        final Value list;
        final TypedCollectionRelation rows;
        final int number;

        Spread(Value list, TypedCollectionRelation rows, int number) {
            this.list = list;
            this.rows = rows;
            this.number = number;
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

    /** The rows its condition holds for. Where the condition reads a column worked out in the select it is in,
     *  {@code under} is the rows as a select lists them, as it is for a {@link Compute}. */
    private static final int[] NO_COLUMNS = new int[0];

    static final class Filter implements Step {
        final Value condition;
        /** Whether the condition is a mapping's own, which ties these rows to a row outside them. */
        final boolean mapping;
        final @com.legend.base.Nullable Listing under;
        /** The columns, of tables joined under no prefix, that a list gave before the condition: each carries what
         *  it did when it was listed, whatever rows the condition leaves. */
        final int[] listed;
        /** Whether the condition is on groups, in the select that makes them: it reads a key and a total as that
         *  select wrote them. */
        final boolean groups;

        Filter(Value condition, boolean mapping, @com.legend.base.Nullable Listing under, int[] listed,
                boolean groups) {
            this.condition = condition;
            this.mapping = mapping;
            this.under = under;
            this.listed = listed;
            this.groups = groups;
        }
    }

    /**
     * New columns, each a value over the row under the step. Where a value reads a column worked out in the select
     * it is in, {@code under} is that row as a select lists it: such a read writes the column's value again, and the
     * writer makes the rows a table of their own where that would grow the statement past its limit. {@code keeps}
     * is whether the step's rows have the columns under it too. Where one value is a list, {@code list} is which:
     * each row is then beside each value of it, a row whose list has none beside none, and {@code each} is what
     * such a value is.
     */
    static final class Compute implements Step {
        final List<Value> values;
        final int[] makes;
        final @com.legend.base.Nullable Listing under;
        final boolean keeps;
        final int list;
        final @com.legend.base.Nullable Type each;

        Compute(List<Value> values, int[] makes, @com.legend.base.Nullable Listing under, boolean keeps, int list,
                @com.legend.base.Nullable Type each) {
            this.values = values;
            this.makes = makes;
            this.under = under;
            this.keeps = keeps;
            this.list = list;
            this.each = each;
        }
    }

    /**
     * Columns worked out of each row and the rows around it: the window columns of {@code node}, or its totals over
     * every row. The rows keep the columns under them; {@code under} is that row as a select lists it, over which
     * the rule for such columns writes them, and {@code makes} numbers them in the order it does.
     */
    static final class Window implements Step {
        final TypedSpec node;
        final Listing under;
        final int[] makes;

        Window(TypedSpec node, Listing under, int[] makes) {
            this.node = node;
            this.under = under;
            this.makes = makes;
        }
    }

    /**
     * A row's columns as a select that gives them lists them: the number of each, in the order of {@code type}. The
     * first {@code whole} are a table's whole row, which is given as it is and not numbered; {@code picked} are those
     * a step picked by name. {@code base} is the row the list begins with: the row itself, or the one an extend adds
     * its columns to. {@code every} is whether the whole row is that of every table joined, under no prefix, and not
     * the first table's alone.
     */
    static final class Listing {
        final int[] answer;
        final int whole;
        final BitSet picked;
        final ExprType type;
        final @com.legend.base.Nullable Row base;
        final boolean every;

        Listing(int[] answer, int whole, BitSet picked, ExprType type, @com.legend.base.Nullable Row base,
                boolean every) {
            this.answer = answer;
            this.whole = whole;
            this.picked = picked;
            this.type = type;
            this.base = base;
            this.every = every;
        }
    }

    /**
     * The rows as groups, one for each different set of keys, with its keys and then its totals: rows of
     * {@code type}. With no keys the rows are one group. A key or a total reads {@code row}, the rows grouped, by
     * whatever name it wrote: {@code through} is the names its own functions bind, {@code reads} every column they
     * read, {@code makes} the columns the groups have.
     */
    static final class Group implements Step {
        final List<TypedGroupBy.GroupKey> keys;
        final List<TypedAggCol> totals;
        final ExprType type;
        final Row row;
        final List<String> through;
        final int[] reads;
        final int[] makes;
        /** The rows grouped as a select lists them, where a key or a total reads a column worked out in the select
         *  it is in, as it is for a {@link Compute}. */
        final @com.legend.base.Nullable Listing under;

        Group(List<TypedGroupBy.GroupKey> keys, List<TypedAggCol> totals, ExprType type, Row row, List<String> through,
                int[] reads, int[] makes, @com.legend.base.Nullable Listing under) {
            this.keys = keys;
            this.totals = totals;
            this.type = type;
            this.row = row;
            this.through = through;
            this.reads = reads;
            this.makes = makes;
            this.under = under;
        }
    }

    /** Columns of groups that read no row, {@code columns}, listed after the groups' keys and totals: {@code makes}
     *  numbers them, and the rows with them are of {@code type}. */
    static final class Constants implements Step {
        final List<TypedFuncCol> columns;
        final int[] makes;
        final ExprType type;

        Constants(List<TypedFuncCol> columns, int[] makes, ExprType type) {
            this.columns = columns;
            this.makes = makes;
            this.type = type;
        }
    }

    /** The groups' columns narrowed to {@code columns}, in that order: rows of {@code type}. */
    static final class Choice implements Step {
        final List<String> columns;
        final ExprType type;

        Choice(List<String> columns, ExprType type) {
            this.columns = columns;
            this.type = type;
        }
    }

    /** Each different row once. */
    static final class Distinct implements Step {
    }

    /** The rows in the order of its keys, the first key deciding first; {@code reads} is each key's column. A key
     *  is spelled by the answer's name for it, but where groups are put in the order of a total from outside.
     *  {@code under} is the rows as a select lists them, where a key is a column worked out in that select: a key
     *  that cannot be written again in the order is read of those rows as a table of their own. */
    static final class Order implements Step {
        final List<TypedSort.TypedSortKey> keys;
        final int[] reads;
        final boolean named;
        final @com.legend.base.Nullable Listing under;

        Order(List<TypedSort.TypedSortKey> keys, int[] reads, boolean named,
                @com.legend.base.Nullable Listing under) {
            this.keys = keys;
            this.reads = reads;
            this.named = named;
            this.under = under;
        }
    }

    /** The rows in the order of a value worked out of each. */
    static final class OrderBy implements Step {
        final Value key;
        final boolean ascending;

        OrderBy(Value key, boolean ascending) {
            this.key = key;
            this.ascending = ascending;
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
        /** Whether it reads a column worked out in the select it is in. */
        final boolean copies;

        Value(TypedSpec body, List<String> through, List<Row> rows, int[] reads, boolean copies) {
            this.body = body;
            this.through = through;
            this.rows = rows;
            this.reads = reads;
            this.copies = copies;
        }
    }

    /** A row as a step sees it: its columns' numbers by the names the step knows them by. */
    abstract static class Row {
        /** The number of the column this row knows as {@code name}; -1 where it has none. */
        abstract int find(String name);

        /** Whether the row has {@code name} as a column picked by name from rows that had it: one a step made, or
         *  a table's own, is not. */
        boolean picked(String name) {
            return false;
        }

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
            return follows(rows, 0);
        }

        /** Whether {@code rows} have this table's columns, in its order, from their column {@code at} on. */
        boolean follows(Type.RelationType rows, int at) {
            if (rows.columns().size() < at + declared.size()) {
                return false;
            }
            for (int i = 0; i < declared.size(); i++) {
                if (!rows.columns().get(at + i).name().equals(declared.get(i).name())) {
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

    /** The columns a project or a select gives, in its order: {@code named} where they were picked by name from
     *  rows that had them. */
    private static final class Listed extends Row {
        final LinkedHashMap<String, Integer> columns = new LinkedHashMap<>();
        private final boolean named;

        Listed(boolean named) {
            this.named = named;
        }

        @Override
        boolean picked(String name) {
            return named && columns.containsKey(name);
        }

        @Override
        int find(String name) {
            Integer id = columns.get(name);
            return id == null ? -1 : id;
        }
    }

    /**
     * A row with the columns extends add over it. Extends one after another share what they add, so a column is
     * found in one look however many they are: each row has the columns numbered before it was made, a later
     * extend's being numbered after.
     */
    private static final class Extended extends Row {
        final Row under;
        private final Map<String, Integer> added;
        private final int made;
        private final int has;

        /** {@code under} with those of {@code added} numbered below {@code made}, which are all it holds now. */
        Extended(Row under, Map<String, Integer> added, int made) {
            this.under = under;
            this.added = added;
            this.made = made;
            this.has = added.size();
        }

        /** What an extend of {@code columns} over this row adds them to: this row's own, where no extend has added
         *  to it since and none of the names is in it; else null. */
        @com.legend.base.Nullable Map<String, Integer> more(List<TypedFuncCol> columns) {
            if (added.size() != has) {
                return null;
            }
            for (TypedFuncCol c : columns) {
                if (added.containsKey(c.name())) {
                    return null;
                }
            }
            return added;
        }

        /** What columns named {@code names} over this row are added to, as an extend's are. */
        @com.legend.base.Nullable Map<String, Integer> named(List<String> names) {
            if (added.size() != has) {
                return null;
            }
            for (String name : names) {
                if (added.containsKey(name)) {
                    return null;
                }
            }
            return added;
        }

        @Override
        int find(String name) {
            Integer id = added.get(name);
            return id != null && id < made ? id : under.find(name);
        }

        @Override
        boolean picked(String name) {
            Integer id = added.get(name);
            return !(id != null && id < made) && under.picked(name);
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
    private final Listing listing;
    /** The rows' type as the last step that lists their columns gives it: what each column of the answer carries. */
    final ExprType type;
    /** The table queries inside this plan's values, and the graphs that write objects of rows, and for each the plan
     *  of it or of its rows: none for most plans. */
    private final List<TypedSpec> queries;
    private final List<Plan> inside;
    /** The values of this plan that the value code writes as a table query of its own making, and for each the
     *  query, one of {@link #queries}: the value code reads it here in place of making it again. */
    private final List<TypedSpec> values;
    private final List<TypedSpec> said;

    private Plan(List<TypedSpec> queries, List<Plan> inside, ExprType type) {
        this.queries = queries;
        this.inside = inside;
        this.values = List.of();
        this.said = List.of();
        this.steps = List.of();
        this.names = new String[0];
        this.from = new int[0];
        this.slots = new int[0];
        this.reads = 0;
        this.listing = new Listing(new int[0], 0, new BitSet(), type, null, false);
        this.type = type;
    }

    private Plan(Draft draft, Listing listing) {
        this.queries = draft.queries == null ? List.of() : draft.queries;
        this.inside = draft.inside == null ? List.of() : draft.inside;
        this.values = draft.values == null ? List.of() : draft.values;
        this.said = draft.said == null ? List.of() : draft.said;
        this.steps = List.copyOf(draft.steps);
        this.names = Arrays.copyOf(draft.names, draft.columns);
        this.from = Arrays.copyOf(draft.from, draft.columns);
        this.slots = Arrays.copyOf(draft.slots, draft.columns);
        this.reads = draft.reads;
        this.listing = listing;
        this.type = listing.type;
    }

    /**
     * Whether a statement that reads this plan's rows more than once surely gives them a name: their select keeps no
     * order and says more than a read of its source does. The fold rules write a select in an order, the rows of
     * several queries as they come and a bare read of a source where each is read, and say which by the select they
     * wrote.
     */
    boolean named() {
        boolean more = listing.whole < listing.answer.length;
        for (Step step : steps) {
            if (step instanceof Order || step instanceof OrderBy || step instanceof Rows rows && saidAgain(rows)) {
                return false;
            }
            more |= step instanceof Filter || step instanceof Join || step instanceof Spread || step instanceof Group
                    || step instanceof Distinct || step instanceof Cut || step instanceof Window || step instanceof Rows
                    || step instanceof Combine;
        }
        Plan under = this;
        while (under.steps.get(0) instanceof Rows rows) {
            under = rows.plan;
        }
        return more && !(under.steps.get(0) instanceof Combine together && asTheyCome(together));
    }

    /**
     * Whether a statement that reads this plan's rows more than once surely writes them where each read stands: their
     * select is in an order, or is the rows of several queries as they come with no more than conditions and cuts
     * over them, or is a table and nothing else.
     */
    boolean whereRead() {
        boolean plain = listing.whole == listing.answer.length;
        for (Step step : steps) {
            if (step instanceof OrderBy || step instanceof Order order && order.reads.length > 0
                    || step instanceof Rows rows && saidAgain(rows)) {
                return true;
            }
            plain &= step instanceof Source || step instanceof Filter || step instanceof Cut;
        }
        return plain && (steps.get(0) instanceof Combine together ? asTheyCome(together)
                : steps.get(0) instanceof Read && steps.size() == 1);
    }

    /** Whether the select over {@code rows} says again an order they are in. */
    private static boolean saidAgain(Rows rows) {
        if (!rows.ordered) {
            return false;
        }
        for (Step step : rows.plan.steps) {
            if (step instanceof Order order && order.reads.length > 0) {
                return true;
            }
        }
        return rows.plan.steps.get(0) instanceof Rows under && saidAgain(under);
    }

    /** Whether {@code together} is written as rows in the order its queries give them. */
    private static boolean asTheyCome(Combine together) {
        return together.once == null && together.rows.of() != TypedConcatenate.Of.SETS;
    }

    /** Whether a value of this plan holds a table query. */
    boolean holdsQueries() {
        return !queries.isEmpty();
    }

    /** The plan of {@code query}, a table query inside one of this plan's values, or of the rows of {@code query},
     *  a graph that writes objects of them; null where it holds none of it. */
    @com.legend.base.Nullable Plan inside(TypedSpec query) {
        for (int i = 0; i < queries.size(); i++) {
            if (queries.get(i) == query) {
                return inside.get(i);
            }
        }
        return null;
    }

    /** The table query this plan made of {@code value}, which the value code writes as one; null where it made
     *  none. */
    @com.legend.base.Nullable TypedSpec said(TypedSpec value) {
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) == value) {
                return said.get(i);
            }
        }
        return null;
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
        return listing.answer;
    }

    /** How many of the answer's leading columns are the first table's whole row, which no step of the query listed. */
    int whole() {
        return listing.whole;
    }

    /** Whether the answer's column at {@code at} was picked by name from rows that had it, and not made by a step. */
    boolean picked(int at) {
        return listing.picked.get(at);
    }

    /** The answer's columns as the statement's select lists them. */
    Listing listing() {
        return listing;
    }

    // ------------------------------------------------------------------ the plan of a query

    /**
     * {@code query} as a plan, or null where it has a step the plan does not have yet. A plan's steps are what one
     * select holds: a table, the rows of several queries put together or the rows of another plan, the tables joined
     * to it, the conditions on the rows, their columns listed, each different row once, the rows in an order, the
     * rows cut. A step that cannot be said in the select of the steps under it begins a plan over theirs
     * ({@link Held#holds}). Nothing is lowered and no name is taken here, so a null costs the query nothing.
     */
    static @com.legend.base.Nullable Plan of(Lowerer lowerer, TypedSpec query) {
        return of(lowerer, query, java.util.Set.of());
    }

    /** {@code query} as a plan, where its statement reads each of {@code shared} more than once: such a relation is
     *  planned once, and read by the name the statement's head gives it. */
    static @com.legend.base.Nullable Plan of(Lowerer lowerer, TypedSpec query, java.util.Set<TypedSpec> shared) {
        Shares shares = shared.isEmpty() ? null : new Shares(shared);
        TypedSpec root = query;
        while (root instanceof TypedFrom from) {
            root = from.source();
        }
        if (root instanceof TypedSerializeGraph graph) {
            return objects(lowerer, graph, shares);
        }
        return Lowerer.valued(root) ? value(lowerer, root, shares) : of(lowerer, query, null, null, shares, null);
    }

    /**
     * The plan of a statement that answers one {@code value}: it has no rows of its own, and holds the plan of each
     * table query inside the value. The value itself is not the plan's yet.
     */
    private static @com.legend.base.Nullable Plan value(Lowerer lowerer, TypedSpec value,
            @com.legend.base.Nullable Shares shares) {
        Draft draft = new Draft(lowerer, List.of(), null, false, shares);
        if (!new Reads(draft, List.of(), List.of()).of(value)) {
            return null;
        }
        return new Plan(draft, new Listing(new int[0], 0, new BitSet(), value.info(), null, false));
    }

    /**
     * The plan of a statement that answers the objects {@code graph} writes: it has no rows of its own, and holds the
     * plan of the rows of each graph that writes them. The rows of an object inside another are a plan that the plan
     * of the rows outside it holds, as a table query inside a value is; the objects themselves are values, and are
     * not the plan's yet.
     */
    private static @com.legend.base.Nullable Plan objects(Lowerer lowerer, TypedSerializeGraph graph,
            @com.legend.base.Nullable Shares shares) {
        List<TypedSerializeGraph> writers = graph.writers();
        ArrayList<TypedSpec> queries = new ArrayList<>(writers.size());
        ArrayList<Plan> rows = new ArrayList<>(writers.size());
        for (TypedSerializeGraph writer : writers) {
            Plan plan = of(lowerer, writer.source(), null, writer, shares, null);
            if (plan == null) {
                return null;
            }
            // held by the graph that writes them: two may write objects of the same rows
            queries.add(writer);
            rows.add(plan);
        }
        return new Plan(queries, rows, graph.info());
    }

    /** {@code query} as a plan where it stands inside a value that {@code outer} reads: its values may read the rows
     *  that value reads, and a mapping's own condition ties its rows to them. A relation of {@code shares} it reaches
     *  is read by its name, but {@code itself}: the one of them this plan is of. */
    private static @com.legend.base.Nullable Plan of(Lowerer lowerer, TypedSpec query,
            @com.legend.base.Nullable Reads outer, @com.legend.base.Nullable TypedSerializeGraph written,
            @com.legend.base.Nullable Shares shares, @com.legend.base.Nullable TypedSpec itself) {
        TypedSpec root = query;
        // a relation the statement reads more than once may be the from() itself: it is read by its name as any other
        while (root instanceof TypedFrom from && (shares == null || root == itself || !shares.names(lowerer, root))) {
            root = from.source();
        }
        Type.RelationType asked = Type.schemaView(root.info().type());
        if (asked == null || nests(asked)) {
            return null;
        }
        // the query's steps, from its last down to the rows they begin at
        ArrayList<TypedSpec> over = new ArrayList<>();
        TypedSpec source = root;
        while (!(source instanceof TypedTableReference || source instanceof TypedSourceUrl
                || source instanceof TypedConcatenate || source instanceof TypedTds
                || source instanceof TypedHeldTable || source instanceof TypedDeployedRead
                || (shares != null && source != itself && shares.names(lowerer, source)))) {
            // a from() says where its rows are read and nothing of them, and a view is the query it names: neither
            // is a step
            if (source instanceof TypedFrom from) {
                source = from.source();
                continue;
            }
            if (source instanceof TypedViewRelation view) {
                source = view.body();
                continue;
            }
            TypedSpec under = switch (source) {
                case TypedLimit limit -> limit.source();
                case TypedDrop drop -> drop.source();
                case TypedSlice slice -> slice.source();
                case TypedSort sort -> sort.source();
                case TypedSortBy by -> by.source();
                case TypedDistinct distinct -> distinct.source();
                case TypedProject p -> p.source();
                case TypedExtend e -> e.source();
                case TypedExtendWindow w -> w.source();
                case TypedExtendAgg a -> a.source();
                case TypedSelect sel when Fold.restrictOverWholeRowDistinct(sel) == null -> sel.source();
                case TypedRename r -> r.source();
                case TypedFilter f when f.stamp() != TypedFilter.Stamp.CORRELATION || outer != null -> f.source();
                case TypedJoin j -> j.left();
                case TypedNativeCall nc when spread(nc) != null -> nc.args().get(0);
                case TypedGroupBy g -> g.source();
                case TypedAggregate a -> a.source();
                default -> null;
            };
            if (under == null) {
                return null;
            }
            over.add(source);
            source = under;
        }
        Draft draft = new Draft(lowerer, List.of(), outer, false, shares);
        int next = over.size() - 1;
        Row row;
        Held held = Held.NOTHING;
        // a step that lists no columns gives the rows it was given: what a column carries is as its list said
        ExprType type = source.info();
        if (shares != null && source != itself && shares.names(lowerer, source)) {
            row = draft.shared(source, draft.steps);
            // a name gives the relation's own rows, which a function it is handed to may declare otherwise
            Plan named = shares.of(lowerer, source);
            type = named == null ? type : named.type;
        } else if (source instanceof TypedConcatenate together) {
            // each different row of rows put together, whole, is how those rows are put together and no step after;
            // with a from() between the two it is a step of its own
            TypedDistinct once = next >= 0 && over.get(next) instanceof TypedDistinct d && d.source() == together
                    && Lowerer.wholeRow(d) ? d : null;
            row = draft.combine(together, once, draft.steps);
            if (once != null) {
                // the select of such rows lists each of their columns, where that of a table gives its star
                held = Held.LISTED;
                next--;
            }
        } else if (source instanceof TypedSourceUrl document) {
            row = draft.document(document, draft.steps);
        } else if (source instanceof TypedTds literal) {
            row = draft.written(literal, draft.steps);
        } else if (source instanceof TypedHeldTable kept) {
            row = draft.kept(kept, draft.steps);
        } else if (source instanceof TypedDeployedRead deployed) {
            row = draft.deployed(deployed, draft.steps);
        } else {
            row = draft.read((TypedTableReference) source, draft.steps);
        }
        // rows in the order of a value worked out of each are cut, kept by a condition, put in the order of another
        // such value, joined to the rows a path of theirs leads to and their columns listed: nothing else is said of
        // them in a plan yet
        boolean keyed = false;
        // of rows with a window column, groups, each different row once and a worked-out order are not a plan's yet
        boolean windowed = false;
        // the columns of the order said again over the rows the select begins at; none where it begins at no such rows
        int[] carried = new int[0];
        for (; next >= 0 && row != null; next--) {
            TypedSpec node = over.get(next);
            boolean cut = node instanceof TypedLimit || node instanceof TypedDrop || node instanceof TypedSlice;
            if (windowed && !cut && !(node instanceof TypedSort || node instanceof TypedSelect
                    || node instanceof TypedFilter || node instanceof TypedExtend || node instanceof TypedProject
                    || node instanceof TypedExtendWindow || node instanceof TypedExtendAgg
                    || node instanceof TypedJoin || node instanceof TypedRename || node instanceof TypedNativeCall)) {
                return null;
            }
            // a join of such rows is one to the rows a path of theirs leads to: of their columns listed, not yet
            boolean ofKeyed = cut || node instanceof TypedProject || node instanceof TypedFilter
                    || node instanceof TypedSortBy || (node instanceof TypedJoin && !held.listed);
            // groups are put in an order and cut, and nothing else is said of them, in a plan yet; nor is one total
            // of rows in an order, which each of its totals reads them in
            // new names are given in the rows' select or over it: where the fold rules decide which by the select
            // they wrote, the rename is theirs
            int renamed = node instanceof TypedRename r ? draft.renames(held, row, r) : 0;
            // each different row by named columns, of rows in an order, is of their select where the order's keys are
            // among the columns and of those rows as a table of their own where one is not
            int once = node instanceof TypedDistinct d && !d.columns().isEmpty() && !held.order.isEmpty()
                    ? draft.once(row, d) : 1;
            if (renamed < 0 || once < 0) {
                return null;
            }
            // a list of columns over groups is over a table of their own where it reads a total of theirs, which is
            // written once, in the groups' select, and where the groups are cut or one row of totals. One that reads
            // only their keys is in the groups' select by how each key is written, which a plan does not know
            // a column of groups that reads no row is listed after their keys and totals, whatever those are; of
            // what may follow it, a plan says a choice of columns yet
            if (draft.constants() && !(node instanceof TypedSelect)) {
                return null;
            }
            boolean constant = held.grouped && !held.kept && !held.skipped && node instanceof TypedExtend more
                    && draft.ofGroups() && Draft.readNoRow(more.columns());
            boolean theirOwn = held.grouped && (held.kept || held.skipped || draft.totalsAlone());
            boolean ofGroups = held.grouped && (node instanceof TypedProject columns
                    ? theirOwn || draft.readsATotal(columns.columns())
                    : node instanceof TypedExtend more && !held.kept && !held.skipped
                            && draft.readsATotal(more.columns()));
            // a column worked out over groups cut is over a table of their own as over any rows cut. A condition on
            // groups is in their select; on groups cut, or one row of totals, it is over a table of their own
            boolean ofCut = held.grouped && node instanceof TypedExtend && (held.kept || held.skipped);
            boolean among = held.grouped && node instanceof TypedFilter;
            // a choice of the groups' columns narrows their select; of one row of totals it is over a table of
            // their own
            boolean chosen = held.grouped && node instanceof TypedSelect;
            if ((keyed && !ofKeyed)
                    || (held.grouped && !cut && !ofGroups && !ofCut && !among && !chosen && !constant
                            && !(node instanceof TypedSort || node instanceof TypedJoin
                            || node instanceof TypedExtendWindow || node instanceof TypedExtendAgg
                            || node instanceof TypedRename || node instanceof TypedNativeCall))
                    || (node instanceof TypedAggregate && !held.order.isEmpty() && !held.kept && !held.skipped)) {
                return null;
            }
            // one row of totals takes a window column in its own select where the column reads none of the totals:
            // which it reads is known once they are written
            if (held.grouped && !cut && (node instanceof TypedExtendWindow || node instanceof TypedExtendAgg)
                    && draft.totalsAlone()) {
                return null;
            }
            boolean holds = ofGroups || ((among || chosen) && draft.totalsAlone()) ? false
                    : node instanceof TypedRename ? renamed > 0
                    : node instanceof TypedNativeCall ? !held.listed && draft.spreads()
                    // each different row of a table shows every column of it: in the order of one, it is one select
                    : node instanceof TypedSortBy by && held.distinct ? held.once() && draft.shows(row, by)
                    // rows in the order of a value are a join's left side as a table of their own
                    : node instanceof TypedJoin && draft.keyed() ? false : once > 0 && held.holds(node);
            if (holds && node instanceof TypedJoin j) {
                if (j.prefix().isEmpty()) {
                    // a join under no prefix is of rows as their tables have them: listed, or joined under a prefix,
                    // they are a table of their own first
                    holds = !held.listed && !draft.joined(draft.steps, false);
                } else if (held.listed) {
                    // rows listed are a table of their own under a join under a prefix where their select says more
                    // of them than the list. A list alone carries on into the join's select, or is a table of its
                    // own, by how each of its columns is written, which a plan does not know: not the plan's yet
                    if (draft.listsAlone()) {
                        return null;
                    }
                    holds = false;
                }
            }
            // groups in the order of a total of theirs are sorted from outside, where the total is a column
            boolean byATotal = holds && held.grouped && node instanceof TypedSort sort && draft.byATotal(sort);
            // whether an order by a column worked out is written again outside its rows is its writer's to say
            if (!holds && draft.ordersByAWorkedOut()) {
                return null;
            }
            // a column worked out over rows cut, or made different, is over a table of their own, the order they had
            // said again there. Rows cut take it in their own select where that order cannot be said again whole, or
            // two of their names differ by case alone: which, the fold rules find of the select they wrote
            boolean worked = !holds && !ofGroups && node instanceof TypedExtend;
            if (worked && !(draft.showsOrder(row) && shows(row, held.order, carried)
                    && (held.distinct || apart(((TypedExtend) node).source().info())))) {
                return null;
            }
            // each different row by named columns, of rows whose order is said again over them, is the fold rules'
            if (carried.length > 0 && node instanceof TypedDistinct named && !named.columns().isEmpty()) {
                return null;
            }
            if (!holds || byATotal) {
                // Rows cut are put in the order of a value over them as a table of their own, the order they had
                // said again there, and so is a column worked out over rows their select does not take it in; each
                // different row, in the order of a value it may not show, is the fold rules'. Of rows in the order
                // of such a value, a list of columns, a condition and a join are over a table of their own, in no
                // order but the one inside it
                boolean starts = node instanceof TypedSortBy ? held.kept || held.skipped
                        : !keyed || node instanceof TypedProject || node instanceof TypedFilter
                                || node instanceof TypedJoin;
                List<TypedSort.TypedSortKey> said = worked ? held.order : List.of();
                Plan made = starts ? draft.finished(row, type) : null;
                if (made == null) {
                    return null;
                }
                // a sort is stable: the order the rows had decides among the rows its own keys leave equal. Groups put
                // in the order of a total from outside hand no key on, as the fold rules hand on none of theirs
                draft = new Draft(lowerer, node instanceof TypedSort && !draft.ordersByATotal ? held.order : List.of(),
                        outer, byATotal || (worked && draft.ordersByATotal), shares);
                held = said.isEmpty() ? Held.NOTHING : new Held(false, false, false, false, false, false, false, said);
                windowed = false;
                row = draft.rows(made, draft.steps, node instanceof TypedSortBy || worked);
                carried = new int[said.size()];
                for (int i = 0; i < carried.length; i++) {
                    carried[i] = row.find(said.get(i).column());
                }
            }
            // a step that adds columns to its rows says what those rows carry too: where a function it was written
            // in declares them otherwise than they are, the plan has no type for its rows
            int adds = node instanceof TypedJoin j ? width(j.right().info())
                    : node instanceof TypedExtend e ? e.columns().size()
                    : node instanceof TypedExtendWindow w ? w.columns().size() + w.aggs().size()
                    : node instanceof TypedExtendAgg a ? a.aggs().size()
                    : node instanceof TypedNativeCall nc ? width(java.util.Objects.requireNonNull(spread(nc)).info())
                    : -1;
            if (adds >= 0 && !addsTo(type, node.info(), adds)) {
                return null;
            }
            row = draft.step(node, row, held);
            // a list or a column that reads a total the fold rules write first in the groups' select, as far as the
            // total, and a table query written there takes names the plan's takes none of: it is theirs
            if (row != null && ofGroups && (!theirOwn || node instanceof TypedExtend) && draft.asks()) {
                return null;
            }
            if (row != null && constant && !draft.constant((TypedExtend) node)) {
                return null;
            }
            if (row != null) {
                held = held.after(node, draft.steps.get(draft.steps.size() - 1));
                type = lists(node) ? node.info() : type;
                keyed |= node instanceof TypedSortBy;
                windowed |= node instanceof TypedExtendWindow || node instanceof TypedExtendAgg;
            }
        }
        if (row == null || (written != null && !draft.objects(written, row, new ArrayList<>(2), new ArrayList<>(2)))) {
            return null;
        }
        return draft.finished(row, type);
    }


    /** The list whose values {@code call} puts beside each row, where it is a lateral of one; null where not. */
    static @com.legend.base.Nullable TypedCollectionRelation spread(TypedNativeCall call) {
        return com.legend.builtin.NativeFn.LowererForm.of(call.callee().id()).orElse(null)
                == com.legend.builtin.NativeFn.LowererForm.LATERAL && call.args().size() == 2
                && call.args().get(1) instanceof TypedLambda each && each.parameters().size() == 1
                && LambdaBinding.last(each) instanceof TypedCollectionRelation values ? values : null;
    }

    /** Whether {@code row} still has each column of {@code carried}, the columns of an order said again over the
     *  rows its select began at, under the name its key of {@code order} asks it by. */
    private static boolean shows(Row row, List<TypedSort.TypedSortKey> order, int[] carried) {
        if (carried.length == 0) {
            return true;
        }
        if (order.size() != carried.length) {
            return false;
        }
        for (int i = 0; i < carried.length; i++) {
            if (row.find(order.get(i).column()) != carried[i]) {
                return false;
            }
        }
        return true;
    }

    /** Whether no two columns of rows of {@code rows} have names that differ by case alone. */
    private static boolean apart(ExprType rows) {
        Type.RelationType columns = Type.schemaView(rows.type());
        if (columns == null) {
            return false;
        }
        java.util.Set<String> seen = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Type.Column column : columns.columns()) {
            if (!seen.add(column.name())) {
                return false;
            }
        }
        return true;
    }

    /** Whether {@code node} is a step that lists its rows' columns. */
    private static boolean lists(TypedSpec node) {
        return switch (node) {
            case TypedProject p -> true;
            case TypedExtend e -> true;
            case TypedExtendWindow w -> true;
            case TypedExtendAgg a -> true;
            case TypedSelect sel -> true;
            case TypedRename r -> true;
            case TypedJoin j -> true;
            case TypedNativeCall nc -> true;
            case TypedGroupBy g -> true;
            case TypedAggregate a -> true;
            case TypedDistinct d -> !d.columns().isEmpty();
            default -> false;
        };
    }

    private static int width(ExprType rows) {
        Type.RelationType schema = Type.schemaView(rows.type());
        return schema == null ? -1 : schema.columns().size();
    }

    /** Whether rows of {@code made} are the rows of {@code type}, column for column, and then {@code adds} more. */
    private static boolean addsTo(ExprType type, ExprType made, int adds) {
        Type.RelationType had = Type.schemaView(type.type());
        Type.RelationType has = Type.schemaView(made.type());
        if (had == null || has == null || has.columns().size() != had.columns().size() + adds) {
            return false;
        }
        for (int i = had.columns().size() - 1; i >= 0; i--) {
            Type.Column was = had.columns().get(i);
            Type.Column is = has.columns().get(i);
            if (was != is && !was.equals(is)) {
                return false;
            }
        }
        return true;
    }

    /**
     * What one select holds of the steps so far, which says whether it holds the next. A select says its parts in one
     * order: the tables, the conditions, the columns, each different row once, the order, the cut. A step after a part
     * that works on the rows the step would change is not of that select.
     *
     * @param joined    a table is joined
     * @param heldSince a condition is on joined rows
     * @param listed    the columns are listed
     * @param distinct  each different row is given once
     * @param kept      only so many rows are kept
     * @param skipped   rows are skipped
     * @param grouped   the rows are groups
     * @param order     the order the rows are in, its first key first; empty where they are in none
     */
    record Held(boolean joined, boolean heldSince, boolean listed, boolean distinct, boolean kept, boolean skipped,
            boolean grouped, List<TypedSort.TypedSortKey> order) {
        static final Held NOTHING = new Held(false, false, false, false, false, false, false, List.of());
        /** What a select holds that begins at rows whose columns it lists. */
        static final Held LISTED = new Held(false, false, true, false, false, false, false, List.of());

        /** Whether the select is of each different row of one table, neither cut nor in the order of a column. */
        boolean once() {
            return distinct && !joined && !kept && !skipped && !grouped && order.isEmpty();
        }

        boolean holds(TypedSpec node) {
            boolean cut = kept || skipped;
            return switch (node) {
                // a condition on rows cut, or made different, is not one on the rows they came of
                case TypedFilter f -> !cut && !distinct;
                // a join's left side is a table, or tables joined: nothing else is said of its rows before it
                case TypedJoin j -> !cut && !distinct && !grouped && order.isEmpty() && !heldSince;
                // a list's values stand beside rows as their source gives them
                case TypedNativeCall nc -> false;
                // rows in an order, or cut, are sorted anew from outside
                case TypedSort sort -> !cut && order.isEmpty();
                // by a value worked out, of rows as their table has them: a column a list made may not be read in place
                case TypedSortBy by -> !cut && !distinct && !listed && order.isEmpty();
                // the smaller of two cuts is kept only where each is its own; rows skipped may still be cut
                case TypedLimit limit -> !kept;
                case TypedDrop drop -> !cut;
                case TypedSlice slice -> !cut;
                // each different row once, of rows in an order or cut, is of those rows as they stand
                case TypedDistinct d when d.columns().isEmpty() -> !cut && order.isEmpty();
                // groups are of rows as they stand: of rows in an order, cut or made different, from outside
                case TypedGroupBy g -> !cut && !distinct && order.isEmpty();
                case TypedAggregate a -> !cut && !distinct && order.isEmpty();
                // a window column reads the rows its select has: of rows cut, made different or grouped, from outside
                case TypedExtendWindow w -> !cut && !distinct && !grouped;
                case TypedExtendAgg a -> !cut && !distinct && !grouped;
                // a list of columns over rows made different, or cut, would change which rows those are
                default -> !cut && !distinct;
            };
        }

        /** What the select holds once {@code node} is its step too, {@code last} being the step it became. */
        Held after(TypedSpec node, Step last) {
            return switch (node) {
                case TypedFilter f -> new Held(joined, joined, listed, distinct, kept, skipped, grouped, order);
                case TypedJoin j -> new Held(true, heldSince, listed, distinct, kept, skipped, grouped, order);
                case TypedNativeCall nc -> new Held(true, heldSince, listed, distinct, kept, skipped, grouped, order);
                case TypedSort sort -> new Held(joined, heldSince, listed, distinct, kept, skipped, grouped,
                        ((Order) last).keys);
                case TypedSortBy by -> this;
                case TypedDistinct d -> new Held(joined, heldSince, listed || !d.columns().isEmpty(), true, kept,
                        skipped, grouped, order);
                case TypedSelect sel -> new Held(joined, heldSince, true, distinct, kept, skipped, grouped, order);
                // the order keeps the names its keys were asked by, as the fold rules' does
                case TypedRename r -> new Held(joined, heldSince, true, distinct, kept, skipped, grouped, order);
                // a list among the columns joins its values to the rows
                case TypedProject p -> new Held(joined || ((Compute) last).list >= 0, heldSince, true, distinct, kept,
                        skipped, grouped, order);
                case TypedExtend e -> new Held(joined, heldSince, true, distinct, kept, skipped, grouped, order);
                case TypedExtendWindow w -> new Held(joined, heldSince, true, distinct, kept, skipped, grouped, order);
                case TypedExtendAgg a -> new Held(joined, heldSince, true, distinct, kept, skipped, grouped, order);
                case TypedGroupBy g -> new Held(joined, heldSince, true, distinct, kept, skipped, true, order);
                case TypedAggregate a -> new Held(joined, heldSince, true, distinct, kept, skipped, true, order);
                // a limit, a drop or a slice: the cut says what it keeps and what it skips
                default -> new Held(joined, heldSince, listed, distinct, ((Cut) last).keep >= 0,
                        ((Cut) last).skip >= 0, grouped, order);
            };
        }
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

    private static final String[] NO_NAMES = new String[0];
    private static final int[] NO_NUMBERS = new int[0];

    /** A plan while it is made: its steps so far, and the columns numbered so far. */
    private static final class Draft {
        private final Lowerer lowerer;
        final ArrayList<Step> steps = new ArrayList<>();
        // no room is made for columns until one is numbered: a statement that is one value numbers none
        String[] names = NO_NAMES;
        int[] from = NO_NUMBERS;
        int[] slots = NO_NUMBERS;
        int columns;
        int reads;
        /** The made columns that are another column under a new name: a value that is one read of its row. */
        final BitSet renames = new BitSet();
        /** The made columns that are a window's: worked out of a row and the rows around it. */
        final BitSet windows = new BitSet();
        /** The order the rows under this plan's were in, which a sort of them keeps among equal rows. */
        private final List<TypedSort.TypedSortKey> had;
        /** Whether the order this plan's rows are in is one of groups by a total of theirs, given from outside them:
         *  the plan puts them in it, or begins at rows that were and says it again. Such an order hands no key
         *  on. */
        private final boolean ordersByATotal;
        /** What the value this plan stands inside reads; null for a query that stands in none. */
        private final @com.legend.base.Nullable Reads outer;
        /** The relations the statement reads more than once; null where it reads none so. */
        private final @com.legend.base.Nullable Shares shares;
        @com.legend.base.Nullable ArrayList<TypedSpec> queries;
        @com.legend.base.Nullable ArrayList<Plan> inside;
        @com.legend.base.Nullable ArrayList<TypedSpec> values;
        @com.legend.base.Nullable ArrayList<TypedSpec> said;

        Draft(Lowerer lowerer, List<TypedSort.TypedSortKey> had, @com.legend.base.Nullable Reads outer,
                boolean ordersByATotal, @com.legend.base.Nullable Shares shares) {
            this.lowerer = lowerer;
            this.had = had;
            this.outer = outer;
            this.ordersByATotal = ordersByATotal;
            this.shares = shares;
        }

        /** Whether this plan holds a plan of {@code query} already: of the node itself, for two relations written
         *  alike are two. */
        private boolean held(TypedSpec query) {
            if (queries != null) {
                for (TypedSpec one : queries) {
                    if (one == query) {
                        return true;
                    }
                }
            }
            return false;
        }

        /** Whether a value of this plan's holds a table query, or is written as one. */
        boolean asks() {
            return queries != null || values != null;
        }

        /** {@code query}, a table query inside one of this plan's values, has {@code plan}. */
        void holds(TypedSpec query, Plan plan) {
            if (queries == null || inside == null) {
                queries = new ArrayList<>(2);
                inside = new ArrayList<>(2);
            }
            queries.add(query);
            inside.add(plan);
        }

        /** {@code value}, which the value code writes as a table query of its own making, is {@code query}. */
        void says(TypedSpec value, TypedSpec query) {
            if (values == null || said == null) {
                values = new ArrayList<>(2);
                said = new ArrayList<>(2);
            }
            values.add(value);
            said.add(query);
        }

        /**
         * Whether everything an object of {@code graph}, written of {@code row}, reads rows for is the plan's: each
         * of its fields a value the plan can read, and the rows of each object it holds a plan, which reads the row.
         * An object written of the same row stands in no rows of its own, and what it holds is found the same way;
         * {@code through} and {@code rows} are the names the row is read by so far.
         */
        boolean objects(TypedSerializeGraph graph, Row row, ArrayList<String> through, ArrayList<Row> rows) {
            through.add(graph.rowVar());
            rows.add(row);
            Reads fields = new Reads(this, through, rows, row);
            for (TypedFuncCol leaf : graph.leaves()) {
                if (!field(leaf, fields)) {
                    return false;
                }
            }
            for (TypedSerializeGraph.Child child : graph.nested()) {
                if (!object(child, row, through, rows)) {
                    return false;
                }
            }
            for (TypedSerializeGraph.SubTypePatch patch : graph.subTypePatches()) {
                for (TypedFuncCol leaf : patch.leaves()) {
                    if (!field(leaf, fields)) {
                        return false;
                    }
                }
                if (!field(patch.member(), fields)) {
                    return false;
                }
                for (TypedSerializeGraph.Child child : patch.children()) {
                    if (!object(child, row, through, rows)) {
                        return false;
                    }
                }
            }
            TypedSerializeGraph.ObjectReference reference = graph.objectReference();
            if (reference != null) {
                for (TypedFuncCol key : reference.primaryKey()) {
                    if (!field(key, fields)) {
                        return false;
                    }
                }
            }
            List<TypedSerializeGraph.CheckedConstraint> checks = graph.checkedConstraints();
            if (checks != null) {
                for (TypedSerializeGraph.CheckedConstraint check : checks) {
                    TypedFuncCol message = check.message();
                    if (!field(check.predicate(), fields) || (message != null && !field(message, fields))) {
                        return false;
                    }
                }
            }
            return true;
        }

        /** Whether {@code field}, a value the object code writes of a row, is one {@code fields} can read: a table
         *  query inside it is a plan of its own, as inside any value. */
        private static boolean field(TypedFuncCol field, Reads fields) {
            return one(field.fn(), fields);
        }

        /** Whether {@code fn} is one value, and one {@code reads} can read. */
        private static boolean one(TypedLambda fn, Reads reads) {
            return fn.body().size() == 1 && reads.of(LambdaBinding.last(fn));
        }

        /**
         * Groups of {@code row} by {@code keys} with {@code totals}, rows of {@code type}, as a step over it: the row
         * the groups have, or null where a key or a total is no value the plan can read. The rules that write a total
         * read its rows by whatever name it wrote, so every name here reads {@code row}; a total that reads its group
         * as a list is another select's, not the plan's yet.
         */
        private @com.legend.base.Nullable Row group(List<TypedGroupBy.GroupKey> keys, List<TypedAggCol> totals,
                ExprType type, Row row, ExprType under) {
            ArrayList<String> through = new ArrayList<>(4);
            for (TypedGroupBy.GroupKey k : keys) {
                if (k.fn().isPresent()) {
                    through.addAll(k.fn().get().parameters());
                }
            }
            for (TypedAggCol a : totals) {
                through.addAll(a.map().parameters());
                for (TypedAggCol.AggOrder o : a.order()) {
                    through.addAll(o.key().parameters());
                }
            }
            List<Row> rows = java.util.Collections.nCopies(through.size(), row);
            Reads reads = new Reads(this, through, rows, row);
            reads.copying = true;
            // what works a total out of a group's values is read apart: there a total is its own to write
            Reads reduces = new Reads(this, through, rows, row, true);
            for (TypedGroupBy.GroupKey k : keys) {
                if (k.fn().isPresent() ? !one(k.fn().get(), reads) : !reads.named(k.column(), row)) {
                    return null;
                }
            }
            for (TypedAggCol a : totals) {
                if (GroupLists.listed(a) || a.map().body().size() != 1 || !reduces.total(a.reduce())) {
                    return null;
                }
                // a total of the rows themselves reads no column of them
                TypedSpec each = Lowerer.aggSelectorBody(a);
                if (!(each instanceof TypedVariable whole && a.map().parameters().contains(whole.name()))
                        && !reads.of(LambdaBinding.last(a.map()))) {
                    return null;
                }
                for (TypedAggCol.AggOrder o : a.order()) {
                    if (!one(o.key(), reads)) {
                        return null;
                    }
                }
            }
            Listing listing = null;
            if (reads.copies) {
                listing = copied(row, under);
                if (listing == null) {
                    return null;
                }
            }
            reads.take(reduces);
            Listed out = new Listed(false);
            int[] makes = new int[keys.size() + totals.size()];
            int at = 0;
            for (TypedGroupBy.GroupKey k : keys) {
                makes[at] = column(k.column(), -1, -1);
                // a key that is a column of the rows is that column still, which an order of the groups may read:
                // one worked out in the rows' select is no column of theirs
                String of = k.fn().isEmpty() ? k.column()
                        : oneRead(LambdaBinding.last(k.fn().get())) instanceof TypedPropertyAccess read
                                && read.source() instanceof TypedVariable v
                                && k.fn().get().parameters().contains(v.name()) ? read.property() : null;
                int read = of == null ? -1 : row.find(of);
                if (read >= 0 && (from[read] >= 0 || renames.get(read))) {
                    renames.set(makes[at]);
                }
                out.columns.put(k.column(), makes[at++]);
            }
            for (TypedAggCol a : totals) {
                makes[at] = column(a.name(), -1, -1);
                out.columns.put(a.name(), makes[at++]);
            }
            steps.add(new Group(keys, totals, type, row, List.copyOf(through), Arrays.copyOf(reads.ids, reads.count),
                    makes, listing));
            return out;
        }

        private boolean object(TypedSerializeGraph.Child child, Row row, ArrayList<String> through,
                ArrayList<Row> rows) {
            TypedSerializeGraph node = child.node();
            if (node.inlineChild() || child.place() == TypedGraphTree.Place.SOURCE) {
                return objects(node, row, through, rows);
            }
            if (node.writers().size() != 1) {
                return false;
            }
            Reads reads = new Reads(this, List.copyOf(through), List.copyOf(rows));
            Plan plan = Plan.of(lowerer, node.source(), reads, node, shares, null);
            if (plan == null) {
                return false;
            }
            holds(node, plan);
            return true;
        }

        /** {@code node} as the next step over {@code row}, in a select that holds {@code held} so far: the row it
         *  gives, or null where the plan has no such step. */
        @com.legend.base.Nullable Row step(TypedSpec node, Row row, Held held) {
            switch (node) {
                case TypedFilter f -> {
                    Filter condition = held.grouped ? among(f, row) : held(f, row, true);
                    if (condition == null) {
                        return null;
                    }
                    steps.add(condition);
                    return row;
                }
                case TypedJoin j -> {
                    // a join over listed columns carries the list on, which is not the plan's yet
                    return held.listed ? null : join(j, row, steps);
                }
                case TypedNativeCall nc -> {
                    TypedCollectionRelation values = java.util.Objects.requireNonNull(spread(nc));
                    TypedLambda each = (TypedLambda) nc.args().get(1);
                    Type.RelationType declared = Type.schemaView(values.info().type());
                    Value list = value(each, values.value(), List.of(row));
                    if (list == null || declared == null || nests(declared)) {
                        return null;
                    }
                    Spread spread = new Spread(list, values, reads++);
                    steps.add(spread);
                    return new Joined(row, new TableRow(this, spread.number, declared.columns()), "");
                }
                case TypedSort sort -> {
                    Order sorted = order(sort.keys(), row, sort.source().info());
                    if (sorted == null) {
                        return null;
                    }
                    steps.add(sorted);
                    return row;
                }
                case TypedSortBy by -> {
                    Value key = by.key().parameters().size() != 1 ? null
                            : value(by.key(), LambdaBinding.last(by.key()), List.of(row));
                    if (key == null) {
                        return null;
                    }
                    steps.add(new OrderBy(key, by.ascending()));
                    return row;
                }
                case TypedLimit limit -> {
                    long keep = count(limit.count());
                    if (keep < 0) {
                        return null;
                    }
                    // rows skipped and then cut are one cut
                    if (steps.get(steps.size() - 1) instanceof Cut skip && skip.keep < 0) {
                        steps.set(steps.size() - 1, new Cut(skip.skip, keep));
                    } else {
                        steps.add(new Cut(-1, keep));
                    }
                    return row;
                }
                case TypedDrop drop -> {
                    long skip = count(drop.count());
                    if (skip < 0) {
                        return null;
                    }
                    steps.add(new Cut(skip, -1));
                    return row;
                }
                case TypedSlice slice -> {
                    long start = count(slice.start());
                    long stop = count(slice.stop());
                    if (start < 0 || stop < start) {
                        return null;
                    }
                    steps.add(new Cut(start == 0 ? -1 : start, stop - start));
                    return row;
                }
                case TypedDistinct d -> {
                    Row once = row;
                    if (!d.columns().isEmpty()) {
                        // a distinct that names its columns lists them, each one the rows under it have
                        once = narrowed(d.columns(), row);
                    }
                    if (once != null) {
                        steps.add(new Distinct());
                    }
                    return once;
                }
                case TypedProject p -> {
                    Listed out = new Listed(false);
                    return compute(p.columns(), row, out.columns, p.source().info(), p.info()) ? out : null;
                }
                case TypedExtend e -> {
                    Map<String, Integer> more = row instanceof Extended x ? x.more(e.columns()) : null;
                    Map<String, Integer> added = more == null ? new HashMap<>() : more;
                    if (!compute(e.columns(), row, added, e.source().info(), null)) {
                        return null;
                    }
                    return new Extended(more == null ? row : ((Extended) row).under, added, columns);
                }
                case TypedSelect sel -> {
                    Row chosen = narrowed(sel.columns(), row);
                    if (chosen != null && held.grouped) {
                        steps.add(new Choice(sel.columns(), sel.info()));
                    }
                    return chosen;
                }
                case TypedRename r -> {
                    return renamed(r, row);
                }
                case TypedGroupBy g -> {
                    return group(g.keys(), g.aggs(), g.info(), row, g.source().info());
                }
                case TypedAggregate a -> {
                    return group(List.of(), a.aggs(), a.info(), row, a.source().info());
                }
                case TypedExtendWindow w -> {
                    return w.extentBoundary() ? null : window(w, w.columns(), w.aggs(), row, w.source().info());
                }
                case TypedExtendAgg a -> {
                    return a.extentBoundary() ? null : window(a, List.of(), a.aggs(), row, a.source().info());
                }
                default -> throw new IllegalStateException("not a plan's step: " + node.getClass().getSimpleName());
            }
        }

        /**
         * The window columns {@code columns} and {@code totals} of {@code node} over {@code row}, rows of
         * {@code under}; null where they are not the plan's. Their values are written by the rule the fold rules
         * have for them, over the select that lists the row: none may hold a table query, which that rule would
         * write itself, nor a total that lists its values, which it works out one select up.
         */
        private @com.legend.base.Nullable Row window(TypedSpec node, List<TypedFuncCol> columns,
                List<TypedAggCol> totals, Row row, ExprType under) {
            ArrayList<String> bound = new ArrayList<>();
            if (node instanceof TypedExtendWindow w) {
                for (TypedSpec offset : w.window().children()) {
                    if (!ofItsRows(offset, bound)) {
                        return null;
                    }
                }
            }
            for (TypedFuncCol c : columns) {
                if (!ofItsRows(c.fn(), bound)) {
                    return null;
                }
            }
            for (TypedAggCol a : totals) {
                if (GroupLists.listed(a) || !ofItsRows(a.map(), bound) || !ofItsRows(a.reduce(), bound)) {
                    return null;
                }
                for (TypedAggCol.AggOrder o : a.order()) {
                    if (!ofItsRows(o.key(), bound)) {
                        return null;
                    }
                }
            }
            Listing listing = copied(row, under);
            if (listing == null) {
                return null;
            }
            List<String> names = new ArrayList<>(columns.size() + totals.size());
            for (TypedFuncCol c : columns) {
                names.add(c.name());
            }
            for (TypedAggCol a : totals) {
                names.add(a.name());
            }
            int[] makes = new int[names.size()];
            for (int i = 0; i < makes.length; i++) {
                makes[i] = column(names.get(i), -1, -1);
                windows.set(makes[i]);
            }
            Map<String, Integer> more = row instanceof Extended x ? x.named(names) : null;
            Map<String, Integer> added = more == null ? new HashMap<>() : more;
            for (int i = 0; i < makes.length; i++) {
                added.put(names.get(i), makes[i]);
            }
            steps.add(new Window(node, listing, makes));
            return new Extended(more == null ? row : ((Extended) row).under, added, this.columns);
        }

        /**
         * Whether {@code value} holds no table query and reads no row but those its own functions bind, which
         * {@code bound} holds as they are met: the rule that writes a window's values reads its rows by name alone,
         * and would read a row outside them as one of them. A value a let holds is no row, read whole.
         */
        private boolean ofItsRows(TypedSpec value, ArrayList<String> bound) {
            if (value instanceof TypedVariable v) {
                return bound.contains(v.name()) || lowerer.letBound(v.name());
            }
            if (value instanceof TypedPropertyAccess p && p.source() instanceof TypedVariable v) {
                return bound.contains(v.name());
            }
            if (value instanceof com.legend.compiler.spec.typed.TypedRelationOp
                    || value instanceof TypedTableReference || value instanceof TypedTds
                    || value instanceof TypedSourceUrl || value instanceof TypedConcatenate
                    || (value instanceof TypedNativeCall c && (RelationPredicates.applies(c)
                            || ValueCollectionOps.relationSpaceRewrite(c) != null))) {
                return false;
            }
            int had = bound.size();
            if (value instanceof TypedLambda made) {
                bound.addAll(made.parameters());
            }
            boolean own = true;
            for (TypedSpec child : value.children()) {
                if (!ofItsRows(child, bound)) {
                    own = false;
                    break;
                }
            }
            bound.subList(had, bound.size()).clear();
            return own;
        }

        /** The plan of the steps so far, giving {@code row} as rows of {@code type}; null where a column of those
         *  is itself a row, or is none the row has. */
        @com.legend.base.Nullable Plan finished(Row row, ExprType type) {
            Listing listing = listing(row, type);
            return listing == null ? null : new Plan(this, listing);
        }

        /** {@code row} as a select lists it, giving rows of {@code type}; null where a column of those is itself a
         *  row, or is none the row has. */
        @com.legend.base.Nullable Listing listing(Row row, ExprType type) {
            Type.RelationType asked = Type.schemaView(type.type());
            if (asked == null || nests(asked)) {
                return null;
            }
            Row passed = row;
            while (passed instanceof Extended x) {
                passed = x.under;
            }
            // the first table's whole row, where no step listed it, is given as it is: none of it is numbered for that
            int whole = whole(passed, asked);
            boolean every = passed instanceof Joined j && j.prefix.isEmpty() && whole == passed.width();
            int[] answer = new int[asked.columns().size()];
            Arrays.fill(answer, 0, whole, -1);
            BitSet picked = new BitSet(answer.length);
            for (int i = whole; i < answer.length; i++) {
                String name = asked.columns().get(i).name();
                answer[i] = row.find(name);
                if (answer[i] < 0) {
                    return null;
                }
                picked.set(i, row.picked(name));
            }
            return new Listing(answer, whole, picked, type, row instanceof Extended x ? x.under : row, every);
        }

        /** How many of the first columns of {@code asked} the tables of {@code row} give whole: the first table's,
         *  and with them those of each table joined to it under no prefix. */
        private static int whole(Row row, Type.RelationType asked) {
            if (row instanceof Joined j) {
                int left = whole(j.left, asked);
                return j.prefix.isEmpty() && left > 0 && left == j.left.width() && j.right instanceof TableRow t
                        && t.follows(asked, left) ? left + t.declared.size() : left;
            }
            return row instanceof TableRow t && t.leads(asked) ? t.declared.size() : 0;
        }

        /** Whether a table is joined in {@code steps} under a prefix, or ({@code plain}) under none: a list's
         *  values beside their row are joined to it under none. */
        static boolean joined(List<Step> steps, boolean plain) {
            for (Step step : steps) {
                if (step instanceof Join j ? j.prefix.isEmpty() == plain : plain && step instanceof Spread) {
                    return true;
                }
            }
            return false;
        }

        /** Whether the select so far says no more of its rows than which columns they have: they are a table's or
         *  those of rows joined, with no condition on them since the last join. */
        boolean listsAlone() {
            boolean kept = false;
            boolean joined = false;
            for (int i = 0; i < steps.size(); i++) {
                Step step = steps.get(i);
                if (step instanceof Filter) {
                    kept = true;
                } else if (step instanceof Join || step instanceof Spread) {
                    kept = false;
                    joined = true;
                } else if (step instanceof Compute listed && listed.list >= 0) {
                    // a list's values are joined to the rows in their select, under the conditions it has
                    joined = true;
                } else if (!(step instanceof Compute || step instanceof Window)
                        && (i > 0 || !(step instanceof Source))) {
                    return false;
                }
            }
            return !kept && (joined || steps.get(0) instanceof Read);
        }

        /** Whether the select in the making puts its rows in the order of a value. */
        boolean keyed() {
            for (Step step : steps) {
                if (step instanceof OrderBy) {
                    return true;
                }
            }
            return false;
        }

        /** Whether the select in the making, of each different row of a table, shows {@code by}'s key: the key is a
         *  column of that table which the rows of {@code row} have, and the select lists nothing it works out. */
        boolean shows(Row row, TypedSortBy by) {
            if (!(steps.get(0) instanceof Read)) {
                return false;
            }
            for (int i = 1; i < steps.size(); i++) {
                Step step = steps.get(i);
                if (!(step instanceof Filter || step instanceof Distinct || step instanceof OrderBy)) {
                    return false;
                }
            }
            return by.key().parameters().size() == 1
                    && oneRead(LambdaBinding.last(by.key())) instanceof TypedPropertyAccess read
                    && read.source() instanceof TypedVariable through
                    && by.key().parameters().get(0).equals(through.name()) && row.find(read.property()) >= 0;
        }

        /** The rows of {@code plan} as the table this plan's rows begin at. */
        Row rows(Plan plan, List<Step> into) {
            return rows(plan, into, false);
        }

        /** As {@link #rows(Plan, List)}; {@code ordered} is whether the order of those rows is said again over
         *  them. */
        Row rows(Plan plan, List<Step> into, boolean ordered) {
            Rows rows = new Rows(plan, reads++, ordered);
            into.add(rows);
            return new TableRow(this, rows.number, Type.requireRelationSchema(plan.type.type()).columns());
        }

        /** A new column's number: {@code name}, at {@code slot} of the row of read {@code read}, or made (-1, -1). */
        int column(String name, int read, int slot) {
            if (columns == names.length) {
                int room = Math.max(16, columns * 2);
                names = Arrays.copyOf(names, room);
                from = Arrays.copyOf(from, room);
                slots = Arrays.copyOf(slots, room);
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

        /** The read of {@code table}, which the session holds, added to {@code into}: its row, or null where a column
         *  of it is itself a row. */
        @com.legend.base.Nullable Row kept(TypedHeldTable table, List<Step> into) {
            Type.RelationType declared = Type.schemaView(table.info().type());
            if (declared == null || nests(declared)) {
                return null;
            }
            Kept read = new Kept(table, reads++);
            into.add(read);
            return new TableRow(this, read.number, declared.columns());
        }

        /** Whether {@code value} reads a name that is no let or parameter of the query: a row, or what a function
         *  inside it binds. */
        private boolean readsARow(TypedSpec value) {
            if (value instanceof TypedVariable name) {
                return !lowerer.letBound(name.name()) || (outer != null && outer.binds(name.name()));
            }
            for (TypedSpec child : value.children()) {
                if (readsARow(child)) {
                    return true;
                }
            }
            return false;
        }

        /** The read of what is deployed for an access point added to {@code into}: its row, or null where a column
         *  of it is itself a row, or a value it is asked with is no plan's. A value that reads a row is written
         *  against the rows around the read, which the fold rules keep; a table query in one is a plan of its own,
         *  as in any value. */
        @com.legend.base.Nullable Row deployed(TypedDeployedRead deployed, List<Step> into) {
            Type.RelationType declared = Type.schemaView(deployed.info().type());
            if (declared == null || nests(declared)) {
                return null;
            }
            Reads asked = new Reads(this, List.of(), List.of());
            for (TypedSpec value : deployed.values()) {
                if (readsARow(value) || !asked.of(value)) {
                    return null;
                }
            }
            Deployed read = new Deployed(deployed, reads++);
            into.add(read);
            return new TableRow(this, read.number, declared.columns());
        }

        /** The read of {@code document}'s rows added to {@code into}: their row, or null where a column of it is
         *  itself a row. */
        @com.legend.base.Nullable Row document(TypedSourceUrl document, List<Step> into) {
            Type.RelationType declared = Type.schemaView(document.info().type());
            if (declared == null || nests(declared)) {
                return null;
            }
            Document read = new Document(document, reads++);
            into.add(read);
            return new TableRow(this, read.number, declared.columns());
        }

        /** Whether {@code node} is a relation the statement reads more than once, and by a name. */
        boolean shared(TypedSpec node) {
            return shares != null && shares.names(lowerer, node);
        }

        /** {@code node}, a relation the statement reads more than once, read by its name and added to {@code into}:
         *  its row, or null where it has no plan, or its select may be one the fold rules write where it is read. */
        @com.legend.base.Nullable Row shared(TypedSpec node, List<Step> into) {
            Plan plan = java.util.Objects.requireNonNull(shares).of(lowerer, node);
            if (plan == null || !plan.named()) {
                return null;
            }
            if (!held(node)) {
                holds(node, plan);
            }
            Shared read = new Shared(node, reads++);
            into.add(read);
            return new TableRow(this, read.number, Type.requireRelationSchema(plan.type.type()).columns());
        }

        /** The rows {@code written} in the query added to {@code into}: their row, or null where none is written,
         *  whose select says so in a condition of its own. */
        @com.legend.base.Nullable Row written(TypedTds written, List<Step> into) {
            Type.RelationType declared = Type.schemaView(written.info().type());
            if (declared == null || nests(declared) || written.rows().isEmpty()) {
                return null;
            }
            Written read = new Written(written, reads++);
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
                Plan plan = Plan.of(lowerer, query, outer, null, shares, null);
                if (plan == null) {
                    return false;
                }
                out.add(plan);
            }
            return true;
        }

        /**
         * The steps of {@code node}'s rows added to {@code into}, and the row they give: a table's read, the
         * conditions on its rows, the tables joined to them under a prefix one after another, and the conditions on
         * those. Null
         * where the plan has no such step; a condition between two joins, which makes the first a table of its own,
         * is not the plan's yet.
         */
        @com.legend.base.Nullable Row chain(TypedSpec node, List<Step> into) {
            ArrayList<TypedSpec> over = new ArrayList<>();
            TypedSpec s = node;
            while (!(s instanceof TypedTableReference || s instanceof TypedConcatenate || s instanceof TypedTds
                    || shared(s))) {
                TypedSpec under = switch (s) {
                    case TypedFilter f when f.stamp() != TypedFilter.Stamp.CORRELATION -> f.source();
                    case TypedJoin j when j.prefix().isPresent() -> j.left();
                    default -> null;
                };
                if (under == null) {
                    // rows that other steps made, a join under no prefix among them, are a table of their own beside
                    // the rows they are joined to
                    Plan made = of(lowerer, node, outer, null, shares, null);
                    return made == null ? null : rows(made, into);
                }
                over.add(s);
                s = under;
            }
            Row row = shared(s) ? shared(s, into) : s instanceof TypedConcatenate together ? combine(together, null, into)
                    : s instanceof TypedTds written ? written(written, into) : read((TypedTableReference) s, into);
            boolean joined = false;
            boolean heldSince = false;
            for (int i = over.size() - 1; i >= 0 && row != null; i--) {
                if (over.get(i) instanceof TypedJoin j) {
                    row = heldSince ? null : join(j, row, into);
                    joined = true;
                } else {
                    Filter held = held((TypedFilter) over.get(i), row, false);
                    if (held == null) {
                        return null;
                    }
                    into.add(held);
                    heldSince = joined;
                }
            }
            return row;
        }

        /** Whether the select is of groups with nothing said of them since but conditions and choices. */
        boolean ofGroups() {
            return groups() != null;
        }

        /** Whether a column that reads no row is listed after the groups' keys and totals. */
        boolean constants() {
            for (Step step : steps) {
                if (step instanceof Constants) {
                    return true;
                }
            }
            return false;
        }

        /** Whether each of {@code columns} is one value, written with no variable and no function of its own. */
        static boolean readNoRow(List<TypedFuncCol> columns) {
            for (TypedFuncCol column : columns) {
                if (Fold.isManyScalarCol(column) || !fixed(LambdaBinding.last(column.fn()))) {
                    return false;
                }
            }
            return true;
        }

        private static boolean fixed(TypedSpec value) {
            if (value instanceof TypedVariable || value instanceof TypedLambda) {
                return false;
            }
            for (TypedSpec child : value.children()) {
                if (!fixed(child)) {
                    return false;
                }
            }
            return true;
        }

        /** The columns the last step worked out as columns of groups that read no row, which {@code more} gave:
         *  false where one reads a row after all, or a table query is asked. */
        boolean constant(TypedExtend more) {
            if (asks() || !(steps.get(steps.size() - 1) instanceof Compute made) || made.under != null
                    || made.list >= 0) {
                return false;
            }
            for (Value value : made.values) {
                if (value.reads.length > 0) {
                    return false;
                }
            }
            steps.set(steps.size() - 1, new Constants(more.columns(), made.makes, more.info()));
            return true;
        }

        /** Whether a column of {@code columns} reads, of its own row, a total of the groups the select ends with. */
        boolean readsATotal(List<TypedFuncCol> columns) {
            Group group = groups();
            if (group == null) {
                return false;
            }
            for (TypedFuncCol column : columns) {
                if (column.fn().parameters().size() == 1
                        && readsATotal(LambdaBinding.last(column.fn()), column.fn().parameters().get(0), group)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean readsATotal(TypedSpec value, String row, Group group) {
            if (value instanceof TypedPropertyAccess read && read.source() instanceof TypedVariable of
                    && of.name().equals(row)) {
                for (TypedAggCol total : group.totals) {
                    if (total.name().equals(read.property())) {
                        return true;
                    }
                }
                return false;
            }
            // a function inside the value that names its own row so reads that row
            if (value instanceof TypedLambda inside && inside.parameters().contains(row)) {
                return false;
            }
            for (TypedSpec child : value.children()) {
                if (readsATotal(child, row, group)) {
                    return true;
                }
            }
            return false;
        }

        /** Whether {@code row} has every key of the order its select is in under the name the key was asked by: the
         *  order can then be said again over the rows. An order by a value worked out of each row cannot. */
        boolean showsOrder(Row row) {
            for (Step step : steps) {
                if (step instanceof OrderBy) {
                    return false;
                }
                if (step instanceof Order order) {
                    for (int i = 0; i < order.reads.length; i++) {
                        if (row.find(order.keys.get(i).column()) != order.reads[i]) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        /** Whether the rows are one row of totals: groups under no key. */
        boolean totalsAlone() {
            for (Step step : steps) {
                if (step instanceof Group group && group.keys.isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        /** Whether the rows are in the order of a column worked out in their select. */
        boolean ordersByAWorkedOut() {
            for (Step step : steps) {
                if (step instanceof Order order && order.under != null) {
                    return true;
                }
            }
            return false;
        }

        /** Whether {@code sort} puts the groups of the step before it in the order of one of their totals. */
        boolean byATotal(TypedSort sort) {
            Group group = groups();
            if (group == null) {
                return false;
            }
            for (TypedSort.TypedSortKey key : sort.keys()) {
                for (TypedAggCol a : group.totals) {
                    if (a.name().equals(key.column())) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * Which select takes the names {@code r} gives {@code row}, the rows' own being as {@code held} says: 1 that
         * select, 0 one over it, -1 where the fold rules decide by the select they wrote. A select that lists no
         * columns takes the names. One that lists them takes the names where it is over a table of its own and every
         * column is one of that table's; rows cut, made different, grouped with a total or given a window column,
         * and one table's listed with no column read again, are named over their select.
         */
        int renames(Held held, Row row, TypedRename r) {
            if (held.kept || held.skipped || held.distinct) {
                return 0;
            }
            if (held.grouped) {
                return totals(row) ? 0 : -1;
            }
            if (held.joined) {
                return -1;
            }
            // a window column is written once, in the select that works it out: rows that carry one their last step
            // made are named over that select, and of any others with a window the fold rules say which select
            // theirs is
            boolean windowed = false;
            for (Step step : steps) {
                windowed |= step instanceof Window;
            }
            if (windowed) {
                if (steps.get(steps.size() - 1) instanceof Window last) {
                    for (int id : last.makes) {
                        if (row.find(names[id]) == id) {
                            return 0;
                        }
                    }
                }
                return -1;
            }
            Type.RelationType had = Type.schemaView(r.source().info().type());
            if (had == null) {
                return -1;
            }
            boolean plain = true;
            for (Type.Column c : had.columns()) {
                int id = row.find(c.name());
                if (id < 0) {
                    return -1;
                }
                plain &= from[id] >= 0 || renames.get(id);
            }
            if (!held.listed) {
                return 1;
            }
            if (!(steps.get(0) instanceof Rows || steps.get(0) instanceof Combine)) {
                return ordersByAWorkedOut() || copies() ? -1 : 0;
            }
            return plain ? 1 : -1;
        }

        /**
         * Which select gives each different row by {@code d}'s columns of {@code row}, rows in an order: 1 the rows'
         * own, where every key of the order is one of the columns; 0 one over it, where a key is none of them and
         * each is a table's own column; -1 where the fold rules decide by how a key or a column was written. A
         * select may not order each different row by a column it does not give.
         */
        int once(Row row, TypedDistinct d) {
            if (ordersByAWorkedOut()) {
                return -1;
            }
            BitSet kept = new BitSet();
            boolean made = false;
            for (String name : d.columns()) {
                int id = row.find(name);
                if (id < 0) {
                    return -1;
                }
                kept.set(id);
                made |= from[id] < 0;
            }
            boolean every = true;
            for (Step step : steps) {
                if (step instanceof Order order) {
                    for (int read : order.reads) {
                        if (!kept.get(read)) {
                            // a column the rows' select made may be written as another is: a key, or a column kept
                            if (made || from[read] < 0) {
                                return -1;
                            }
                            every = false;
                        }
                    }
                }
            }
            return every ? 1 : 0;
        }

        /** Whether the select so far is every column of its rows and no more: a source's rows, the rows joined to
         *  them under no prefix and the values of the lists they hold, with no condition since the last join. */
        boolean spreads() {
            boolean kept = false;
            for (int i = 1; i < steps.size(); i++) {
                Step step = steps.get(i);
                if (step instanceof Filter) {
                    kept = true;
                } else if (step instanceof Join j && j.prefix.isEmpty()) {
                    kept = false;
                } else if (!(step instanceof Spread)) {
                    return false;
                }
            }
            return !kept;
        }

        /** Whether a step reads a column worked out in the rows' select: its writer writes the value again there, or
         *  makes the rows a table of their own first, by what the value is once written. */
        private boolean copies() {
            for (Step step : steps) {
                if ((step instanceof Compute made && made.under != null)
                        || (step instanceof Filter kept && kept.under != null)) {
                    return true;
                }
            }
            return false;
        }

        /** Whether {@code row} is of groups and still has a total of theirs under its name. */
        private boolean totals(Row row) {
            for (Step step : steps) {
                if (step instanceof Group group) {
                    for (int i = group.keys.size(); i < group.makes.length; i++) {
                        int id = group.makes[i];
                        if (row.find(names[id]) == id) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        /** {@code row} under the names {@code r} gives its columns, in the order its type has them. */
        @com.legend.base.Nullable Row renamed(TypedRename r, Row row) {
            Type.RelationType named = Type.schemaView(r.info().type());
            if (named == null) {
                return null;
            }
            Listed out = new Listed(true);
            for (Type.Column c : named.columns()) {
                String was = c.name();
                for (TypedRename.ColRename renamed : r.renames()) {
                    if (renamed.to().equals(was)) {
                        was = renamed.from();
                        break;
                    }
                }
                int id = row.find(was);
                if (id < 0) {
                    return null;
                }
                out.columns.put(c.name(), id);
            }
            return out;
        }

        /** {@code row} narrowed to {@code columns}, in their order. */
        @com.legend.base.Nullable Row narrowed(List<String> columns, Row row) {
            Listed out = new Listed(true);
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
         * A sort by {@code asked} as the step over {@code row}, rows of {@code type}. A key is a column of a table,
         * under whatever name the row has it, or one worked out in the rows' select: whether that one is written
         * again in the order is its writer's to say, which is given the rows as their select lists them.
         * After the keys asked come those the rows under this plan's were in the order of, each one the rows still
         * have under its name and the sort did not ask for itself.
         */
        @com.legend.base.Nullable Order order(List<TypedSort.TypedSortKey> asked, Row row, ExprType type) {
            ArrayList<TypedSort.TypedSortKey> keys = new ArrayList<>(asked);
            int[] reads = new int[asked.size() + had.size()];
            boolean worked = false;
            for (int i = 0; i < asked.size(); i++) {
                int id = row.find(asked.get(i).column());
                if (id < 0) {
                    return null;
                }
                worked |= from[id] < 0 && !renames.get(id);
                reads[i] = id;
            }
            Listing under = null;
            if (worked) {
                // an order the rows came in is carried by the names its keys have: not the plan's yet for such a key
                under = had.isEmpty() ? listing(row, type) : null;
                // nor are the keys of tables joined under no prefix, whose star is of them all
                if (under == null || under.every) {
                    return null;
                }
            }
            for (TypedSort.TypedSortKey before : had) {
                boolean again = false;
                for (TypedSort.TypedSortKey key : asked) {
                    again |= key.column().equals(before.column());
                }
                int id = again ? -1 : row.find(before.column());
                if (id >= 0) {
                    reads[keys.size()] = id;
                    keys.add(before);
                }
            }
            return new Order(List.copyOf(keys), Arrays.copyOf(reads, keys.size()), !ordersByATotal, under);
        }

        /** {@code f} as a condition on {@code row}; {@code copying} is whether it may read a column worked out in
         *  the select it is in, which a mapping's own condition and one on a join's side may not. */
        private @com.legend.base.Nullable Filter held(TypedFilter f, Row row, boolean copying) {
            if (f.predicate().parameters().size() != 1) {
                return null;
            }
            boolean mapping = f.stamp() == TypedFilter.Stamp.CORRELATION;
            Value condition = value(f.predicate(), LambdaBinding.last(f.predicate()), List.of(row),
                    copying && !mapping);
            if (condition == null) {
                return null;
            }
            // a condition on a window column is on the rows its select gives, not the ones it reads: no plan's yet
            for (int read : condition.reads) {
                if (windows.get(read)) {
                    return null;
                }
            }
            Listing under = null;
            if (condition.copies) {
                under = copied(row, f.source().info());
                if (under == null) {
                    return null;
                }
            }
            return new Filter(condition, mapping, under, listedOf(row), false);
        }

        /** {@code f} as a condition on {@code row}, the groups the select makes, in that select. It reads its own
         *  row alone: a row around the query is read from outside the groups, which the fold rules write. */
        private @com.legend.base.Nullable Filter among(TypedFilter f, Row row) {
            if (f.predicate().parameters().size() != 1 || f.stamp() == TypedFilter.Stamp.CORRELATION
                    || outer != null) {
                return null;
            }
            int held = queries == null ? 0 : queries.size();
            Value condition = value(f.predicate(), LambdaBinding.last(f.predicate()), List.of(row), true);
            if (condition == null || (queries != null && queries.size() != held)) {
                return null;
            }
            return new Filter(condition, false, null, NO_COLUMNS, true);
        }

        /** The groups the select is of, where nothing follows them in it but conditions on them and choices of
         *  their columns; null where it is of none so. */
        private @com.legend.base.Nullable Group groups() {
            for (int i = steps.size() - 1; i >= 0; i--) {
                Step step = steps.get(i);
                if (step instanceof Group group) {
                    return group;
                }
                if (!(step instanceof Filter f && f.groups) && !(step instanceof Choice)) {
                    return null;
                }
            }
            return null;
        }

        /** The columns of {@code row} a list gave of tables joined under no prefix; none where no table is. */
        private int[] listedOf(Row row) {
            Row under = row;
            while (under instanceof Extended added) {
                under = added.under;
            }
            if (!(under instanceof Listed list) || !joined(steps, true)) {
                return NO_COLUMNS;
            }
            int[] ids = new int[list.columns.size()];
            int count = 0;
            for (int id : list.columns.values()) {
                if (from[id] >= 0) {
                    ids[count++] = id;
                }
            }
            return Arrays.copyOf(ids, count);
        }

        /** {@code row}, rows of {@code type}, as a select lists it, for a step that writes a column of that select
         *  again; null where the plan has no such step. */
        private @com.legend.base.Nullable Listing copied(Row row, ExprType type) {
            // rows in an order, cut or made different are made a table of their own by other rules than rows as
            // their tables have them: a column written again over those is not the plan's yet. Rows whose order is
            // said again over them are in an order
            for (Step step : steps) {
                if (step instanceof Order || step instanceof OrderBy || step instanceof Cut
                        || step instanceof Distinct || step instanceof Rows rows && saidAgain(rows)) {
                    return null;
                }
            }
            // nor is one over tables joined under no prefix, whose star is of them all
            Listing listing = listing(row, type);
            return listing == null || listing.every ? null : listing;
        }

        /**
         * {@code j} as a step over {@code left}, added to {@code into}. The plan's join keeps every row of its left
         * side or only the matched ones, and names its right side's columns under a prefix.
         */
        private @com.legend.base.Nullable Row join(TypedJoin j, Row left, List<Step> into) {
            String kind = j.kind().value();
            if (!(kind.equals("LEFT") || kind.equals("INNER")) || j.condition().parameters().size() != 2) {
                return null;
            }
            boolean plain = j.prefix().isEmpty();
            // a join under a prefix over tables joined under none lists each of their columns, not the plan's yet
            if (!plain && joined(into, true)) {
                return null;
            }
            ArrayList<Step> side = new ArrayList<>();
            Row right = chain(j.right(), side);
            if (right == null) {
                return null;
            }
            // under no prefix the row is both sides' columns under their own names: sides that share a name give
            // one of the two, each column listed, and a side of several tables lists its own
            if (plain && !(right instanceof TableRow table && apart(left, table))) {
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
            String prefix = j.prefix().orElse("");
            into.add(new Join(List.copyOf(side), kind, on, j.userCondition(), j.frameName(), prefix, whole));
            return new Joined(left, right, prefix);
        }

        /** Whether {@code left} has no column of a name {@code table} has one of. */
        private static boolean apart(Row left, TableRow table) {
            for (Type.Column column : table.declared) {
                if (left.find(column.name()) >= 0) {
                    return false;
                }
            }
            return true;
        }

        /** {@code columns} made over {@code row}, rows of {@code under}, and named in {@code named}; false where one
         *  is not the plan's. {@code listed} is the rows the columns alone make; null where the rows keep the columns
         *  they had. */
        private boolean compute(List<TypedFuncCol> columns, Row row, Map<String, Integer> named, ExprType under,
                @com.legend.base.Nullable ExprType listed) {
            List<Value> values = new ArrayList<>(columns.size());
            int[] makes = new int[columns.size()];
            boolean copies = false;
            int list = -1;
            for (int i = 0; i < makes.length; i++) {
                TypedFuncCol c = columns.get(i);
                boolean many = Fold.isManyScalarCol(c);
                // one list a step puts its rows beside its values; a second is refused, which the fold rules say
                if (many && (listed == null || list >= 0)) {
                    return false;
                }
                TypedSpec body = CastPolicy.cellRootUnwrapWire(LambdaBinding.last(c.fn()));
                Value v = value(c.fn(), body, List.of(row), true);
                if (v == null) {
                    return false;
                }
                values.add(v);
                copies |= v.copies;
                makes[i] = column(c.name(), -1, -1);
                if (many) {
                    list = i;
                } else if (oneRead(body) instanceof TypedPropertyAccess read
                        && read.source() instanceof TypedVariable through
                        && v.through.contains(through.name()) && v.reads.length == 1
                        && (from[v.reads[0]] >= 0 || renames.get(v.reads[0]))) {
                    renames.set(makes[i]);
                }
            }
            // a value read again is written in a select the writer may make a table of its own: not with a list's
            if (list >= 0 && copies) {
                return false;
            }
            // a step's values read the row under it, never each other: its columns are named once all are made
            for (int i = 0; i < makes.length; i++) {
                named.put(columns.get(i).name(), makes[i]);
            }
            Listing listing = null;
            if (copies) {
                listing = copied(row, under);
                if (listing == null) {
                    return false;
                }
            }
            Type each = list < 0 || listed == null ? null : Lowerer.eachOf(listed, columns.get(list).name());
            steps.add(new Compute(List.copyOf(values), makes, listing, listed == null, list, each));
            return true;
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
            return value(fn, body, rows, false);
        }

        /** As {@link #value(TypedLambda, TypedSpec, List)}; {@code copying} is whether the value may read a column
         *  worked out in the select it is in, whose value is then written again where it is read. */
        private @com.legend.base.Nullable Value value(TypedLambda fn, TypedSpec body, List<Row> rows,
                boolean copying) {
            if (fn.body().size() != 1 || fn.parameters().size() > rows.size()) {
                return null;
            }
            List<String> through = fn.parameters();
            Reads reads = new Reads(this, through, rows);
            reads.copying = copying;
            return reads.of(body)
                    ? new Value(body, through, rows, Arrays.copyOf(reads.ids, reads.count), reads.copies) : null;
        }
    }

    /**
     * What a value reads of its row, found in its typed form before any of it is written. A value is the plan's
     * where every part of it is a kind listed here and its row is read only a column at a time: a table query inside
     * it, a read of the whole row, a total, or a variable nothing here binds leave the query to the fold rules.
     */
    private static final class Reads {
        private final Draft draft;
        private final Lowerer lowerer;
        private final List<String> through;
        private final List<Row> rows;
        /** The row every name reads that nothing else has, for a value the object code writes: it reads its row by
         *  whatever name a field uses. Null for any other value. */
        private final @com.legend.base.Nullable Row any;
        private final ArrayList<String> inner = new ArrayList<>();
        /** Whether the values read are ones that work totals out of a group's values: a total is theirs to write. */
        private final boolean totals;
        int[] ids = new int[4];
        int count;
        /** Whether the value may read a column worked out in the select it is in, and whether it does. */
        boolean copying;
        boolean copies;

        Reads(Draft draft, List<String> through, List<Row> rows) {
            this(draft, through, rows, null);
        }

        Reads(Draft draft, List<String> through, List<Row> rows, @com.legend.base.Nullable Row any) {
            this(draft, through, rows, any, false);
        }

        Reads(Draft draft, List<String> through, List<Row> rows, @com.legend.base.Nullable Row any, boolean totals) {
            this.draft = draft;
            this.lowerer = draft.lowerer;
            this.through = through;
            this.rows = rows;
            this.any = any;
            this.totals = totals;
        }

        /** The row this value reads by {@code name}, or null where the name is not its own: a let's and a name that
         *  a row outside has are never the row of an object's field. */
        private @com.legend.base.Nullable Row own(String name) {
            int at = through.indexOf(name);
            if (at >= 0) {
                return rows.get(at);
            }
            return any != null && !lowerer.letBound(name) && (draft.outer == null || !draft.outer.binds(name))
                    ? any : null;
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
                        || (own(var.name()) == null && lowerer.letBound(var.name()));
                case TypedPropertyAccess p when p.source() instanceof TypedVariable var
                        && !inner.contains(var.name()) && own(var.name()) instanceof Row row -> column(p, row);
                // a field of an object reads no row outside by name: the object code would read its own
                case TypedPropertyAccess p when draft.outer != null && p.source() instanceof TypedVariable var
                        && !inner.contains(var.name()) && draft.outer.binds(var.name()) ->
                        any == null && draft.outer.outside(var.name(), p);
                // a property that is no column of the rows (a TDS's csv) is read of its source, as any other
                case TypedPropertyAccess p when !(p.source() instanceof TypedVariable)
                        && Type.schemaView(p.source().info().type()) instanceof Type.RelationType rows
                        && (rows.column(p.property()) != null || rows.isLateBound()) ->
                        said(p, Lowerer.columnRead(p, rows));
                case TypedPropertyAccess p -> of(p.source());
                case TypedNativeCall c when ValueCollectionOps.relationSpaceRewrite(c) instanceof TypedSpec query ->
                        said(c, query);
                // a total with no rule of its own as a value is its group's to write, and a calendar's total likewise
                case TypedNativeCall c -> (totals || Scalars.ruled(c) || Aggregates.reducerOrNull(c.callee()) == null)
                        && CalendarAgg.calendarCallOf(c) == null
                        && (RelationPredicates.applies(c) ? rows(c) : all(c.children()));
                case TypedIf i -> all(i.children());
                case TypedCollection c -> all(c.children());
                case TypedCast c -> all(c.children());
                // each value of a list worked out: the list is a value, the function one inside this value
                case TypedMap m when !CollectionRelations.rowSource(m.source()) -> all(m.children());
                // a value worked out of each row of a table query: the value code writes it as that query listing
                // the one value
                case TypedMap m when Type.relationValued(m.source().info())
                        && !Type.isRelation(m.mapper().functionType().result().type()) ->
                        said(m, ValueCollections.valueColumnProject(m.source(), m.mapper(), m.info().type(),
                                m.mapper().functionType().result().multiplicity()));
                case TypedLambda l -> lambda(l);
                default -> inside(v);
            };
        }

        /** Whether {@code name} is a row this value, or one it stands inside, reads through. */
        private boolean binds(String name) {
            return inner.contains(name) || own(name) != null || (draft.outer != null && draft.outer.binds(name));
        }

        /**
         * A read of {@code p} made by a plan inside this value, of the row {@code name} that is not that plan's. A row
         * that a function inside the value binds is no plan's: whether a column of it can be read in place is found
         * only as the value is written, so a plan that reads one is refused.
         */
        private boolean outside(String name, TypedPropertyAccess p) {
            if (inner.contains(name)) {
                return false;
            }
            Row row = own(name);
            if (row != null) {
                return column(p, row);
            }
            // nor does a plan inside a field of an object read a row outside by name
            return any == null && draft.outer != null && draft.outer.outside(name, p);
        }

        /** {@code c}, a native that reads one argument as rows: a plan hands it them, so that argument is a table
         *  query, and nothing the value code would write as one. Its other arguments are values. */
        private boolean rows(TypedNativeCall c) {
            int searched = RelationPredicates.searched(c);
            for (int i = 0; i < c.args().size(); i++) {
                TypedSpec argument = c.args().get(i);
                if (i == searched ? !inside(argument) : !of(argument)) {
                    return false;
                }
            }
            return true;
        }

        /** {@code value}, which the value code writes as the table query {@code query} of its own making: the plan
         *  makes the query, and the value code reads it of the plan. */
        private boolean said(TypedSpec value, TypedSpec query) {
            if (!inside(query)) {
                return false;
            }
            draft.says(value, query);
            return true;
        }

        /** A table query inside the value: a plan of its own, which reads this value's rows where it reads outside
         *  its own. */
        private boolean inside(TypedSpec v) {
            if (!(v instanceof TypedProject || v instanceof TypedFilter || v instanceof TypedTableReference
                    || v instanceof TypedLimit || v instanceof TypedSort || v instanceof TypedDistinct
                    || v instanceof TypedSelect || v instanceof TypedRename || v instanceof TypedJoin
                    || v instanceof TypedExtend
                    || v instanceof TypedSlice || v instanceof TypedDrop || v instanceof TypedConcatenate
                    || v instanceof TypedGroupBy || v instanceof TypedAggregate)) {
                return false;
            }
            // a relation the statement reads more than once is the one plan of it wherever it is read
            Plan plan = draft.shared(v) ? java.util.Objects.requireNonNull(draft.shares).of(lowerer, v)
                    : Plan.of(lowerer, v, this, null, draft.shares, null);
            if (plan == null) {
                return false;
            }
            draft.holds(v, plan);
            return true;
        }

        /** Whether {@code reduce}, which works a total out of a group's values, reads nothing the plan cannot: the
         *  values are its own to read. */
        boolean total(TypedLambda reduce) {
            if (reduce.body().size() != 1) {
                return false;
            }
            int was = inner.size();
            inner.addAll(reduce.parameters());
            boolean all = of(LambdaBinding.last(reduce));
            while (inner.size() > was) {
                inner.remove(inner.size() - 1);
            }
            return all;
        }

        /** The columns {@code other} read are read here too. */
        void take(Reads other) {
            for (int i = 0; i < other.count; i++) {
                read(other.ids[i]);
            }
        }

        private void read(int id) {
            if (count == ids.length) {
                ids = Arrays.copyOf(ids, count * 2);
            }
            ids[count++] = id;
        }

        private boolean column(TypedPropertyAccess p, Row row) {
            return !(p.info().type() instanceof Type.RelationType) && named(p.property(), row);
        }

        /** Whether {@code row} has a column {@code name} that can be read where it stands, which is then read. */
        boolean named(String name, Row row) {
            int id = row.find(name);
            if (id < 0) {
                return false;
            }
            // a column worked out in the same select is written again where it is read, within a limit on how much
            // that may grow the statement: only a step whose writer keeps that limit may read one
            if (draft.from[id] < 0 && !draft.renames.get(id)) {
                if (!copying) {
                    return false;
                }
                copies = true;
            }
            read(id);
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
