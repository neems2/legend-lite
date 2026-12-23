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
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Snowflake's {@link BatchLanding}: the file is sent to a stage of the session's own and copied from there. */
final class SnowflakeBatchLanding extends TextsBatchLanding {

    private static final String DIGITS = "\"lite_digits\"";

    private static final String MAKE_DIGITS = "CREATE OR REPLACE TEMPORARY FUNCTION " + DIGITS + "(X DOUBLE) RETURNS VARCHAR"
            + " LANGUAGE JAVASCRIPT STRICT IMMUTABLE AS $$ " + DIGITS_IN_JAVASCRIPT + " $$";

    SnowflakeBatchLanding(Snowflake dialect) {
        super(dialect);
    }

    /** {@inheritDoc} None: a transaction that changes a table waits for another that has changed it to end. */
    @Override
    public List<String> locks(String ingest, List<SqlDdl.CreateTable> tables) {
        return List.of();
    }

    /** {@inheritDoc} A table of the session's own is in a schema too. */
    @Override
    public List<String> enters(SqlDdl.@Nullable CreateSchema schema) {
        return Stream.concat(super.enters(schema).stream(), Stream.of("USE SCHEMA " + (schema == null
                ? dialect.storedName(defaultSchema(), true) : dialect.storedName(schema.schema(), schema.quoted()))))
                .toList();
    }

    @Override
    public String defaultSchema() {
        return "PUBLIC";
    }

    /** {@inheritDoc} It refuses a name of more characters. */
    @Override
    public int longestName() {
        return 255;
    }

    /** {@inheritDoc} The table is described last, for {@link #columnsOf}: its catalog's view takes seconds to answer. */
    @Override
    public List<String> making(SqlDdl.CreateTable table, SqlDdl.CreateTable made, @Nullable OpenRows open) {
        return List.of(dialect.render(table), "DESC TABLE " + named(table));
    }

    /** {@inheritDoc} A table it keeps is the one the statement before described. */
    @Override
    String columnsOf(SqlDdl.CreateTable table) {
        if (!table.temporary()) {
            return "SELECT \"name\" AS name, \"type\" AS type FROM TABLE(RESULT_SCAN(LAST_QUERY_ID()))";
        }
        return "SELECT column1 AS name, column2 AS type, column3 AS place FROM VALUES " + IntStream.range(0,
                table.columns().size()).mapToObj(i -> {
                    SqlDdl.Column c = table.columns().get(i);
                    String name = c.declaredQuoted() ? c.name() : c.name().toUpperCase(Locale.ROOT);
                    return "(" + literal(name) + ", " + literal(described(c.type())) + ", " + (i + 1) + ")";
                }).collect(Collectors.joining(", "));
    }

    /** {@code type} as the database describes a column of it. */
    private static String described(SqlDdl.ColumnType type) {
        return switch (type) {
            case SqlDdl.ColumnType.Sized s -> "VARCHAR(" + s.size() + ")";
            case SqlDdl.ColumnType.Scaled s -> "NUMBER(" + s.precision() + "," + s.scale() + ")";
            case SqlDdl.ColumnType.Plain p -> switch (p.kind()) {
                case VARCHAR -> "VARCHAR(16777216)";
                case BIGINT, INTEGER, SMALLINT, TINYINT -> "NUMBER(38,0)";
                case FLOAT, DOUBLE, REAL -> "FLOAT";
                case BIT -> "BOOLEAN";
                case DATE -> "DATE";
                case TIMESTAMP -> "TIMESTAMP_NTZ(9)";
                case TIME, TIMESTAMP_NS, TIMESTAMP_FINEST, JSON, OTHER, DISTINCT, ARRAY, OBJECT ->
                        throw new IllegalStateException("no dataset has a column of the type " + p.kind());
            };
        };
    }

    /** {@inheritDoc} It has no list to ask: a conversion by a zone it has not is refused. */
    @Override
    public RenderedStatement known(List<String> zones) {
        return dialect.collectingRaises(() -> new RenderedStatement("EXECUTE IMMEDIATE " + literal("BEGIN " + zones.stream()
                .map(z -> "BEGIN SELECT " + inUtc("TIMESTAMP '2000-01-01 00:00:00'", literal(z)) + "; EXCEPTION WHEN OTHER"
                        + " THEN SELECT " + raise(RaiseKind.TIME_ZONE_NOT_KNOWN, z) + "; END; ").collect(Collectors.joining())
                + "RETURN NULL; END"), List.of()));
    }

    /** {@inheritDoc} The header is asked of the file's first line, and its rows are copied as texts: a copy that converts them
     *  would not count a line's values. */
    @Override
    public Staging staging(SqlDdl.CreateTable staged, @Nullable Digest digest, char delimiter, char quote,
            Map<String, Written> dates) {
        List<SqlDdl.Column> columns = staged.columns();
        String file = dialect.storedName(staged.table() + "_file", false);
        SqlDdl.CreateTable read = texts(staged);
        String format = "(TYPE = CSV COMPRESSION = GZIP FIELD_DELIMITER = " + literal(String.valueOf(delimiter))
                + " FIELD_OPTIONALLY_ENCLOSED_BY = " + literal(String.valueOf(quote)) + " ESCAPE_UNENCLOSED_FIELD = NONE"
                + " EMPTY_FIELD_AS_NULL = TRUE NULL_IF = ('') SKIP_BLANK_LINES = FALSE ERROR_ON_COLUMN_COUNT_MISMATCH = TRUE"
                + " SKIP_HEADER = ";
        Reading.FromTheSession reading = dialect.collectingSites(() -> {
            List<String> then = new ArrayList<>();
            then.add("SELECT CASE WHEN COUNT(CASE WHEN " + IntStream.range(0, columns.size()).mapToObj(i -> "$" + (i + 1)
                    + " = " + literal(columns.get(i).name())).collect(Collectors.joining(" AND ")) + " AND $"
                    + (columns.size() + 1) + " IS NULL THEN 1 END) = 1 THEN NULL ELSE " + raise(RaiseKind.FILE_HEADER_DIFFERS,
                            names(columns)) + " END FROM @" + file + " WHERE METADATA$FILE_ROW_NUMBER = 1");
            then.add("COPY INTO " + named(read) + " FROM @" + file + " FILE_FORMAT = " + format + "1) ON_ERROR = ABORT_STATEMENT");
            then.addAll(converting(named(read), staged, digest, dates));
            return new Reading.FromTheSession("@" + file, then, List.of());
        }, (made, sites) -> new Reading.FromTheSession(made.statement(), made.then(), sites));
        List<String> make = new ArrayList<>(List.of("CREATE TEMPORARY STAGE " + file + " FILE_FORMAT = " + format + "0)",
                dialect.render(read), dialect.render(values(staged, digest))));
        if (ofDoubles(digest)) {
            make.add(MAKE_DIGITS);
        }
        return new Staging(make, reading);
    }

    @Override
    String number(String text) {
        return "TRY_TO_NUMBER(" + text + ", 38, 0)";
    }

    @Override
    String line(List<String> texts) {
        return "ARRAY_TO_STRING(ARRAY_CONSTRUCT(" + String.join(", ", texts) + "), ',')";
    }

    @Override
    String asText(SqlDdl.Column c) {
        return switch (c.type()) {
            case SqlDdl.ColumnType.Plain p when p.kind() == SqlDdl.ColumnType.Kind.DATE ->
                    "TO_CHAR(" + name(c) + ", 'YYYY-MM-DD')";
            case SqlDdl.ColumnType.Plain p when p.kind() == SqlDdl.ColumnType.Kind.TIMESTAMP ->
                    "RTRIM(RTRIM(TO_CHAR(" + name(c) + ", 'YYYY-MM-DD HH24:MI:SS.FF6'), '0'), '.')";
            case SqlDdl.ColumnType.Plain p -> super.asText(c);
            case SqlDdl.ColumnType.Sized s -> super.asText(c);
            case SqlDdl.ColumnType.Scaled s -> super.asText(c);
        };
    }

    /** {@inheritDoc} By a function of the session's own ({@link #DIGITS}): its own formats write a double in fewer digits, or
     *  round one already rounded. */
    @Override
    String digits(String x) {
        return DIGITS + "(" + x + ")";
    }

    @Override
    String matches(String text, String pattern) {
        return "REGEXP_LIKE(" + text + ", " + literal(pattern) + ")";
    }

    /** {@inheritDoc} It reads an offset's minutes after a colon alone, and an offset of hours alone after some times only. */
    @Override
    String iso(String text, boolean day, boolean tells) {
        if (day) {
            return "TRY_TO_DATE(" + text + ", 'YYYY-MM-DD')";
        }
        if (!tells) {
            return "TRY_TO_TIMESTAMP_NTZ(" + text + ", 'AUTO')";
        }
        String hours = "REGEXP_REPLACE(" + text + ", '(:[0-9.]+[+-][0-9]{2})$', " + literal("\\1:00") + ")";
        String offset = "REGEXP_REPLACE(" + hours + ", '(:[0-9.]+[+-][0-9]{2})([0-9]{2})$', " + literal("\\1:\\2") + ")";
        return "CAST(CONVERT_TIMEZONE('UTC', TRY_TO_TIMESTAMP_TZ(" + offset + ", 'AUTO')) AS TIMESTAMP_NTZ)";
    }

    /** {@inheritDoc} It takes the first: the offset of a day later, where the clock then shows this time, tells the
     *  second. */
    @Override
    String inUtc(String value, String zone) {
        String first = "CONVERT_TIMEZONE(" + zone + ", 'UTC', " + value + ")";
        String later = "DATEADD(day, -1, CONVERT_TIMEZONE(" + zone + ", 'UTC', DATEADD(day, 1, " + value + ")))";
        return "CASE WHEN CONVERT_TIMEZONE('UTC', " + zone + ", " + later + ") = " + value + " THEN GREATEST(" + first + ", "
                + later + ") ELSE " + first + " END";
    }

    @Override
    String read(String text, List<Field> format) {
        return "TRY_TO_TIMESTAMP_NTZ(" + text + ", " + words(format) + ")";
    }

    @Override
    String written(String value, List<Field> format) {
        return "TO_CHAR(" + value + ", " + words(format) + ")";
    }

    @Override
    String withoutZeros(String number) {
        return "CAST(CAST(" + number + " AS INTEGER) AS VARCHAR)";
    }
}
