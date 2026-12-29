// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.sql.DialectCapability;
import com.legend.sql.SqlDdl;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * {@link DeployedViews} on Snowflake. Each statement stands by itself: a view or a function is put in place of the one
 * before it whole, with its grants ({@code CREATE OR REPLACE ... COPY GRANTS}), whatever its columns, and nothing undoes the
 * ones before it where a later one breaks. So all is asked before the first is made. What Snowflake has is held to what it
 * says of the same things made for the session alone: a function that takes each type once, and a view of every column that
 * the views would have. It says a function's types without their digits, so a change of those is none to it.
 */
final class SnowflakeDeployedViews extends DeployedViews {

    private static final String MARKED = "'\\\\(access point ([^ ]+), deployed by legend-lite\\\\)$'";

    SnowflakeDeployedViews(Snowflake dialect) {
        super(dialect);
    }

    @Override
    public String held(String name) {
        return name.toUpperCase(Locale.ROOT);
    }

    private String schema(String schema) {
        return dialect.storedName(schema, false);
    }

    private String views(String schema) {
        return "SHOW VIEWS IN SCHEMA " + schema(schema);
    }

    private String functions(String schema) {
        return "SHOW USER FUNCTIONS IN SCHEMA " + schema(schema);
    }

    /** {@code text}, for {@code schema}, as one statement: a request of several, as a page sends a deploy, takes no
     *  {@code ->>} between them. */
    private static String one(String text, String schema) {
        if (text.contains("$$")) {
            throw new DialectCapability("a name in the schema " + schema + " holds $$, which ends a text Snowflake runs"
                    + " as one");
        }
        return "EXECUTE IMMEDIATE $$ " + text + " $$";
    }

    /** The most that a {@code SHOW} lists of a schema, and says nothing of any beyond. */
    private static final int LISTED = 10_000;

    /** The state of Snowflake's refusal of a schema that is not there. */
    private static final String NOT_THERE = "EXCEPTION WHEN OTHER THEN IF (SQLSTATE <> '02000') THEN RAISE; END IF; ";

    /** {@inheritDoc} One text for each schema, of which one that is not there holds nothing. */
    @Override
    public List<RenderedStatement> asked(List<Made> made) {
        return schemas(made).stream().map(schema -> {
            List<Made> its = in(schema, made);
            List<Made> functions = its.stream().filter(m -> m.parameters() != null).toList();
            boolean views = functions.size() < its.size();
            String ofThese = "o.\"n\" IN (" + listed(its.stream().map(m -> held(m.name()))) + ")";
            return raising(() -> "DECLARE full EXCEPTION (-20001, " + literal("the schema " + held(schema) + " holds 10,000"
                    + " views or functions, and Snowflake lists no more at once: what is deployed there cannot be held to the"
                    + " model") + "); v VARCHAR; f VARCHAR; views INTEGER; functions INTEGER; most INTEGER; BEGIN BEGIN "
                    + views(schema) + "; v := SQLID; " + functions(schema) + "; f := SQLID; " + NOT_THERE + "RETURN NULL; END;"
                    + " SELECT COUNT_IF(o.\"k\" = 'view' AND " + ofThese + "), COUNT_IF(o.\"k\" = 'function' AND " + ofThese
                    + "), GREATEST(COUNT_IF(o.\"k\" = 'view'), COUNT_IF(o.\"k\" = 'function')) INTO :views, :functions, :most FROM "
                    + HELD + "; IF (most >= " + LISTED + ") THEN RAISE full; END IF; IF (views + functions > 0) THEN " + refused(
                            its(its), "SELECT m.\"which\" AS which, IFF(ENDSWITH(COALESCE(o.\"c\", ''), m.\"mark\"), "
                            + Wrong.KIND.place + ", " + Wrong.TAKEN.place + ") AS place FROM " + HELD + " JOIN (VALUES " + rows(its,
                                    m -> List.of(literal(held(m.name())), literal(m.kind()), literal(mark(m.path())))) + ") AS"
                            + " m(\"which\", \"n\", \"kind\", \"mark\") ON o.\"n\" = m.\"n\" WHERE NOT ENDSWITH(COALESCE(o.\"c\", ''),"
                            + " m.\"mark\") OR o.\"k\" <> m.\"kind\"", Wrong.TAKEN, Wrong.KIND) + "; END IF; "
                    + (views ? "IF (views > 0) THEN " + refused(its(its), renamed(schema, its)) + "; END IF; " : "")
                    + (functions.isEmpty() ? "" : "IF (functions > 0) THEN " + signatures(schema, functions) + refused(its(its),
                            others(its), Wrong.PARAMETERS) + "; END IF; ") + "END");
        }).toList();
    }

    /** What the two {@code SHOW}s answered, as {@code o}. */
    private static final String HELD = "(SELECT \"name\" AS \"n\", \"comment\" AS \"c\", 'view' AS \"k\" FROM"
            + " TABLE(RESULT_SCAN(:v)) UNION ALL SELECT \"name\", \"description\", 'function' FROM TABLE(RESULT_SCAN(:f))) AS o";

    private static List<Made> in(String schema, List<Made> made) {
        return made.stream().filter(m -> m.schema().equals(schema)).toList();
    }

    /** A row for each column of each of {@code its} that is {@code kept}, with what {@code facts} says of the column in a
     *  place. */
    private static String columns(List<Made> its, Predicate<Made> kept, BiFunction<Made, Integer, List<String>> facts) {
        return "(VALUES " + IntStream.range(0, its.size()).boxed().filter(i -> kept.test(its.get(i))).flatMap(i -> IntStream.range(
                0, its.get(i).text().answers().size()).mapToObj(c -> "(" + i + ", " + (c + 1) + ", " + String.join(", ",
                        facts.apply(its.get(i), c)) + ")")).collect(Collectors.joining(", ")) + ")";
    }

    /** Each column a view has under another name than the model's in its place, or beyond the model's last. */
    private String renamed(String schema, List<Made> its) {
        return "SELECT m.\"which\" AS which, c.ORDINAL_POSITION AS place FROM INFORMATION_SCHEMA.COLUMNS AS c JOIN (VALUES "
                + rows(its, m -> List.of(literal(held(m.name()))), m -> m.parameters() == null) + ") AS m(\"which\", \"n\") ON"
                + " c.TABLE_NAME = m.\"n\" LEFT JOIN " + columns(its, m -> m.parameters() == null, (m, c) -> List.of(literal(held(m
                        .text().answers().get(c))))) + " AS w(\"which\", \"place\", \"column\") ON w.\"which\" = m.\"which\" AND"
                + " w.\"place\" = c.ORDINAL_POSITION WHERE c.TABLE_SCHEMA = " + literal(held(schema))
                + " AND c.COLUMN_NAME IS DISTINCT FROM w.\"column\"";
    }

    /** The statements that hold in {@code types} how Snowflake says each type of {@code functions}, in {@link #types}' order,
     *  and in {@code has} each that is there, with its parameters and what it returns. */
    private String signatures(String schema, List<Made> functions) {
        String own = schema(schema) + ".\"LEGEND_LITE$TYPES\"";
        List<String> types = types(functions);
        String name = "\"name\" IN (" + listed(functions.stream().map(m -> held(m.name()))) + ")";
        String signature = "MAX(IFF(\"property\" = 'signature', \"value\", NULL))";
        return "CREATE OR REPLACE TEMPORARY FUNCTION " + own + "(" + IntStream.range(0, types.size()).mapToObj(i -> "P" + i + " "
                + types.get(i)).collect(Collectors.joining(", ")) + ") RETURNS BOOLEAN LANGUAGE SQL AS 'TRUE'; DESC FUNCTION " + own
                + "(" + String.join(", ", types) + "); LET types ARRAY; SELECT SPLIT(SUBSTR(" + signature + ", 2, LENGTH("
                + signature + ") - 2), ', ') INTO :types FROM TABLE(RESULT_SCAN(LAST_QUERY_ID())); LET has ARRAY :="
                + " ARRAY_CONSTRUCT(); LET found RESULTSET := (SELECT \"name\" AS n, SUBSTR(SPLIT_PART(\"arguments\", ' RETURN ', 1),"
                + " LENGTH(\"name\") + 1) AS takes FROM TABLE(RESULT_SCAN(:f)) WHERE " + name + "); LET each CURSOR FOR found; FOR r"
                + " IN each DO LET n VARCHAR := r.n; LET ask VARCHAR := " + literal("DESC FUNCTION " + schema(schema) + ".\"")
                + " || REPLACE(r.n, '\"', '\"\"') || '\"' || r.takes; EXECUTE IMMEDIATE :ask; SELECT ARRAY_APPEND(:has,"
                + " OBJECT_CONSTRUCT('n', :n, 'takes', " + signature + ", 'returns', MAX(IFF(\"property\" = 'returns', \"value\","
                + " NULL)))) INTO :has FROM TABLE(RESULT_SCAN(LAST_QUERY_ID())); END FOR; ";
    }

    /** Each type that a function of {@code functions} takes or returns, once. */
    private List<String> types(List<Made> functions) {
        return functions.stream().flatMap(m -> Stream.concat(Objects.requireNonNull(m.parameters()).stream().map(
                SqlDdl.Parameter::type), ((SqlDdl.CreateFunction) m.text()).returns().stream().map(SqlDdl.Returned::type)))
                .map(dialect::castTypeName).distinct().toList();
    }

    /** Each function of {@code its} that takes other parameters than the model's, and each column of one that does not come
     *  where the model's does in what Snowflake says it returns, once {@link #signatures} are sent. A column is found by the
     *  length of those before it, since a name may hold a comma. */
    private String others(List<Made> its) {
        List<String> types = types(its.stream().filter(m -> m.parameters() != null).toList());
        String said = " || ' ' || SPLIT_PART(:types[";
        String takes = "(VALUES " + IntStream.range(0, its.size()).boxed().filter(i -> its.get(i).parameters() != null).flatMap(i -> {
            List<SqlDdl.Parameter> parameters = Objects.requireNonNull(its.get(i).parameters());
            return IntStream.range(0, parameters.size()).mapToObj(p -> "(" + i + ", " + literal(held(its.get(i).name())) + ", " + p
                    + ", " + literal(held(parameters.get(p).name())) + ", " + types.indexOf(dialect.castTypeName(parameters.get(p)
                            .type())) + ")");
        }).collect(Collectors.joining(", ")) + ")";
        String returns = columns(its, m -> m.parameters() != null, (m, c) -> List.of(literal(held(m.name())), Integer.toString(m
                .text().answers().size()), literal(held(m.text().answers().get(c))), Integer.toString(types.indexOf(dialect
                        .castTypeName(((SqlDdl.CreateFunction) m.text()).returns().get(c).type())))));
        String has = "TABLE(FLATTEN(:has)) AS h";
        return "SELECT * FROM (SELECT t.\"which\" AS which, " + Wrong.PARAMETERS.place + " AS place FROM (SELECT \"which\", \"n\","
                + " '(' || LISTAGG(\"p\"" + said + "\"t\"]::VARCHAR, ' ', 2), ', ') WITHIN GROUP (ORDER BY \"place\") || ')' AS"
                + " \"takes\" FROM " + takes + " AS p(\"which\", \"n\", \"place\", \"p\", \"t\") GROUP BY \"which\", \"n\") AS t"
                + " JOIN " + has + " ON h.VALUE:n::VARCHAR = t.\"n\" WHERE h.VALUE:takes::VARCHAR <> t.\"takes\" UNION ALL SELECT"
                + " e.\"which\", CASE WHEN e.\"at\" > LENGTH(h.VALUE:returns::VARCHAR) THEN NULL WHEN SUBSTR(h.VALUE:returns::VARCHAR,"
                + " e.\"at\", LENGTH(e.\"e\") + 2) = e.\"e\" || ', ' THEN IFF(e.\"place\" = e.\"last\", e.\"place\" + 1, NULL) WHEN"
                + " SUBSTR(h.VALUE:returns::VARCHAR, e.\"at\") = e.\"e\" || ')' THEN NULL ELSE e.\"place\" END FROM (SELECT \"which\","
                + " \"n\", \"place\", \"last\", \"e\", " + ("TABLE (".length() + 1) + " + SUM(LENGTH(\"e\") + 2) OVER (PARTITION BY"
                + " \"which\" ORDER BY \"place\" ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) - LENGTH(\"e\") - 2 AS \"at\" FROM"
                + " (SELECT c.*, \"c\"" + said + "\"t\"]::VARCHAR, ' ', 2) AS \"e\" FROM " + returns + " AS c(\"which\","
                + " \"place\", \"n\", \"last\", \"c\", \"t\"))) AS e JOIN " + has + " ON h.VALUE:n::VARCHAR = e.\"n\") WHERE place IS"
                + " NOT NULL";
    }

    /** The most columns of the views that one view of the session's own has. */
    private static final int AT_ONCE = 500;

    /** {@inheritDoc} One text for each schema that has a view: where one is there, each view of the model's is read in one of
     *  the session's own, and the types Snowflake gives its columns are held to those of the view that is there. */
    @Override
    public List<RenderedStatement> typesAsked(List<Made> made) {
        return schemas(made).stream().filter(s -> in(s, made).stream().anyMatch(m -> m.parameters() == null)).map(schema -> {
            List<Made> its = in(schema, made);
            List<String> own = new ArrayList<>();
            List<String> read = new ArrayList<>();
            int columns = 0;
            for (int i = 0; i < its.size(); i++) {
                if (its.get(i).text() instanceof SqlDdl.CreateView view) {
                    int which = i;
                    if (columns > 0 && columns + view.columns().size() > AT_ONCE) {
                        own.add(String.join(" CROSS JOIN ", read));
                        read.clear();
                        columns = 0;
                    }
                    columns += view.columns().size();
                    read.add("(" + ((Snowflake) dialect).readBy(view) + ") AS \"" + i + "\"(" + IntStream.rangeClosed(1, view.columns()
                            .size()).mapToObj(c -> "\"" + which + " " + c + "\"").collect(Collectors.joining(", ")) + ")");
                }
            }
            own.add(String.join(" CROSS JOIN ", read));
            String name = "LEGEND_LITE$WOULD_BE_";
            String ours = "STARTSWITH(c.TABLE_NAME, " + literal(name) + ")";
            String type = Stream.of("CHARACTER_MAXIMUM_LENGTH", "NUMERIC_PRECISION", "NUMERIC_SCALE", "DATETIME_PRECISION").map(
                    t -> " || ' ' || COALESCE(c." + t + "::VARCHAR, '')").collect(Collectors.joining("", "c.DATA_TYPE", ""));
            return raising(() -> "BEGIN LET views INTEGER; " + views(schema) + "; SELECT COUNT(*) INTO :views FROM TABLE("
                    + "RESULT_SCAN(LAST_QUERY_ID())) WHERE \"name\" IN (" + listed(its.stream().map(m -> held(m.name()))) + ");"
                    + " IF (views > 0) THEN " + IntStream.range(0, own.size()).mapToObj(i -> "EXECUTE IMMEDIATE " + literal(
                            "CREATE OR REPLACE TEMPORARY VIEW " + schema(schema) + ".\"" + name + i + "\" AS SELECT * FROM "
                                    + own.get(i)) + "; ").collect(Collectors.joining()) + refused(its(its), "SELECT \"which\" AS"
                    + " which, \"place\" AS place FROM (SELECT IFF(" + ours + ", TRY_TO_NUMBER(SPLIT_PART(c.COLUMN_NAME, ' ', 1)),"
                    + " m.\"which\") AS \"which\", IFF(" + ours + ", TRY_TO_NUMBER(SPLIT_PART(c.COLUMN_NAME, ' ', 2)),"
                    + " c.ORDINAL_POSITION) AS \"place\", " + type + " AS \"type\" FROM INFORMATION_SCHEMA.COLUMNS AS c LEFT JOIN"
                    + " (VALUES " + rows(its, m -> List.of(literal(held(m.name()))), m -> m.parameters() == null) + ") AS"
                    + " m(\"which\", \"n\") ON c.TABLE_NAME = m.\"n\" WHERE c.TABLE_SCHEMA = " + literal(held(schema)) + " AND ("
                    + ours + " OR m.\"which\" IS NOT NULL)) GROUP BY \"which\", \"place\" HAVING MIN(\"type\") <> MAX(\"type\")")
                    + "; END IF; END");
        }).toList();
    }

    /** {@inheritDoc} Snowflake tells code that runs with its owner's rights a user only where the owning role may read
     *  the session. One text: a secure view that asks, owned as the ones about to be made and in the first one's schema,
     *  read and dropped, and only then the answer judged, so that a refusal leaves no view behind. A temporary one:
     *  each session's own, so two deploys at once do not read or drop each other's. */
    @Override
    public List<RenderedStatement> readerTold(List<Made> asking) {
        if (asking.isEmpty()) {
            return List.of();
        }
        String schema = asking.getFirst().schema();
        String probe = schema(schema) + ".\"LEGEND_LITE$READER\"";
        return List.of(dialect.collectingRaises(() -> new RenderedStatement(one("CREATE OR REPLACE SECURE TEMPORARY VIEW " + probe
                + " AS SELECT " + dialect.newWriter().expr(SqlExpr.Call.of(SqlFn.CURRENT_USER_FN), 0).text() + " AS \"WHO\""
                + " ->> SELECT \"WHO\" FROM " + probe + " ->> DROP VIEW " + probe + " ->> SELECT CASE WHEN \"WHO\" IS NULL THEN "
                + untold(asking) + " ELSE NULL END FROM $2", schema), List.of())));
    }

    @Override
    public List<RenderedStatement> making(Made made) {
        return List.of(sent(dialect.render(made.text())));
    }

    /** {@inheritDoc} What the schemas hold is asked with {@code SHOW}, since the catalog's own views take seconds to answer. One
     *  is not there where every access point of its product is another engine's to serve. */
    @Override
    public String answer(List<Made> made, List<Unmade> unmade, List<String> schemas, List<SqlDdl.CreateTable> tables) {
        java.util.function.UnaryOperator<String> column = c -> "\"" + c + "\"";
        List<String> rows = known(made, unmade, column);
        List<String> products = schemas.stream().map(this::held).distinct().toList();
        List<String> every = Stream.concat(products.stream(), tables.stream().map(this::heldSchema)).distinct().toList();
        StringBuilder text = new StringBuilder("BEGIN ");
        List<String> all = new ArrayList<>();
        for (int i = 0; i < every.size(); i++) {
            String its = "SELECT \"schema_name\" AS \"s\", \"name\" AS \"n\", ";
            if (i < products.size()) {
                text.append(shown("v" + i, "VIEWS", every.get(i))).append(shown("f" + i, "USER FUNCTIONS", every.get(i)));
                all.add(its + "\"comment\" AS \"c\", 'view' AS \"k\" FROM TABLE(RESULT_SCAN(:v" + i + "))");
                all.add(its + "\"description\" AS \"c\", 'function' AS \"k\" FROM TABLE(RESULT_SCAN(:f" + i + "))");
            }
            text.append(shown("t" + i, "TABLES", every.get(i)));
            all.add(its + "IFF(\"kind\" = 'TEMPORARY' OR \"is_external\" = 'Y' OR \"is_event\" = 'Y', 'no', NULL) AS \"c\", 'table'"
                    + " AS \"k\" FROM TABLE(RESULT_SCAN(:t" + i + "))");
        }
        if (all.isEmpty()) {
            all.add("SELECT '' AS \"s\", '' AS \"n\", '' AS \"c\", '' AS \"k\" WHERE FALSE");
        }
        String name = "o.\"s\" || '.' || o.\"n\"";
        String path = "REGEXP_SUBSTR(o.\"c\", " + MARKED + ", 1, 1, 'e', 1)";
        rows.add(row(rows.size(), path, name, "'left over ' || o.\"k\"", column) + " FROM o WHERE o.\"k\" <> 'table' AND " + path
                + " NOT IN (" + paths(made) + ")");
        rows.add(row(rows.size(), "NULL", name, literal(STRAY), column) + " FROM o WHERE o.\"k\" = 'table' AND o.\"c\" IS NULL AND "
                + name + " NOT IN (" + listed(tables.stream().map(this::heldName)) + ")");
        rows.add(row(rows.size(), "NULL", "o.\"s\"", "'holds 10,000 ' || o.\"k\" || 's or more, and Snowflake"
                + " lists no more at once: any others are not looked at'", column) + " FROM o WHERE o.\"of\" >= " + LISTED
                + " GROUP BY o.\"s\", o.\"k\"");
        return text + "LET answer RESULTSET := (WITH o AS (SELECT h.*, COUNT(*) OVER (PARTITION BY h.\"s\", h.\"k\") AS \"of\" FROM ("
                + String.join(" UNION ALL ", all) + ") AS h) SELECT a.\"" + ANSWER.get(0) + "\", a.\"" + ANSWER.get(1) + "\", a.\""
                + ANSWER.get(2) + "\" FROM (" + String.join(" UNION ALL ", rows) + ") AS a ORDER BY a.\"ord\", a.\"" + ANSWER.get(1)
                + "\"); RETURN TABLE(answer); END";
    }

    /** The statements that hold in {@code into} what {@code SHOW} lists of the {@code what} in {@code schema}, as the catalog
     *  holds its name: nothing where it is not there. */
    private String shown(String into, String what, String schema) {
        return "LET " + into + " VARCHAR; BEGIN SHOW " + what + " IN SCHEMA " + dialect.storedName(schema, true) + "; " + into
                + " := SQLID; " + NOT_THERE + "SELECT " + Stream.of("schema_name", "name", "comment", "description", "kind",
                        "is_external", "is_event").map(c -> "'' AS \"" + c + "\"").collect(Collectors.joining(", "))
                + " WHERE FALSE; " + into + " := SQLID; END; ";
    }
}
