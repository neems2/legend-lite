// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;
import com.legend.sql.DateFmt;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** BigQuery's {@link BatchLanding}: the file is loaded into a table of the session's own, its header a row of it. */
final class BigQueryBatchLanding extends TextsBatchLanding {

    private static final String DIGITS = "`lite_digits`";

    BigQueryBatchLanding(BigQuery dialect) {
        super(dialect);
    }

    /** {@inheritDoc} None: of two transactions that change one table it refuses the second, which is sent again. */
    @Override
    public List<String> locks(String ingest, List<SqlDdl.CreateTable> tables) {
        return List.of();
    }

    /** {@inheritDoc} A session runs where its first statement does: a table of its own is made first, which is made where the
     *  connection's dataset is, whatever part of the world that is in. */
    @Override
    public List<String> enters(SqlDdl.@Nullable CreateSchema schema) {
        return Stream.concat(Stream.of("CREATE TEMP TABLE `__here` (`x` INT64)"), super.enters(schema).stream()).toList();
    }

    /** {@inheritDoc} One text ends its own transaction, whatever becomes of its program; one opened by a statement of its own
     *  would hold its tables until its session ends. */
    @Override
    public RenderedStatement whole(List<Function<SqlDialect, RenderedStatement>> changes) {
        return dialect.collectingRaises(() -> new RenderedStatement("BEGIN BEGIN TRANSACTION; " + changes.stream().map(c -> {
            RenderedStatement change = c.apply(dialect);
            if (!change.binds().isEmpty()) {
                throw new IllegalStateException("a batch's change binds a value: " + change.sql());
            }
            return change.sql().endsWith(";") ? change.sql() : change.sql() + ";";
        }).collect(Collectors.joining(" ")) + " COMMIT TRANSACTION; EXCEPTION WHEN ERROR THEN ROLLBACK TRANSACTION; RAISE; END;",
                List.of()));
    }

    @Override
    public @Nullable String defaultSchema() {
        return null;
    }

    /** {@inheritDoc} It refuses a column's name of more characters. */
    @Override
    public int longestName() {
        return 300;
    }

    /** {@inheritDoc} It has no list of a session's own tables, and writes a type as this dialect does: what such a table's
     *  columns are to be is said here, and it is not made. */
    @Override
    public List<String> making(SqlDdl.CreateTable table, SqlDdl.CreateTable made, @Nullable OpenRows open) {
        return List.of(dialect.render(table));
    }

    /** {@inheritDoc} A dataset may be made to hold one table whichever way its name is spelled. */
    @Override
    String columnsOf(SqlDdl.CreateTable table) {
        if (table.temporary()) {
            List<SqlDdl.Column> columns = table.columns();
            return "SELECT c.name, c.type, c.place FROM UNNEST([" + IntStream.range(0, columns.size()).mapToObj(i -> "STRUCT("
                    + literal(columns.get(i).name().toLowerCase(Locale.ROOT)) + " AS name, "
                    + literal(dialect.ddlType(columns.get(i).type())) + " AS type, " + (i + 1) + " AS place)")
                    .collect(Collectors.joining(", ")) + "]) AS c";
        }
        return "SELECT LOWER(column_name) AS name, data_type AS type, ordinal_position AS place FROM " + (table.schema() == null
                ? "" : dialect.storedName(table.schema(), table.quoting().schema()) + ".")
                + "INFORMATION_SCHEMA.COLUMNS WHERE LOWER(table_name) = LOWER(" + literal(table.table())
                + ") QUALIFY RANK() OVER (ORDER BY table_name = " + literal(table.table()) + " DESC) = 1";
    }

    @Override
    public RenderedStatement known(List<String> zones) {
        return dialect.collectingRaises(() -> new RenderedStatement("SELECT CASE" + zones.stream().map(z ->
                " WHEN SAFE.DATETIME(TIMESTAMP '2000-01-01 00:00:00+00', " + literal(z) + ") IS NULL THEN "
                        + raise(RaiseKind.TIME_ZONE_NOT_KNOWN, z)).collect(Collectors.joining()) + " ELSE NULL END", List.of()));
    }

    /** {@inheritDoc} A load tells no line's number: the header is the one row that is the columns' names. */
    @Override
    public Staging staging(SqlDdl.CreateTable staged, @Nullable Digest digest, char delimiter, char quote,
            Map<String, Written> dates) {
        List<SqlDdl.Column> columns = staged.columns();
        SqlDdl.CreateTable read = texts(staged);
        String header = columns.stream().map(c -> name(c) + " = " + literal(c.name())).collect(Collectors.joining(" AND "));
        Reading.FromTheSession reading = dialect.collectingSites(() -> {
            List<String> then = new ArrayList<>();
            then.add("SELECT CASE WHEN COUNTIF(" + header + ") = 1 THEN NULL ELSE " + raise(RaiseKind.FILE_HEADER_DIFFERS,
                    names(columns)) + " END FROM " + named(read));
            then.addAll(converting("(SELECT " + columns.stream().map(c -> "NULLIF(" + name(c) + ", '') AS " + name(c))
                    .collect(Collectors.joining(", ")) + " FROM " + named(read) + " WHERE NOT COALESCE(" + header + ", FALSE))",
                    staged, digest, dates));
            return new Reading.FromTheSession(read.table(), then, List.of());
        }, (made, sites) -> new Reading.FromTheSession(made.statement(), made.then(), sites));
        List<String> make = new ArrayList<>(List.of(dialect.render(read), dialect.render(values(staged, digest))));
        if (ofDoubles(digest)) {
            make.add("CREATE OR REPLACE TEMP FUNCTION " + DIGITS + "(X FLOAT64) RETURNS STRING LANGUAGE js AS "
                    + literal("if (X === null) return null; " + DIGITS_IN_JAVASCRIPT));
        }
        return new Staging(make, reading);
    }

    @Override
    String number(String text) {
        return "SAFE_CAST(" + text + " AS INT64)";
    }

    /** {@inheritDoc} A number of a scale is rounded to it here: a cast names no scale. One to a Boolean reads two words. */
    @Override
    String converted(String text, SqlDdl.ColumnType type) {
        String as = " AS " + unsized(dialect.ddlType(type)) + ")";
        if (type instanceof SqlDdl.ColumnType.Plain p && p.kind() == SqlDdl.ColumnType.Kind.BIT) {
            return "CASE WHEN " + among(text, TRUE) + " THEN TRUE WHEN " + among(text, FALSE)
                    + " THEN FALSE ELSE CAST(" + text + as + " END";
        }
        return type instanceof SqlDdl.ColumnType.Scaled s ? "CAST(ROUND(CAST(" + text + " AS BIGNUMERIC), " + s.scale() + ")" + as
                : "CAST(" + text + as;
    }

    private String among(String text, List<String> words) {
        return "LOWER(" + text + ") IN (" + words.stream().map(this::literal).collect(Collectors.joining(", ")) + ")";
    }

    /** {@inheritDoc} By way of a text: raised where a time is wanted, it is another error than its own. */
    @Override
    String raised(String raise, String type) {
        return "CAST(CAST(" + raise + " AS STRING) AS " + unsized(type) + ")";
    }

    /** {@code type} without the size a column has. */
    private static String unsized(String type) {
        int size = type.indexOf('(');
        return size < 0 ? type : type.substring(0, size);
    }

    @Override
    String md5(String text) {
        return "TO_HEX(MD5(" + text + "))";
    }

    @Override
    String line(List<String> texts) {
        return "ARRAY_TO_STRING([" + String.join(", ", texts) + "], ',', '')";
    }

    @Override
    String asText(SqlDdl.Column c) {
        return switch (c.type()) {
            case SqlDdl.ColumnType.Scaled s -> "FORMAT('%." + s.scale() + "f', " + name(c) + ")";
            case SqlDdl.ColumnType.Plain p when p.kind() == SqlDdl.ColumnType.Kind.TIMESTAMP -> "RTRIM(RTRIM(CAST(" + name(c)
                    + " AS STRING FORMAT 'YYYY-MM-DD HH24:MI:SS.FF6'), '0'), '.')";
            case SqlDdl.ColumnType.Plain p -> "CAST(" + name(c) + " AS STRING)";
            case SqlDdl.ColumnType.Sized s -> name(c);
        };
    }

    /** {@inheritDoc} By a function of the session's own: its own formats round a double's seventeenth digit wrongly. */
    @Override
    String digits(String x) {
        return DIGITS + "(" + x + ")";
    }

    @Override
    String matches(String text, String pattern) {
        return "REGEXP_CONTAINS(" + text + ", " + literal(pattern) + ")";
    }

    /** {@inheritDoc} It reads seconds always, six digits after them at most, and an offset's minutes after a colon alone. */
    @Override
    String iso(String text, boolean day, boolean tells) {
        if (day) {
            return "SAFE_CAST(" + text + " AS DATE)";
        }
        String told = replaced(replaced(text, "([ T][0-9]{2}:[0-9]{2})($|[Z+-])", "\\1:00\\2"), "([.][0-9]{6})0+", "\\1");
        return tells ? "DATETIME(SAFE_CAST(" + replaced(told, "([+-][0-9]{2})([0-9]{2})$", "\\1:\\2") + " AS TIMESTAMP))"
                : "SAFE_CAST(" + told + " AS DATETIME)";
    }

    private String replaced(String text, String pattern, String by) {
        return "REGEXP_REPLACE(" + text + ", " + literal(pattern) + ", " + literal(by) + ")";
    }

    /** {@inheritDoc} It takes the first: the offset of a day later, where the clock then shows this time, tells the
     *  second. */
    @Override
    String inUtc(String value, String zone) {
        String first = "DATETIME(SAFE.TIMESTAMP(" + value + ", " + zone + "))";
        String later = "SAFE.DATETIME_SUB(DATETIME(SAFE.TIMESTAMP(SAFE.DATETIME_ADD(" + value + ", INTERVAL 1 DAY), " + zone
                + ")), INTERVAL 1 DAY)";
        return "CASE WHEN DATETIME(SAFE.TIMESTAMP(" + later + "), " + zone + ") = " + value + " THEN GREATEST(" + first + ", "
                + later + ") ELSE " + first + " END";
    }

    /** {@inheritDoc} The half of the day it reads with points alone. */
    @Override
    String read(String text, List<Field> format) {
        boolean halves = format.stream().anyMatch(f -> f.part() == DateFmt.Part.AMPM);
        return "SAFE_CAST(" + (halves ? replaced(text, "(?i)([AP])M", "\\1.M.") : text) + " AS DATETIME FORMAT "
                + words(format, "A.M.") + ")";
    }

    @Override
    String written(String value, List<Field> format) {
        return "CAST(" + value + " AS STRING FORMAT " + words(format, "AM") + ")";
    }

    private String words(List<Field> format, String half) {
        return literal(format.stream().map(f -> f.part() instanceof DateFmt.Text t ? "\"" + t.s() + "\""
                : switch ((DateFmt.Part) f.part()) {
                    case YEAR4 -> "YYYY";
                    case MONTH2 -> "MM";
                    case MONTH_ABBREV -> "MON";
                    case MONTH_NAME -> "MONTH";
                    case DAY2 -> "DD";
                    case HOUR2 -> "HH24";
                    case HOUR12 -> "HH12";
                    case AMPM -> half;
                    case MIN2 -> "MI";
                    case SEC2 -> "SS";
                    case SUBSEC_MIN -> "FF3";
                    case SUBSEC_MICRO -> "FF6";
                    default -> throw new IllegalStateException("no file's format has the field " + f.part());
                }).collect(Collectors.joining()));
    }

    @Override
    String withoutZeros(String number) {
        return replaced(number, "^0", "");
    }
}
