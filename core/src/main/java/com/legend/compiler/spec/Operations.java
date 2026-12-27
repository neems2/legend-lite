// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0
package com.legend.compiler.spec;

import com.legend.base.Nullable;
import com.legend.compiler.NameResolver;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.platform.CoreFn;
import com.legend.protocol.spec.ValueSpecification;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What the normalizer writes a generated function with ({@link Writing}): the type-checker's rules over operands typed
 * already. Each operation answers its value typed, so what the normalizer states is typed as it states it. A function
 * written in place is its variables and the value over them ({@link Function}): a variable takes its type from the rows it
 * is one of, which stand before it.
 *
 * <p>{@link TypedOperations} types. {@link #deciding()} types nothing and answers one placeholder for every value: the same
 * writing run on it finds what lite cannot write. So the writing passes on what it is given back and never looks into it
 * (a guard holds it).
 */
public abstract class Operations {

    /** A function written in place: its variables, each one of this writing's, and its value over them. */
    public record Function(List<TypedSpec> variables, TypedSpec value) {
        public Function {
            variables = List.copyOf(variables);
            Objects.requireNonNull(value, "value");
        }
    }

    /** A column a call computes: its value over a row, and, for an aggregate, what reduces a group's values. */
    public record Column(String name, Function value, @Nullable Function reduced) {
        public Column {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(value, "value");
        }

        public Column(String name, Function value) {
            this(name, value, null);
        }
    }

    /** A route of a navigation that takes several: the instances it reaches, their rows and the condition between. */
    public record Route(TypedSpec target, TypedSpec rows, Function condition) {
        public Route {
            Objects.requireNonNull(target, "target");
            Objects.requireNonNull(rows, "rows");
            Objects.requireNonNull(condition, "condition");
        }
    }

    /**
     * A property of a construction. Its value is written where the property is bound, so what the type-checker refuses in
     * it is the property's alone. {@code code}: the expression a person wrote, for a value that is one; {@code value} is
     * null where that expression stands as written, over {@code variables}.
     */
    public record Line(String property, boolean local, @Nullable Value value, @Nullable ValueSpecification code,
            List<TypedSpec> variables) {
        public Line {
            Objects.requireNonNull(property, "property");
            if (value == null && code == null) {
                throw new IllegalArgumentException("the property '" + property + "' is given no value");
            }
            variables = List.copyOf(variables);
        }

        public Line(String property, boolean local, Value value) {
            this(property, local, value, null, List.of());
        }

        /** The property as {@code code} states it, over the function's {@code variables} by their own names. */
        public static Line as(String property, boolean local, ValueSpecification code, List<TypedSpec> variables) {
            return new Line(property, local, null, code, variables);
        }
    }

    /** A value written when it is asked for. */
    @FunctionalInterface
    public interface Value {
        TypedSpec written();
    }

    /**
     * What a variable of a person's expression stands for where the expression is a set's: a row of this writing, and
     * what the set reads for a property of it.
     */
    public interface Standing {

        /** The row the variable stands for. */
        TypedSpec row();

        /** Whether the variable alone is the row; where not, only a property of it is anything. */
        boolean whole();

        /** What the set reads for {@code property}; null for a column of the row itself. */
        @Nullable TypedSpec read(String property);

        /** The row {@code property} leads to; null where it leads to none. */
        default @Nullable Standing through(String property) {
            return null;
        }

        /** The variable stands for {@code row} and for nothing else. */
        static Standing of(TypedSpec row) {
            return new Standing() {
                @Override
                public TypedSpec row() {
                    return row;
                }

                @Override
                public boolean whole() {
                    return true;
                }

                @Override
                public @Nullable TypedSpec read(String property) {
                    return null;
                }
            };
        }
    }

    /** What an M2M line that hands its value on to another set is checked by: the line, and the set's own source. */
    public record Handoff(String mapping, String property, List<String> sourceClasses, boolean union) {
        public Handoff {
            Objects.requireNonNull(mapping, "mapping");
            Objects.requireNonNull(property, "property");
            sourceClasses = List.copyOf(sourceClasses);
        }
    }

    /** The name of a row that an expression a person wrote reads by another name ({@link Standing}): one no person can
     *  write, so the expression's own variables never hide it. */
    public static String own(String name) {
        return name + OWN;
    }

    /** Whether {@code name} is spelled as {@link #own} spells one. */
    static boolean isOwn(String name) {
        return name.endsWith(OWN);
    }

    private static final String OWN = "'";

    /** The operations that type nothing: a writing run on them raises what lite cannot write of it. */
    public static Operations deciding() {
        return DecidingOperations.ONE;
    }

    // ---- values

    public abstract TypedSpec text(String value);

    public abstract TypedSpec whole(Number value);

    public abstract TypedSpec real(double value);

    public abstract TypedSpec truth(boolean value);

    public abstract TypedSpec enumValue(String enumeration, String value);

    /** The values one after the other; none of them for the empty value. */
    public abstract TypedSpec many(List<TypedSpec> values);

    /** The class as a value. */
    public abstract TypedSpec classOf(String classFqn);

    /** The type {@code name} names, as a value; a simple name is a primitive type's. */
    public abstract TypedSpec type(String name);

    /** {@code code}, an expression a person wrote, over the function's {@code variables} by their own names. */
    public abstract TypedSpec written(ValueSpecification code, List<TypedSpec> variables);

    /** {@code code}, an expression a person wrote, each of its variables what {@code names} says it stands for. */
    public abstract TypedSpec standing(ValueSpecification code, Map<String, Standing> names);

    // ---- variables

    /** The function's own parameter {@code name}. */
    public abstract TypedSpec parameter(String name);

    /** One of {@code values}, by the name {@code name}: a row of a relation, an element of a collection. */
    public abstract TypedSpec oneOf(String name, TypedSpec values);

    /** The values {@code value} takes over the rows of a group, by the name {@code name}. */
    public abstract TypedSpec groupOf(String name, TypedSpec value);

    // ---- reads and calls

    /** The property or the column {@code name} of {@code of}. */
    public abstract TypedSpec read(TypedSpec of, String name);

    /** {@code value}, trusted to hold exactly one value. */
    public abstract TypedSpec trusted(TypedSpec value);

    /** The call of {@code function} over values; {@code referents}: the functions its bare name may be. */
    public abstract TypedSpec call(String function, List<String> referents, List<TypedSpec> args);

    /** The call of the platform's {@code name}. */
    public final TypedSpec platform(String name, List<TypedSpec> args) {
        NameResolver.CallNames named = NameResolver.builtCallNames(name, args.size());
        return call(named.function(), named.referents(), args);
    }

    /** The call of the platform's {@code form}. */
    public final TypedSpec form(CoreFn form, List<TypedSpec> args) {
        return platform(form.parseName(), args);
    }

    /** The call of the function whose full name is {@code fqn}. */
    public final TypedSpec exact(String fqn, List<TypedSpec> args) {
        return call(fqn, List.of(), args);
    }

    /** A run of the operator {@code op} over {@code operands}, one argument as the grammar's is. */
    public final TypedSpec infixRun(String op, List<TypedSpec> operands) {
        NameResolver.CallNames named = NameResolver.builtCallNames(op, 1);
        return call(named.function(), named.referents(), List.of(many(operands)));
    }

    /** {@code value} as another set's instance: the class and the set it is handed to, and the check of it. */
    public abstract TypedSpec handed(String className, TypedSpec value, String setId, @Nullable Handoff handoff);

    // ---- one of two values

    public abstract TypedSpec either(TypedSpec condition, TypedSpec then, TypedSpec otherwise);

    /** What {@code failures} raise, before {@code value}: a branch that refuses at run. */
    public abstract TypedSpec after(List<TypedSpec> failures, TypedSpec value);

    // ---- rows

    public abstract TypedSpec table(String store, String table);

    /** Every instance of {@code classFqn}. */
    public final TypedSpec all(String classFqn) {
        return platform("getAll", List.of(classOf(classFqn)));
    }

    public abstract TypedSpec filter(TypedSpec rows, Function condition);

    public abstract TypedSpec map(TypedSpec values, Function each);

    public abstract TypedSpec project(TypedSpec rows, List<Column> columns);

    public abstract TypedSpec extend(TypedSpec rows, List<Column> columns);

    public abstract TypedSpec select(TypedSpec rows, List<String> columns);

    public abstract TypedSpec distinct(TypedSpec rows);

    public abstract TypedSpec distinct(TypedSpec rows, List<String> columns);

    /** A row for each group of {@code rows} by {@code keys}, each key computed. */
    public abstract TypedSpec groupBy(TypedSpec rows, List<Column> keys, List<Column> aggregates);

    /** One row for all of {@code rows}. */
    public abstract TypedSpec aggregate(TypedSpec rows, List<Column> aggregates);

    /** {@code rows}, each with the row of {@code target} it is joined to in its slot {@code slot}. {@code frame}: the
     *  view {@code target} is, if it is one. */
    public abstract TypedSpec joinSlot(TypedSpec rows, String slot, @Nullable String frame, TypedSpec target,
            Function condition);

    /** {@code rows}, each with the instance of {@code extent} it leads to in its slot {@code slot}: {@code target}, the
     *  instances' rows; {@code setId}, the set they are of, where one is named. */
    public abstract TypedSpec navigate(TypedSpec rows, String slot, @Nullable String frame, TypedSpec extent,
            TypedSpec target, Function condition, @Nullable String setId);

    /** {@link #navigate} by several routes. */
    public abstract TypedSpec navigate(TypedSpec rows, String slot, @Nullable String frame, TypedSpec extent,
            List<Route> routes);

    /** The pairs of a source and a target an association joins: {@code condition} over a row of each. */
    public abstract TypedSpec associated(TypedSpec source, TypedSpec target, TypedSpec sourceRows, TypedSpec targetRows,
            Function condition);

    // ---- instances

    /** An instance of {@code classFqn} with {@code lines}'s properties. */
    public abstract TypedSpec instance(String classFqn, List<Line> lines);

    /** The instance of {@code classFqn} each of a set's {@code rows} builds, {@code row} the variable its lines read. */
    public abstract TypedSpec instances(TypedSpec rows, TypedSpec row, String classFqn, List<Line> lines);
}
