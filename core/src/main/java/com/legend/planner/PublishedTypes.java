// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.base.Nullable;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.element.type.PlatformTypes;
import com.legend.compiler.element.type.Type;
import com.legend.model.PublishedColumns;
import com.legend.protocol.Protocol;
import com.legend.protocol.PureComposer;
import com.legend.protocol.TypeExpression;
import com.legend.protocol.spec.CInteger;
import com.legend.protocol.spec.LambdaFunction;
import com.legend.sql.SqlType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Published columns ({@link PublishedColumns}) as they are written, and the type of one both ways: as it is written, from
 *  the column that a team deployed, and as a read of that column has it, from what is written. */
final class PublishedTypes {

    private PublishedTypes() {
    }

    private static final String PRIMITIVE = "meta::pure::metamodel::type::";
    private static final String PRECISE = "meta::pure::precisePrimitives::";
    private static final String VARIANT = "meta::pure::metamodel::variant::Variant";

    /** One column to write: the type that its database holds and the one it is read as, as Pure writes them, and of each
     *  whether it always has a value: a sum over no value is one to Pure, and none to its database. */
    record Written(String name, String held, boolean filled, String type, boolean always) {
        private boolean readOtherwise() {
            return !held.equals(type) || filled != always;
        }
    }

    /** {@code point} of {@code product} with its function's {@code columns} in the place of it, and what is said beside them. */
    static Protocol.PLakehouseAccessPoint written(String product, Protocol.PLakehouseAccessPoint point,
            List<Written> columns, List<PublishedColumns.Sorted> order,
            Map<PublishedColumns.Fact, Boolean> facts) {
        StringBuilder text = new StringBuilder("|[]").append(cast(columns, Written::held, Written::filled)).append(
                "->toOne()");
        if (columns.stream().anyMatch(Written::readOtherwise)) {
            text.append(cast(columns, Written::type, Written::always));
        }
        if (!order.isEmpty()) {
            text.append("->sort([").append(order.stream().map(s -> (s.ascending() ? "ascending(~" : "descending(~")
                    + PureComposer.convertIdentifier(s.column()) + (s.nullOrder() == null ? "" : ", NullOrder."
                            + s.nullOrder()) + ")").collect(Collectors.joining(", "))).append("])");
        }
        LambdaFunction function = com.legend.door.Parse.lambda(text.toString());
        List<Protocol.PStereotype> said = new ArrayList<>(point.stereotypes());
        for (PublishedColumns.Fact fact : PublishedColumns.Fact.values()) {
            said.add(Protocol.PStereotype.of(PublishedColumns.profileOf(product), fact.said(java.util.Objects.requireNonNull(
                    facts.get(fact)))));
        }
        return point.withNames(said, point.func().withBody(function.body()));
    }

    private static String cast(List<Written> columns, java.util.function.Function<Written, String> type,
            java.util.function.Predicate<Written> always) {
        return "->cast(@meta::pure::metamodel::relation::Relation<(" + columns.stream().map(c -> PureComposer
                .convertIdentifier(c.name()) + ": " + type.apply(c) + (always.test(c) ? "[1]" : "[0..1]")).collect(
                        Collectors.joining(", ")) + ")>)";
    }

    /** {@code held} as a refusal names it. */
    static String said(SqlType held) {
        return held instanceof SqlType.Decimal d ? "DECIMAL(" + d.precision() + "," + d.scale() + ")" : held instanceof Enum<?> e
                ? e.name() : held.toString();
    }

    /** How a column of {@code pure}'s is written as what it is read as, where {@code held} is how it is written as what its
     *  database holds. */
    static String readAs(Type pure, String held) {
        return pure instanceof Type.PrecisionDecimal d ? "Numeric(" + d.precision() + "," + d.scale() + ")"
                : pure == Type.Primitive.DECIMAL ? "Decimal" : held;
    }

    /** How a column of {@code pure}'s values is written as what its database holds, {@code held}; null where no type says
     *  both. */
    static @Nullable String written(ModelContext ctx, Type pure, SqlType held) {
        String its = switch (pure) {
            case Type.EnumType e -> e.fqn();
            case Type.PrecisionDecimal d -> decimal(held);
            case Type.Primitive p when p == Type.Primitive.INTEGER -> held == SqlType.Scalar.BIGINT ? "BigInt"
                    : held == SqlType.Scalar.INTEGER ? "Int" : "Integer";
            case Type.Primitive p when p == Type.Primitive.DECIMAL -> decimal(held);
            case Type.Primitive p -> p.typeName();
            default -> PlatformTypes.isVariant(pure) ? VARIANT : null;
        };
        return its != null && held.equals(held(ctx, its, held instanceof SqlType.Decimal d ? List.of(d.precision(), d.scale())
                : List.of())) ? its : null;
    }

    private static @Nullable String decimal(SqlType held) {
        return held instanceof SqlType.Decimal d ? "Numeric(" + d.precision() + "," + d.scale() + ")" : null;
    }

    /** What a database holds of a column written as {@code type}; null where that is no column's type. */
    static @Nullable SqlType held(ModelContext ctx, TypeExpression type) {
        return switch (type) {
            case TypeExpression.NameRef n -> held(ctx, n.name(), List.of());
            case TypeExpression.Generic g when g.arguments().isEmpty() && g.typeVariableValues().stream().allMatch(v ->
                    v instanceof CInteger) -> held(ctx, g.name(), g.typeVariableValues().stream().map(v ->
                            ((CInteger) v).value().intValue()).toList());
            default -> null;
        };
    }

    private static @Nullable SqlType held(ModelContext ctx, String name, List<Integer> given) {
        String bare = name.startsWith(PRIMITIVE) ? name.substring(PRIMITIVE.length())
                : name.startsWith(PRECISE) ? name.substring(PRECISE.length()) : name;
        int in = bare.indexOf('(');
        return switch (in < 0 ? bare : bare.substring(0, in)) {
            case "Numeric", "Decimal" -> given.size() == 2 ? new SqlType.Decimal(given.get(0), given.get(1)) : null;
            case "Varchar", "String" -> SqlType.Scalar.VARCHAR;
            case "BigInt" -> SqlType.Scalar.BIGINT;
            case "Int" -> SqlType.Scalar.INTEGER;
            case "Integer" -> SqlType.Scalar.HUGEINT;
            case "Float", "Double" -> SqlType.Scalar.DOUBLE;
            case "Boolean" -> SqlType.Scalar.BOOLEAN;
            case "StrictDate" -> SqlType.Scalar.DATE;
            case "DateTime", "Date" -> SqlType.Scalar.TIMESTAMP;
            case "StrictTime" -> SqlType.Scalar.TIME;
            case VARIANT, "Variant" -> SqlType.Scalar.JSON;
            default -> ctx.findEnum(name).isPresent() ? SqlType.Scalar.VARCHAR : null;
        };
    }
}
