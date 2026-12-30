// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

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
import com.legend.compiler.spec.typed.TypedEnumValue;
import com.legend.compiler.spec.typed.TypedExtend;
import com.legend.compiler.spec.typed.TypedFilter;
import com.legend.compiler.spec.typed.TypedFrom;
import com.legend.compiler.spec.typed.TypedFuncCol;
import com.legend.compiler.spec.typed.TypedIf;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedNativeCall;
import com.legend.compiler.spec.typed.TypedProject;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSelect;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedTypeRef;
import com.legend.compiler.spec.typed.TypedVariable;

import java.util.ArrayList;
import java.util.Arrays;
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
    sealed interface Step permits Read, Filter, Compute {
    }

    /** A table's rows. */
    static final class Read implements Step {
        final TypedTableReference table;

        Read(TypedTableReference table) {
            this.table = table;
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

    /** A value in its typed form, the variable it reads its row through, and the columns it reads of that row. */
    static final class Value {
        final TypedSpec body;
        final @com.legend.base.Nullable String own;
        final Row row;
        final int[] reads;

        Value(TypedSpec body, @com.legend.base.Nullable String own, Row row, int[] reads) {
            this.body = body;
            this.own = own;
            this.row = row;
            this.reads = reads;
        }
    }

    /** A row as a step sees it: its columns' numbers by the names the step knows them by. */
    abstract static class Row {
        /** The number of the column this row knows as {@code name}; -1 where it has none. */
        abstract int find(String name);
    }

    /** A table's row: a column takes its number when it is first read, so a wide table costs what is read of it. */
    private static final class TableRow extends Row {
        private final Draft draft;
        private final List<Type.Column> declared;
        private final HashMap<String, Integer> given = new HashMap<>();
        private final @com.legend.base.Nullable Map<String, Integer> slots;

        TableRow(Draft draft, List<Type.Column> declared) {
            this.draft = draft;
            this.declared = declared;
            Map<String, Integer> wide = null;
            if (declared.size() > WIDE) {
                wide = new HashMap<>();
                for (int i = 0; i < declared.size(); i++) {
                    wide.putIfAbsent(declared.get(i).name(), i);
                }
            }
            this.slots = wide;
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
            int n = draft.column(name, 0, slot);
            given.put(name, n);
            return n;
        }

        private int slot(String name) {
            if (slots != null) {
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

    /** A table with more columns than this is read through an index of their names. */
    private static final int WIDE = 12;

    final List<Step> steps;
    private final String[] names;
    private final int[] born;
    private final int[] slots;
    private final int[] answer;
    private final int whole;

    private Plan(Draft draft, int[] answer, int whole) {
        this.steps = List.copyOf(draft.steps);
        this.names = Arrays.copyOf(draft.names, draft.columns);
        this.born = Arrays.copyOf(draft.born, draft.columns);
        this.slots = Arrays.copyOf(draft.slots, draft.columns);
        this.answer = answer;
        this.whole = whole;
    }

    /** How many columns the plan has numbered. */
    int columns() {
        return names.length;
    }

    /** The name column {@code id} was born with. */
    String nameOf(int id) {
        return names[id];
    }

    /** Whether column {@code id} is one of the table's own. */
    boolean ofTheTable(int id) {
        return born[id] == 0;
    }

    /** Where the table's own column {@code id} stands in the table's row. */
    int slotOf(int id) {
        return slots[id];
    }

    /** The answer's columns, in the order of the query's type. */
    int[] answer() {
        return answer;
    }

    /** How many of the answer's leading columns are the table's whole row, which no step of the query listed. */
    int whole() {
        return whole;
    }

    // ------------------------------------------------------------------ the plan of a query

    /**
     * {@code query} as a plan, or null where it has a step the plan does not have yet. Today's plan is what one
     * select holds: a table, the conditions on its rows, and one list of columns over them last. Nothing is lowered
     * and no name is taken here, so a null costs the query nothing.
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
        ArrayList<TypedSpec> over = new ArrayList<>();
        TypedSpec s = root;
        while (!(s instanceof TypedTableReference)) {
            TypedSpec under = switch (s) {
                case TypedFilter f when f.stamp() == TypedFilter.Stamp.NONE -> f.source();
                case TypedProject p when over.isEmpty() -> p.source();
                case TypedExtend e when over.isEmpty() -> e.source();
                case TypedSelect sel when over.isEmpty() && Fold.restrictOverWholeRowDistinct(sel) == null ->
                        sel.source();
                default -> null;
            };
            if (under == null) {
                return null;
            }
            over.add(s);
            s = under;
        }
        TypedTableReference table = (TypedTableReference) s;
        Type.RelationType declared = Type.schemaView(table.info().type());
        if (declared == null || nests(declared)) {
            return null;
        }
        Draft draft = new Draft(lowerer);
        draft.steps.add(new Read(table));
        Row row = new TableRow(draft, declared.columns());
        for (int i = over.size() - 1; i >= 0 && row != null; i--) {
            row = draft.step(over.get(i), row);
        }
        if (row == null) {
            return null;
        }
        int[] answer = new int[asked.columns().size()];
        for (int i = 0; i < answer.length; i++) {
            answer[i] = row.find(asked.columns().get(i).name());
            if (answer[i] < 0) {
                return null;
            }
        }
        Row passed = row instanceof Extended x ? x.under : row;
        return new Plan(draft, answer, passed instanceof TableRow ? declared.columns().size() : 0);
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
        int[] born = new int[16];
        int[] slots = new int[16];
        int columns;

        Draft(Lowerer lowerer) {
            this.lowerer = lowerer;
        }

        /** A new column's number: {@code name} born at {@code step}, at {@code slot} of its table's row or -1. */
        int column(String name, int step, int slot) {
            if (columns == names.length) {
                names = Arrays.copyOf(names, columns * 2);
                born = Arrays.copyOf(born, columns * 2);
                slots = Arrays.copyOf(slots, columns * 2);
            }
            names[columns] = name;
            born[columns] = step;
            slots[columns] = slot;
            return columns++;
        }

        /** {@code node} added as a step over {@code row}: the row above it, or null where the plan has no such step. */
        @com.legend.base.Nullable Row step(TypedSpec node, Row row) {
            return switch (node) {
                case TypedFilter f -> {
                    Value condition = f.predicate().parameters().size() != 1 ? null
                            : value(f.predicate(), LambdaBinding.last(f.predicate()), row);
                    if (condition == null) {
                        yield null;
                    }
                    steps.add(new Filter(condition));
                    yield row;
                }
                case TypedProject p -> compute(p.columns(), row, new Listed());
                case TypedExtend e -> compute(e.columns(), row, new Extended(row));
                case TypedSelect sel -> {
                    Listed out = new Listed();
                    for (String name : sel.columns()) {
                        int id = row.find(name);
                        if (id < 0) {
                            yield null;
                        }
                        out.columns.put(name, id);
                    }
                    yield out;
                }
                default -> throw new IllegalStateException("not a step of a plan: " + node.getClass().getSimpleName());
            };
        }

        private @com.legend.base.Nullable Row compute(List<TypedFuncCol> columns, Row row, Row out) {
            Map<String, Integer> named = out instanceof Listed l ? l.columns : ((Extended) out).added;
            List<Value> values = new ArrayList<>(columns.size());
            int[] makes = new int[columns.size()];
            int at = steps.size();
            for (int i = 0; i < makes.length; i++) {
                TypedFuncCol c = columns.get(i);
                if (Fold.isManyScalarCol(c)) {
                    return null;
                }
                Value v = value(c.fn(), CastPolicy.cellRootUnwrapWire(LambdaBinding.last(c.fn())), row);
                if (v == null) {
                    return null;
                }
                values.add(v);
                makes[i] = column(c.name(), at, -1);
            }
            // a step's values read the row under it, never each other: its columns are named once all are made
            for (int i = 0; i < makes.length; i++) {
                named.put(columns.get(i).name(), makes[i]);
            }
            steps.add(new Compute(List.copyOf(values), makes));
            return out;
        }

        private @com.legend.base.Nullable Value value(TypedLambda fn, TypedSpec body, Row row) {
            if (fn.body().size() != 1 || fn.parameters().size() > 1) {
                return null;
            }
            String own = fn.parameters().isEmpty() ? null : fn.parameters().get(0);
            Reads reads = new Reads(lowerer, own, row);
            return reads.of(body) ? new Value(body, own, row, Arrays.copyOf(reads.ids, reads.count)) : null;
        }
    }

    /**
     * What a value reads of its row, found in its typed form before any of it is written. A value is the plan's
     * where every part of it is a kind listed here and its row is read only a column at a time: a table query inside
     * it, a read of the whole row, a total, or a variable nothing here binds leave the query to the fold rules.
     */
    private static final class Reads {
        private final Lowerer lowerer;
        private final @com.legend.base.Nullable String own;
        private final Row row;
        private final ArrayList<String> inner = new ArrayList<>();
        int[] ids = new int[4];
        int count;

        Reads(Lowerer lowerer, @com.legend.base.Nullable String own, Row row) {
            this.lowerer = lowerer;
            this.own = own;
            this.row = row;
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
                        || (!var.name().equals(own) && lowerer.letBound(var.name()));
                case TypedPropertyAccess p when p.source() instanceof TypedVariable var
                        && var.name().equals(own) && !inner.contains(var.name()) -> column(p);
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

        private boolean column(TypedPropertyAccess p) {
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
            if (own != null && l.parameters().contains(own)) {
                return false;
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
