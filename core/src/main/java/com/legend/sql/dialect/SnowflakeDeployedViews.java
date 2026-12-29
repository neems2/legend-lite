// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;
import com.legend.sql.DialectCapability;
import com.legend.sql.RaiseKind;
import com.legend.sql.SqlDdl;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * {@link DeployedViews} on Snowflake. Each statement stands by itself: a view or a function is put in place of the one
 * before it whole, with its grants ({@code CREATE OR REPLACE ... COPY GRANTS}), whatever its columns, and nothing undoes the
 * ones before it where a later one breaks. So all is asked before the first is made. What Snowflake has is held to what it
 * says of the same things made for the session alone: a function that takes each type once, and a view of every column that
 * the views would have.
 */
final class SnowflakeDeployedViews extends DeployedViews {

    private static final String MARKED = "'\\\\(access point ([^ ]+), deployed by legend-lite\\\\)$'";

    SnowflakeDeployedViews(Snowflake dialect) {
        super(dialect);
    }

    @Override
    public boolean ownersRights() {
        return true;
    }

    /** {@inheritDoc} By Snowflake's own numbers: its SQLSTATE of a function that is not there is a syntax error's. A reader of a
     *  view who may not use its database is told that their session has none. */
    @Override
    List<Refusal> refusals(com.legend.sql.SqlSource.Deployed read) {
        return List.of(new Refusal(RaiseKind.PRODUCT_NOT_FOUND, read.arguments().isEmpty() ? List.of("2003", "90105")
                : List.of("2143")));
    }

    @Override
    public String held(String name) {
        return name.toUpperCase(Locale.ROOT);
    }

    private String schema(String schema) {
        return dialect.storedName(schema, false);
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

    /** What each text here keeps. Its rows are read by cursors, since a query over what a {@code SHOW} answered costs more than
     *  the {@code SHOW}, and the catalog's own views take seconds. */
    private static final String KEPT = "ask VARCHAR; n INTEGER; ";

    /** The statements that ask {@code what}, an expression of a statement's text, and send {@code each} for each row of its
     *  answer, {@code row}, the {@code n}th. */
    private static String each(String what, String row, String each) {
        return "BEGIN ask := " + what + "; LET found RESULTSET := (EXECUTE IMMEDIATE :ask); LET held CURSOR FOR found; n := 0; FOR "
                + row + " IN held DO n := n + 1; " + each + "END FOR; END; ";
    }

    /** {@link #each} of the {@code what} that the schema whose name is the variable {@code at} holds, none where it is not
     *  there. */
    private static String shown(String what, String each) {
        return "BEGIN ask := 'SHOW " + what + " IN SCHEMA ' || at; LET found RESULTSET; n := 0; BEGIN found := (EXECUTE IMMEDIATE"
                + " :ask); EXCEPTION WHEN OTHER THEN IF (SQLSTATE <> '02000') THEN RAISE; END IF; n := -1; END; IF (n = 0) THEN LET"
                + " held CURSOR FOR found; FOR r IN held DO n := n + 1; " + each + "END FOR; END IF; END; ";
    }

    /** The loop over the arrays of {@code of}, a variable, each {@code its}. */
    private static String loop(String of, String each) {
        return "FOR i IN 0 TO ARRAY_SIZE(" + of + ") - 1 DO LET its ARRAY := " + of + "[i]; " + each + "END FOR; ";
    }

    private static String array(Stream<String> values) {
        return values.collect(Collectors.joining(", ", "[", "]"));
    }

    private String literals(List<String> names) {
        return array(names.stream().map(this::held).map(this::literal));
    }

    /** The statement that holds as what is wrong the {@code place} of the one {@code which}, where it is the first so far. */
    private static String wrong(String which, String place) {
        return "IF (" + place + " <> 0 AND " + which + " < which) THEN which := " + which + "; place := " + place + "; END IF; ";
    }

    /** The end of a text that held what is wrong: its refusal, where anything is. */
    private String judged(List<Made> made, Wrong... wrong) {
        return "IF (which < " + made.size() + ") THEN " + refused(its(made), "SELECT :which AS which, :place AS place", wrong)
                + "; END IF; END";
    }

    /** {@inheritDoc} One text for them all: a schema that is not there holds nothing, and what is there is described, a view
     *  or a function at a time, as the database itself says it. */
    @Override
    public List<RenderedStatement> asked(List<Made> made) {
        List<String> types = types(made);
        String facts = schemas(made).stream().map(schema -> literal(held(schema)) + ": {" + IntStream.range(0, made.size()).filter(
                i -> made.get(i).schema().equals(schema)).mapToObj(i -> literal(held(made.get(i).name())) + ": [" + i + ", "
                        + literal(made.get(i).kind()) + ", " + literal(mark(made.get(i).path())) + ", " + literals(made.get(i)
                                .text().answers()) + ", " + signature(made.get(i), types) + "]").collect(Collectors.joining(", "))
                + "}").collect(Collectors.joining(", ", "{", "}"));
        String full = "IF (n >= " + LISTED + ") THEN ask := 'DECLARE full EXCEPTION (-20001, ''the schema ' || s || ' holds 10,000"
                + " views or functions, and Snowflake lists no more at once: what is deployed there cannot be held to the model'');"
                + " BEGIN RAISE full; END'; EXECUTE IMMEDIATE :ask; END IF; ";
        return List.of(raising(() -> "DECLARE " + KEPT + "made OBJECT DEFAULT " + facts + "; schemas ARRAY DEFAULT"
                + " OBJECT_KEYS(made); types ARRAY; which INTEGER DEFAULT " + made.size() + "; place INTEGER DEFAULT 0; listed"
                + " INTEGER; BEGIN FOR i IN 0 TO ARRAY_SIZE(schemas) - 1 DO LET s VARCHAR := schemas[i]::VARCHAR; LET at VARCHAR"
                + " := '\"' || s || '\"'; " + shown("VIEWS", "listed := n; " + compared("comment", "view", described())
                        + "n := listed; ") + full
                + shown("USER FUNCTIONS", "listed := n; " + compared("description", "function", signed(types))
                        + "n := listed; ") + full
                + "END FOR; " + judged(made, Wrong.TAKEN, Wrong.KIND, Wrong.PARAMETERS)));
    }

    /** What is done with a row {@code r} of what a schema holds, where the model makes one of its name: {@code held} where it
     *  is lite's own and of the model's {@code kind}, which holds in {@code p} what is wrong. */
    private static String compared(String comment, String kind, String held) {
        return "LET m VARIANT := GET(GET(made, s), r.\"name\"); IF (m IS NOT NULL) THEN LET p INTEGER := 0; LET columns ARRAY :="
                + " m[3]; IF (NOT ENDSWITH(COALESCE(r.\"" + comment + "\", ''), m[2]::VARCHAR)) THEN p := " + Wrong.TAKEN.place
                + "; ELSEIF (m[1]::VARCHAR <> '" + kind + "') THEN p := " + Wrong.KIND.place + "; ELSE " + held + "END IF; "
                + wrong("m[0]::INTEGER", "p") + "END IF; ";
    }

    /** Holds in {@code p} the first column of the view {@code r} that has another name than the model's in its place, or comes
     *  after the model's last. */
    private static String described() {
        return each("'DESC VIEW ' || at || '.\"' || r.\"name\" || '\"'", "c", "IF (p = 0 AND NOT COALESCE(columns[n - 1]::VARCHAR ="
                + " c.\"name\", FALSE)) THEN p := n; END IF; ");
    }

    /** Each type that a function of {@code made} takes or returns, once. */
    private List<String> types(List<Made> made) {
        return made.stream().filter(m -> m.text() instanceof SqlDdl.CreateFunction).flatMap(m -> {
            SqlDdl.CreateFunction f = (SqlDdl.CreateFunction) m.text();
            return Stream.concat(f.parameters().stream().map(SqlDdl.Parameter::type), f.returns().stream().map(
                    SqlDdl.Returned::type));
        }).map(dialect::castTypeName).distinct().toList();
    }

    /** What a function of the model's takes, its parameters' names, then the place of each one's type in {@code types}, and
     *  then of each column's. */
    private String signature(Made made, List<String> types) {
        if (!(made.text() instanceof SqlDdl.CreateFunction f)) {
            return "[]";
        }
        return "[" + literals(f.parameters().stream().map(SqlDdl.Parameter::name).toList()) + ", " + array(Stream.concat(f
                .parameters().stream().map(SqlDdl.Parameter::type), f.returns().stream().map(SqlDdl.Returned::type)).map(t ->
                        Integer.toString(types.indexOf(dialect.castTypeName(t))))) + "]";
    }

    /** Holds in {@code p} whether the function {@code r} takes other parameters than the model's, or else the first column that
     *  does not come where the model's does in what it returns. Both are read in the text that Snowflake would make it by, which
     *  alone says how many digits a number has. A column is found by the length of those before it, since a name may hold a
     *  comma. How Snowflake writes each type is asked once, of a function of the session's own. */
    private static String signed(List<String> types) {
        String own = " || at || '.\"LEGEND_LITE$TYPES\"(";
        // the text after a function's name, which comes first
        String said = "written := SUBSTR(d.\"written\", POSITION(named, d.\"written\") + LENGTH(named)); ";
        return "LET written VARCHAR; LET named VARCHAR := '\"LEGEND_LITE$TYPES\"('; IF (types IS NULL) THEN ask := 'CREATE OR"
                + " REPLACE TEMPORARY FUNCTION '" + own + IntStream.range(0, types.size()).mapToObj(i -> "P" + i + " " + types.get(
                        i)).collect(Collectors.joining(", ")) + ") RETURNS BOOLEAN LANGUAGE SQL AS ''TRUE'''; EXECUTE IMMEDIATE"
                + " :ask; " + each(writtenOf("''" + own + String.join(", ", types) + ")'"), "d", said)
                + "types := SPLIT(SPLIT_PART(written, ')' || CHR(10), 1), ', '); END IF; named := '\"' || r.\"name\" || '\"('; "
                + each(writtenOf("at || '.\"' || r.\"name\" || '\"' || SUBSTR(SPLIT_PART(r.\"arguments\", ' RETURN ', 1),"
                        + " LENGTH(r.\"name\") + 1)"), "d", said)
                + "LET names ARRAY := m[4][0]; LET its ARRAY := m[4][1]; LET would VARCHAR := '';"
                + " FOR k IN 0 TO ARRAY_SIZE(names) - 1 DO would := would || IFF(k = 0, '', ', ') || " + typed("names[k]", "k")
                + "; END FOR; would := would || ')' || CHR(10) || 'RETURNS TABLE ('; IF (NOT STARTSWITH(written, would)) THEN p := "
                + Wrong.PARAMETERS.place + "; END IF; LET from_ INTEGER := LENGTH(would) + 1; LET more BOOLEAN := TRUE;"
                + " FOR k IN 1 TO ARRAY_SIZE(columns) DO IF (p = 0 AND more) THEN would := " + typed("columns[k - 1]",
                        "ARRAY_SIZE(names) + k - 1") + "; LET next_ VARCHAR := SUBSTR(written, from_ + LENGTH(would), 2);"
                + " IF (SUBSTR(written, from_, LENGTH(would)) <> would OR next_ NOT IN (', ', ')' || CHR(10))) THEN p := k;"
                + " ELSEIF (next_ = ', ') THEN from_ := from_ + LENGTH(would) + 2; p := IFF(k = ARRAY_SIZE(columns), k + 1, 0);"
                + " ELSE more := FALSE; END IF; END IF; END FOR; ";
    }

    /** The question of the text that would make {@code function}, an expression of its name and its parameters' types. */
    private static String writtenOf(String function) {
        return "'SELECT GET_DDL(''FUNCTION'', ''' || REPLACE(" + function + ", '''', '''''') || ''') AS \"written\"'";
    }

    /** A parameter or a column as that text has it: {@code name}, and the type that is the {@code k}th in {@code its}. */
    private static String typed(String name, String k) {
        return "'\"' || " + name + "::VARCHAR || '\" ' || SPLIT_PART(types[its[" + k + "]::INTEGER]::VARCHAR, ' ', 2)";
    }

    /** The most columns of the views that one view of the session's own has. */
    private static final int AT_ONCE = 500;

    /** {@inheritDoc} One text for them all: where a view of one is there, each view of the model's is read in one of the
     *  session's own, made beside it, and the types Snowflake gives its columns are held to those of the view that is there. */
    @Override
    public List<RenderedStatement> typesAsked(List<Made> made, List<WillBe> tables) {
        List<Made> views = made.stream().filter(m -> m.parameters() == null).toList();
        if (views.isEmpty()) {
            return List.of();
        }
        List<String> own = new ArrayList<>();
        List<String> read = new ArrayList<>();
        int columns = 0;
        for (int i = 0; i < views.size(); i++) {
            SqlDdl.CreateView view = (SqlDdl.CreateView) views.get(i).text();
            int which = i;
            if (columns > 0 && columns + view.columns().size() > AT_ONCE) {
                own.add(String.join(" CROSS JOIN ", read));
                read.clear();
                columns = 0;
            }
            columns += view.columns().size();
            read.add("(" + asTheyWillBe(tables, () -> ((Snowflake) dialect).readBy(view)) + ") AS \"" + i + "\"(" + IntStream.rangeClosed(1, view.columns()
                    .size()).mapToObj(c -> "\"" + which + " " + c + "\"").collect(Collectors.joining(", ")) + ")");
        }
        own.add(String.join(" CROSS JOIN ", read));
        String name = ".\"LEGEND_LITE$WOULD_BE_";
        String facts = schemas(views).stream().map(s -> "[" + literal(held(s)) + ", {" + IntStream.range(0, views.size()).filter(
                i -> views.get(i).schema().equals(s)).mapToObj(i -> literal(held(views.get(i).name())) + ": " + i).collect(
                        Collectors.joining(", ")) + "}]").collect(Collectors.joining(", ", "[", "]"));
        String held = "LET w VARCHAR := SPLIT_PART(c.\"name\", ' ', 1); LET k INTEGER := SPLIT_PART(c.\"name\", ' ', 2)::INTEGER;"
                + " LET p INTEGER := IFF(GET(has, w)[k - 1]::VARCHAR <> c.\"type\", k, 0); " + wrong("w::INTEGER", "p");
        return List.of(raising(() -> "DECLARE " + KEPT + "made ARRAY DEFAULT " + facts + "; has OBJECT DEFAULT {}; beside VARCHAR; which INTEGER"
                + " DEFAULT " + views.size() + "; place INTEGER DEFAULT 0; BEGIN " + loop("made", "LET at VARCHAR := '\"'"
                        + " || its[0]::VARCHAR || '\"'; " + shown("VIEWS", "LET listed INTEGER := n; LET w VARCHAR :="
                                + " GET(its[1], r.\"name\")::VARCHAR; IF (w IS NOT NULL) THEN LET types ARRAY := []; " + each(
                                        "'DESC VIEW ' || at || '.\"' || r.\"name\" || '\"'", "c",
                                        "types := ARRAY_APPEND(types, c.\"type\"); ")
                                + "has := OBJECT_INSERT(has, w, types); beside := at; END IF; n := listed; "))
                + "IF (ARRAY_SIZE(OBJECT_KEYS(has)) > 0) THEN " + IntStream.range(0, own.size()).mapToObj(i -> "ask := 'CREATE OR"
                        + " REPLACE TEMPORARY VIEW ' || beside || " + literal(name + i + "\" AS SELECT * FROM " + own.get(i))
                        + "; EXECUTE IMMEDIATE :ask; " + each("'DESC VIEW ' || beside || " + literal(name + i + "\""), "c", held))
                        .collect(Collectors.joining())
                + "END IF; " + judged(views)));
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
    String dropped(Made made, @Nullable String called) {
        return "DROP FUNCTION " + (called == null ? named(made) + "(<the types of the parameters it has there>)" : called);
    }

    @Override
    public List<RenderedStatement> making(Made made) {
        return List.of(sent(dialect.render(made.text())));
    }

    /** {@inheritDoc} A schema is not there where every access point of its product is another engine's to serve. */
    @Override
    public String answer(List<Made> made, List<Unmade> unmade, List<Behind> behind, List<String> schemas,
            List<SqlDdl.CreateTable> tables) {
        java.util.function.UnaryOperator<String> column = c -> "\"" + c + "\"";
        List<String> rows = known(made, unmade, behind, column);
        List<String> products = schemas.stream().map(this::held).distinct().toList();
        List<String> every = Stream.concat(products.stream(), tables.stream().map(this::heldSchema)).distinct().toList();
        String path = "LET path VARCHAR := REGEXP_SUBSTR(r.\"%s\", " + MARKED + ", 1, 1, 'e', 1); IF (path IS NOT NULL AND NOT"
                + " ARRAY_CONTAINS(path::VARIANT, paths)) THEN others := ARRAY_APPEND(others, [0, path, s || '.' || r.\"name\","
                + " 'left over %s']); END IF; ";
        String full = "IF (n >= " + LISTED + ") THEN others := ARRAY_APPEND(others, [2, NULL, s, 'holds 10,000 %s or more, and"
                + " Snowflake lists no more at once: any others are not looked at']); END IF; ";
        rows.add("SELECT " + rows.size() + " + o.VALUE[0]::INTEGER AS \"ord\", o.VALUE[1]::VARCHAR AS \"" + ANSWER.get(0)
                + "\", o.VALUE[2]::VARCHAR AS \"" + ANSWER.get(1) + "\", o.VALUE[3]::VARCHAR AS \"" + ANSWER.get(2)
                + "\" FROM TABLE(FLATTEN(:others)) AS o");
        return "DECLARE " + KEPT + "every ARRAY DEFAULT " + array(IntStream.range(0, every.size()).mapToObj(i -> "[" + literal(
                every.get(i)) + ", " + literal(dialect.storedName(every.get(i), true)) + ", " + (i < products.size()) + "]"))
                + "; paths ARRAY DEFAULT " + array(made.stream().map(m -> literal(m.path()))) + "; tables ARRAY DEFAULT " + array(
                        tables.stream().map(this::heldName).distinct().map(this::literal)) + "; others ARRAY DEFAULT []; BEGIN "
                + loop("every", "LET s VARCHAR := its[0]::VARCHAR; LET at VARCHAR := its[1]::VARCHAR; IF"
                        + " (its[2]::BOOLEAN) THEN " + shown("VIEWS", path.formatted("comment", "view")) + full.formatted("views")
                        + shown("USER FUNCTIONS", path.formatted("description", "function")) + full.formatted("functions")
                        + "END IF; " + shown("TABLES", "IF (r.\"kind\" <> 'TEMPORARY' AND r.\"is_external\" = 'N' AND r.\"is_event\""
                                + " = 'N' AND NOT ARRAY_CONTAINS((s || '.' || r.\"name\")::VARIANT, tables)) THEN others :="
                                + " ARRAY_APPEND(others, [1, NULL, s || '.' || r.\"name\", " + literal(STRAY) + "]); END IF; ")
                        + full.formatted("tables"))
                + "LET answer RESULTSET := (SELECT a.\"" + ANSWER.get(0) + "\", a.\"" + ANSWER.get(1) + "\", a.\"" + ANSWER.get(2)
                + "\" FROM (" + String.join(" UNION ALL ", rows) + ") AS a ORDER BY a.\"ord\", a.\"" + ANSWER.get(1)
                + "\"); RETURN TABLE(answer); END";
    }
}
