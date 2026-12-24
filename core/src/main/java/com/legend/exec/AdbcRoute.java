// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcConnection;
import com.legend.adbc.AdbcException;
import com.legend.adbc.AdbcStatement;
import com.legend.adbc.ArrowField;
import com.legend.adbc.ArrowValue;
import com.legend.adbc.ArrowVector;
import com.legend.sql.SqlType;

import java.util.List;
import java.util.Map;

/**
 * WHAT ONE DATABASE ADDS TO THE ROUTE THROUGH ADBC (2026-12-20). A statement is sent and its Arrow read the same way for
 * every database ({@link AdbcStatements}, {@link ArrowDecode}); what is left to say for one is here, given by its
 * connector: the words it uses for its types, the few types Arrow has none for, and how its driver tells a change from
 * an answer of rows. A database whose driver answers Arrow's own types says nothing but its name.
 */
interface AdbcRoute {

    /** The database this route reaches. */
    DatabaseConnector connector();

    /** The database's name for a column's type, as its results report it ({@link Statements.Reported}: what a message
     *  says and the wire table reads). */
    String typeName(ArrowField field);

    /** How a cell is read whose type is the database's own, which Arrow names no type for ({@code arrow.opaque}, or an
     *  interval's text); null where the Arrow type says all. */
    default @com.legend.base.Nullable Cell own(ArrowField field) {
        return null;
    }

    /** One cell of a type of the database's own, not null, as the object a slot's rule reads. */
    @FunctionalInterface
    interface Cell {
        Object read(ArrowVector vector, int row);
    }

    /** Whether a statement run for its effect, which answered {@code fields} and {@code rows} rows of them, answered rows
     *  of its own ({@link Statements#execute}): no driver says it apart, and some answer a change as a row of its count.
     *  Never asked of a query: that a statement is one its plan says. */
    default boolean answeredRows(List<ArrowField> fields, long rows) {
        return !fields.isEmpty();
    }

    /** {@code statement} run for its change: how many rows the database says it changed. A driver that says "unknown"
     *  is refused by name, never read as none (AGENTS.md invariant 4). */
    default long change(AdbcStatement statement) throws AdbcException {
        long changed = statement.update();
        if (changed < 0) {
            throw new IllegalStateException(connector().type() + "'s driver does not say how many rows a change changed");
        }
        return changed;
    }

    /** What each statement is told before its text, under ADBC's and the driver's own names for it: nothing by default.
     *  A driver that reads ahead of its reader without a bound is told one here, so that an answer is held no larger
     *  than a few of its chunks. */
    default Map<String, String> statementOptions() {
        return Map.of();
    }

    /** {@code sql}, which binds {@code parameters} values, with each one's place marked as this driver takes it: a plan
     *  marks one {@code ?}, and by default so does the driver. One that takes a marker of the database's own is given it
     *  here, as a JDBC driver gives its server one: the marker alone, never another character of the statement. */
    default String marked(String sql, int parameters) {
        return sql;
    }

    /** A parameter's value as this driver takes one: as it is by default. A driver that binds no value of a kind has the
     *  same value here as a kind it binds, or has it refused by name; never another value. */
    default ArrowValue bound(ArrowValue value) {
        return value;
    }

    /** {@code connection}, outside a transaction, asked something its database must be reached to answer and any live
     *  one answers; it fails where the connection is dead. By default its current schema, which every driver sends a
     *  statement for ({@link AdbcConnection#currentSchema}). */
    default void ask(AdbcConnection connection) throws AdbcException {
        connection.currentSchema();
    }

    /** Whether the count its driver gives as a query runs is how many rows the answer has: then an answer that ends with
     *  another number fails ({@link com.legend.adbc.AdbcResult#whole}). */
    default boolean countsItsRows() {
        return false;
    }

    /** The database's own words for a statement's {@code failure}: what its driver says, without what the driver itself
     *  writes round them, where it does. */
    default String message(AdbcException failure) {
        return String.valueOf(failure.getMessage());
    }

    /** Whether {@code failure} is the database refusing a transaction only because another changed the same thing first
     *  ({@link Statements#clashed}). No, by default. */
    default boolean clashed(AdbcException failure) {
        return false;
    }

    /** Whether {@code failure}, of a statement no caller cancelled, is an interrupt the database raised of itself in place
     *  of the failure the statement met: that failure is then asked for again ({@link AdbcStatements}). */
    default boolean interruptedItself(AdbcException failure) {
        return false;
    }

    /** The SQL vocabulary's type of a column, null where it names none ({@link WireTypes}' table, by what Arrow says
     *  a column is in place of JDBC's type code). */
    default @com.legend.base.Nullable SqlType sqlType(ArrowField field) {
        if (field.dictionary() != null || field.extension() != null && field.kind() != ArrowField.Kind.BOOLEAN) {
            return null;
        }
        return switch (field.kind()) {
            case BOOLEAN -> SqlType.Scalar.BOOLEAN;
            case INTEGER -> field.width() == 64 ? SqlType.Scalar.BIGINT : SqlType.Scalar.INTEGER;
            case UNSIGNED -> field.width() == 64 ? null
                    : field.width() == 32 ? SqlType.Scalar.BIGINT : SqlType.Scalar.INTEGER;
            case FLOAT -> SqlType.Scalar.DOUBLE;
            case DECIMAL -> new SqlType.Decimal(field.precision(), Math.max(field.scale(), 0));
            case TEXT -> SqlType.Scalar.VARCHAR;
            case DATE -> SqlType.Scalar.DATE;
            case TIME -> SqlType.Scalar.TIME;
            case TIMESTAMP -> field.zone() == null ? SqlType.Scalar.TIMESTAMP : SqlType.Scalar.TIMESTAMPTZ;
            default -> null;
        };
    }

    /** A column as it reports itself. */
    default Statements.Reported reported(ArrowField field) {
        return new Statements.Reported(field.name(), typeName(field), sqlType(field), field.nullable());
    }

    /** {@code none} as a null of the kind its plan gives it, for a route whose database is told each parameter's type
     *  ({@link #bound}); a type no parameter's value is bound as is refused by name. */
    static ArrowValue typed(ArrowValue.None none) {
        return new ArrowValue.One(switch (none.planned()) {
            case "BIGINT", "INTEGER" -> ArrowValue.Type.INT64;
            case "DOUBLE" -> ArrowValue.Type.FLOAT64;
            case "DECIMAL" -> ArrowValue.Type.DECIMAL;
            case "BOOLEAN" -> ArrowValue.Type.BOOLEAN;
            case "VARCHAR" -> ArrowValue.Type.TEXT;
            case "DATE" -> ArrowValue.Type.DATE;
            case "TIMESTAMP" -> ArrowValue.Type.TIMESTAMP;
            default -> throw new com.legend.error.NotImplementedException("a null parameter of type " + none.planned()
                    + " through ADBC");
        }, null);
    }
}
