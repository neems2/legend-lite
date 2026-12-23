// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;
import com.legend.sql.DateFmt;
import com.legend.sql.NameQuoting;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A {@link BatchLanding} whose file is read as texts, each then converted by a statement: its database's own reader would
 *  convert them its own way, and keeps nothing of a key. */
abstract class TextsBatchLanding extends BatchLanding {

    /** What a function in JavaScript answers for a double {@code X}, as {@link #digits} has it. JavaScript rounds a tie away
     *  from zero, where the other databases round it to the even digit. */
    static final String DIGITS_IN_JAVASCRIPT = "var x = X + 0; if (!isFinite(x)) return isNaN(x) ? 'nan' : x > 0 ? 'inf' :"
            + " '-inf'; var s = x.toExponential(16), all = x.toExponential(100), n = s.indexOf('e') - 1, e = s.slice(n + 2);"
            + " if (/^50*e/.test(all.slice(n + 1)) && '02468'.includes(all[n])) s = all.slice(0, n + 1) + 'e' + e;"
            + " return e.length < 3 ? s.slice(0, n + 3) + '0' + e[1] : s;";

    private static final List<SqlDdl.ColumnType.Kind> FLOATING = List.of(SqlDdl.ColumnType.Kind.FLOAT,
            SqlDdl.ColumnType.Kind.DOUBLE, SqlDdl.ColumnType.Kind.REAL);

    TextsBatchLanding(AnsiSqlRenderer dialect) {
        super(dialect);
    }

    /** {@inheritDoc} No: its session is its own. */
    @Override
    public final boolean dropsItsOwn() {
        return false;
    }

    /** {@inheritDoc} No: it writes a type one way. */
    @Override
    public final boolean comparesTwoTables() {
        return false;
    }

    /** The table of the session's own that {@code staged}'s file is read into: its columns, each a text. */
    static SqlDdl.CreateTable texts(SqlDdl.CreateTable staged) {
        return new SqlDdl.CreateTable(null, staged.table() + "_read", NameQuoting.BARE, staged.columns().stream().map(c ->
                column(c, new SqlDdl.ColumnType.Plain(SqlDdl.ColumnType.Kind.VARCHAR), false)).toList(), true);
    }

    /** {@code staged} as it is made, with {@code digest}'s column where there is one. */
    static SqlDdl.CreateTable values(SqlDdl.CreateTable staged, @Nullable Digest digest) {
        return new SqlDdl.CreateTable(null, staged.table(), staged.quoting(), Stream.concat(staged.columns().stream(),
                digest == null ? Stream.of() : Stream.of(digest.column())).map(c -> column(c, c.type(), c.primaryKey()
                        || c.notNull())).toList(), true);
    }

    /** A column of the session's own, its name's case kept. */
    private static SqlDdl.Column column(SqlDdl.Column c, SqlDdl.ColumnType type, boolean notNull) {
        return new SqlDdl.Column(c.name(), true, type, notNull, false);
    }

    /** Whether {@code digest} is of a double, which {@link #digits} writes. */
    static boolean ofDoubles(@Nullable Digest digest) {
        return digest != null && digest.of().stream().anyMatch(c -> c.type() instanceof SqlDdl.ColumnType.Plain p
                && FLOATING.contains(p.kind()));
    }

    /** What makes of {@code texts}, rows of {@code staged}'s columns as texts, an empty one NULL, the rows of
     *  {@code staged}: each value converted, or its file refused, and no two rows of one key. */
    final List<String> converting(String texts, SqlDdl.CreateTable staged, @Nullable Digest digest,
            Map<String, Written> dates) {
        List<String> then = new ArrayList<>();
        then.add("INSERT INTO " + named(staged) + " SELECT __v.*" + (digest == null ? "" : ", " + md5(digest.of()))
                + " FROM (SELECT " + staged.columns().stream().map(c -> value(c, dates) + " AS " + name(c))
                        .collect(Collectors.joining(", ")) + " FROM " + texts + ") __v");
        List<SqlDdl.Column> key = staged.columns().stream().filter(SqlDdl.Column::primaryKey).toList();
        if (!key.isEmpty()) {
            then.add("SELECT CASE WHEN EXISTS (SELECT 1 FROM " + named(staged) + " GROUP BY " + key.stream().map(this::name)
                    .collect(Collectors.joining(", ")) + " HAVING COUNT(*) > 1) THEN " + raise(RaiseKind.FILE_KEY_TWICE,
                            names(key)) + " END");
        }
        return then;
    }

    static String names(List<SqlDdl.Column> columns) {
        return columns.stream().map(SqlDdl.Column::name).collect(Collectors.joining(", "));
    }

    /** A staged column's value. Of one that has none and must, the database does not always say which column it is. */
    private String value(SqlDdl.Column c, Map<String, Written> dates) {
        String value = typed(c, dates);
        return c.primaryKey() || c.notNull() ? either(name(c) + " IS NOT NULL", value, c, RaiseKind.FILE_VALUE_MISSING)
                : value;
    }

    private String typed(SqlDdl.Column c, Map<String, Written> dates) {
        String value = fromText(c, dates);
        if (value != null) {
            return value;
        }
        return switch (c.type()) {
            case SqlDdl.ColumnType.Plain p -> switch (p.kind()) {
                case BIGINT -> whole(c, Long.MIN_VALUE, Long.MAX_VALUE);
                case INTEGER -> whole(c, Integer.MIN_VALUE, Integer.MAX_VALUE);
                case SMALLINT -> whole(c, Short.MIN_VALUE, Short.MAX_VALUE);
                case TINYINT -> whole(c, Byte.MIN_VALUE, Byte.MAX_VALUE);
                case VARCHAR -> name(c);
                case FLOAT, DOUBLE, REAL, BIT, DATE, TIMESTAMP, TIME, TIMESTAMP_NS, TIMESTAMP_FINEST, JSON, OTHER, DISTINCT,
                        ARRAY, OBJECT -> converted(name(c), c.type());
            };
            case SqlDdl.ColumnType.Sized s -> converted(name(c), s);
            case SqlDdl.ColumnType.Scaled s -> converted(name(c), s);
        };
    }

    private String whole(SqlDdl.Column c, long least, long most) {
        String number = number(name(c));
        return either(name(c) + " IS NULL OR " + matches(name(c), "^[+-]?[0-9]+$") + " AND " + number + " BETWEEN " + least
                + " AND " + most, number, c, RaiseKind.FILE_NUMBER_NOT_WHOLE);
    }

    /** {@code text}, digits alone after a sign, as a whole number: NULL where it is past any column's. */
    abstract String number(String text);

    /** {@code text} converted to {@code type} by the database. */
    String converted(String text, SqlDdl.ColumnType type) {
        return "CAST(" + text + " AS " + dialect.ddlType(type) + ")";
    }

    /** {@inheritDoc} It writes every number with its leading zeros: one without is written by itself. */
    @Override
    final String write(String value, List<Field> format) {
        List<String> parts = new ArrayList<>();
        List<Field> run = new ArrayList<>();
        for (Field f : format) {
            if (f.bare()) {
                write(value, run, parts);
                parts.add(withoutZeros(written(value, List.of(f))));
            } else {
                run.add(f);
            }
        }
        write(value, run, parts);
        return "(" + String.join(" || ", parts) + ")";
    }

    private void write(String value, List<Field> run, List<String> parts) {
        if (!run.isEmpty()) {
            parts.add(run.stream().allMatch(f -> f.part() instanceof DateFmt.Text) ? literal(run.stream().map(f ->
                    ((DateFmt.Text) f.part()).s()).collect(Collectors.joining())) : written(value, run));
            run.clear();
        }
    }

    /** {@code value} written by {@code format}, each number with its leading zeros. */
    abstract String written(String value, List<Field> format);

    /** {@code number}, the text of one, without its leading zeros. */
    abstract String withoutZeros(String number);

    /** {@inheritDoc} The same: it reads one with or without them. */
    @Override
    final String bare(String word) {
        return word;
    }
}
