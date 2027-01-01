// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.model;

import com.legend.base.Nullable;
import com.legend.protocol.Multiplicity;
import com.legend.protocol.Protocol;
import com.legend.protocol.TypeExpression;
import com.legend.protocol.spec.AppliedFunction;
import com.legend.protocol.spec.CInteger;
import com.legend.protocol.spec.ColSpec;
import com.legend.protocol.spec.EnumValue;
import com.legend.protocol.spec.PureCollection;
import com.legend.protocol.spec.TypeAnnotation;
import com.legend.protocol.spec.ValueSpecification;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * An access point as its team's public file has it: its columns in the place of its function, which is the team's own
 * (docs/designs/2026-12-29-teams-use-each-others-models.md). In Legend's words, no rows cast to the relation that they
 * would be, {@code []->cast(@Relation<(SYMBOL: String[1])>)->toOne()}, sorted by the columns that its rows come in the
 * order of: any Legend tool types it, and run by mistake it raises, as no rows are not one relation. What nobody can tell
 * from columns, its stereotypes say ({@link Fact}).
 *
 * @param columns a column's type is written as the database holds it ({@code BigInt}, {@code Numeric(38,4)}); where one is
 *                read as another, a second cast says which ({@code Decimal}: a number whose digits are none of its type), and
 *                so where the one always has a value and the other may have none
 * @param facts   whether each is so; one that the file does not say is not here
 */
public record PublishedColumns(List<Column> columns, List<Sorted> order, Map<Fact, Boolean> facts) {

    public PublishedColumns {
        columns = List.copyOf(columns);
        order = List.copyOf(order);
        facts = java.util.Collections.unmodifiableMap(facts.isEmpty() ? new EnumMap<>(Fact.class) : new EnumMap<>(facts));
    }

    /** One column: what its database holds, {@code filled} where each row has a value, and what it is read as. */
    public record Column(String name, TypeExpression held, Multiplicity filled, TypeExpression type, Multiplicity multiplicity) {
        /** The digits in all and after the point that the type it is read as says; none where it says none. */
        public List<Integer> digits() {
            return type instanceof TypeExpression.Generic g && g.arguments().isEmpty() && g.typeVariableValues().size() == 2
                    && g.typeVariableValues().stream().allMatch(CInteger.class::isInstance) ? g.typeVariableValues().stream()
                            .map(v -> ((CInteger) v).value().intValue()).toList() : List.of();
        }
    }

    /** One column of the order; {@code nullOrder}: {@code FIRST} or {@code LAST}, null where it is not said. */
    public record Sorted(String column, boolean ascending, @Nullable String nullOrder) {
    }

    /** What is said of an access point beside its columns, always one of the two: a stereotype of the profile that the file
     *  holds for its product ({@link #profileOf}). It is said of all that stands behind the access point too, since nobody
     *  who reads the file can look there. */
    public enum Fact {
        /** Whether everybody who reads it at one moment gets the same rows. */
        ANY_READER("sameForEveryReader", "differsByReader"),
        /** Whether its rows are those of its tables, whatever the time of day or the date. */
        ANY_TIME("sameAtEveryTime", "differsByTime"),
        /** Whether two reads of the same tables give the same rows: no random value, no new identifier. */
        ANY_READ("sameEachRead", "differsEachRead"),
        /** Whether it shows the rows as they are known now, and none that a later batch replaced. */
        LATEST("latestRows", "notOnlyLatestRows");

        private final String so;
        private final String not;

        Fact(String so, String not) {
            this.so = so;
            this.not = not;
        }

        /** The stereotype that says whether it {@code holds}. */
        public String said(boolean holds) {
            return holds ? so : not;
        }
    }

    /** The profile whose stereotypes say the facts of {@code product}'s access points. */
    public static String profileOf(String product) {
        return product + "Published";
    }

    /** Whether {@code function} is columns in the place of a function. */
    public static boolean are(com.legend.protocol.spec.LambdaFunction function) {
        return function.body().size() == 1 && relation(unsorted(function.body().get(0))) != null;
    }

    /** What the public file of {@code product}'s team says of {@code point}; null for one with its function. */
    public static @Nullable PublishedColumns of(String product, Protocol.PLakehouseAccessPoint point) {
        if (!are(point.func())) {
            return null;
        }
        ValueSpecification body = point.func().body().get(0);
        Map<Fact, Boolean> facts = new EnumMap<>(Fact.class);
        String profile = profileOf(product);
        for (Protocol.PStereotype said : point.stereotypes()) {
            for (Fact fact : Fact.values()) {
                if (said.profile().equals(profile) && (said.value().equals(fact.so) || said.value().equals(fact.not))) {
                    facts.put(fact, said.value().equals(fact.so));
                }
            }
        }
        return new PublishedColumns(java.util.Objects.requireNonNull(relation(unsorted(body))), sorted(body), facts);
    }

    private static @Nullable List<Column> relation(ValueSpecification rows) {
        AppliedFunction again = call(rows, "cast", 2);
        AppliedFunction one = call(again == null ? rows : again.parameters().get(0), "toOne", 1);
        AppliedFunction cast = one == null ? null : call(one.parameters().get(0), "cast", 2);
        List<Column> held = cast != null && cast.parameters().get(0) instanceof PureCollection none && none.values().isEmpty()
                ? shape(cast.parameters().get(1)) : null;
        List<Column> read = again == null ? held : shape(again.parameters().get(1));
        if (held == null || read == null || !held.stream().map(Column::name).toList().equals(read.stream().map(Column::name)
                .toList())) {
            return null;
        }
        List<Column> columns = new ArrayList<>();
        for (int i = 0; i < held.size(); i++) {
            columns.add(new Column(held.get(i).name(), held.get(i).held(), held.get(i).filled(), read.get(i).type(),
                    read.get(i).multiplicity()));
        }
        return columns;
    }

    private static @Nullable List<Column> shape(ValueSpecification type) {
        if (!(type instanceof TypeAnnotation.RelationShape shape)) {
            return null;
        }
        List<Column> columns = new ArrayList<>();
        for (TypeAnnotation.RelationShape.Column c : shape.columns()) {
            if (c.name() == null || !(c.type() instanceof TypeAnnotation.Named its)) {
                return null;
            }
            columns.add(new Column(c.name(), its.type(), c.multiplicity(), its.type(), c.multiplicity()));
        }
        return columns;
    }

    private static ValueSpecification unsorted(ValueSpecification body) {
        AppliedFunction sort = call(body, "sort", 2);
        return sort == null ? body : sort.parameters().get(0);
    }

    private static List<Sorted> sorted(ValueSpecification body) {
        AppliedFunction sort = call(body, "sort", 2);
        if (sort == null) {
            return List.of();
        }
        ValueSpecification by = sort.parameters().get(1);
        List<Sorted> keys = new ArrayList<>();
        for (ValueSpecification key : by instanceof PureCollection many ? many.values() : List.of(by)) {
            if (!(key instanceof AppliedFunction way) || !(way.parameters().get(0) instanceof ColSpec column)
                    || !named(way, "ascending") && !named(way, "descending")) {
                throw new IllegalArgumentException("the columns of an access point in the place of its function are sorted by"
                        + " ascending(~COLUMN) or descending(~COLUMN) alone");
            }
            keys.add(new Sorted(column.name(), named(way, "ascending"), way.parameters().size() == 2
                    && way.parameters().get(1) instanceof EnumValue nulls ? nulls.value() : null));
        }
        return keys;
    }

    private static @Nullable AppliedFunction call(ValueSpecification v, String name, int parameters) {
        return v instanceof AppliedFunction f && named(f, name) && f.parameters().size() == parameters ? f : null;
    }

    /** Whether {@code f} calls {@code name}, bare or by its path. */
    private static boolean named(AppliedFunction f, String name) {
        return f.function().equals(name) || f.function().endsWith("::" + name);
    }
}
