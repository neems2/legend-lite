package com.legend.duckdb.check;

import com.legend.json.Json;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * WHAT A READER MAY RUN on a DuckDB that several people share (the warehouse's, and lite's server's one DuckDB): one SELECT, and everything it names from a FROM
 * clause (a table, a view, a table function) or calls (a macro someone deployed) granted to the
 * reader or one of its roles. Allows or denies; never rewrites (docs/SERVER_PROGRAM_2026_09_26.md §3).
 *
 * <p>The database is locked down first (no files, URLs, ATTACH, COPY, extensions), so this check stays small. It reads DuckDB's own parse ({@code json_serialize_sql},
 * which refuses anything but SELECT) and walks it:
 *
 * <ul>
 *   <li>a table or view: granted; an unqualified name inside a CTE's scope is that CTE, scoped as
 *       DuckDB binds it: a CTE's own body does not see its name, but for a recursive CTE's recursive
 *       term (its anchor does not: there the name is whatever it names outside);</li>
 *   <li>a table function: granted, or a harmless generator ({@code range}, {@code generate_series},
 *       {@code unnest}); {@code query} and {@code query_table} never (they reach a table named only
 *       in a string, which no parse shows);</li>
 *   <li>a function call: one of DuckDB's own, but for those {@link #DENIED_FUNCTIONS} names;
 *       anything else (a deployed macro) must be granted. DuckDB's own functions are reviewed whenever
 *       DuckDB changes: ReaderFunctionsTest holds the list a review admitted, and fails on any other;</li>
 *   <li>what a deployed function is given: values ({@link #VALUES}), never a column, but where the function only
 *       computes;</li>
 *   <li>only structural pieces this check knows: anything else ({@code SHOW}, a new kind in a later
 *       DuckDB) is denied, never passed.</li>
 * </ul>
 */
public final class ReaderCheck {

    /** A statement a reader may not run: why. */
    public static final class Denied extends Exception {
        public final boolean parse;

        Denied(String message, boolean parse) {
            super(message);
            this.parse = parse;
        }
    }

    /** The table functions a reader calls with no grant: they read nothing but their arguments. */
    public static final Set<String> GENERATORS = Set.of("range", "generate_series", "unnest");
    private static final Set<String> NEVER = Set.of("query", "query_table");
    /** The table functions of DuckDB's own that read a file: a load reads the file it was sent with one, its rows,
     *  its bytes or what a Parquet file says its columns are. */
    private static final Set<String> FILE_READERS = Set.of("read_csv", "read_parquet", "read_json", "read_avro",
            "read_blob", "parquet_schema");
    /** Whether {@code name}, written with no schema, is a table function that the check takes for DuckDB's own. A
     *  function that someone makes where a bare name is looked up first would be called in its place. */
    static boolean ownTableFunction(String name) {
        return GENERATORS.contains(name) || NEVER.contains(name) || FILE_READERS.contains(name);
    }

    /** The schema that a statement names a temporary table of its connection's own by. */
    private static final String TEMPORARY = "temp";
    /**
     * DuckDB's own functions a reader may not call, though they need no grant: those with an effect beyond the
     * reader's own statement (a sequence's value, the random seed, a pause, the log) and those that read what the
     * reader was not granted, named in their arguments (a setting, a table's index). DuckDB 2.0.1 added
     * {@code setval} and {@code index_key} (2026-12-20, #405); ReaderFunctionsTest holds the review.
     *
     * <p>Among them, DuckDB's own macros that read a relation: the check sees a macro's name, never its body, so what
     * its body reads is never checked against the reader's grants. Four read a catalog table function a reader would
     * need a grant to name, by a number or a name in their arguments: {@code pg_get_viewdef} a view's text
     * ({@code duckdb_views}), {@code pg_get_constraintdef} a constraint's ({@code duckdb_constraints}),
     * {@code format_type} a type's name ({@code duckdb_types}) and {@code get_block_size} a database's block size,
     * so whether it is attached ({@code pragma_database_size}). DuckDB 1.5.5 had all four, admitted until #405's
     * audit 4 (2026-12-20); ReaderFunctionsTest fails on any macro of DuckDB's that reads a relation and is not here.
     *
     * <p>And three that tell what DuckDB knows beyond the reader's rows: {@code stats} and {@code bitstring_agg} a
     * column's smallest and largest value over the whole table behind a view, and {@code json_serialize_plan} the plan
     * of a query given as text, which names the columns of any table and shows whether a condition on them can hold.
     */
    public static final Set<String> DENIED_FUNCTIONS = Set.of(
            "sleep_ms", "pg_sleep", "nextval", "currval", "setval", "setseed", "current_setting", "write_log",
            "index_key", "pg_get_viewdef", "pg_get_constraintdef", "format_type", "get_block_size", "stats",
            "bitstring_agg", "json_serialize_plan");
    /**
     * The kinds of expression ({@code "class"}) a value given to a deployed function may be made of: constants, the
     * statement's parameters, and what is computed from them. DuckDB writes what a function is given into the function's
     * own text, so a column named there is one of the function's own tables', of the rows it hides too.
     */
    private static final Set<String> VALUES = Set.of(
            "CONSTANT", "PARAMETER", "CAST", "FUNCTION", "OPERATOR", "COMPARISON", "CONJUNCTION", "BETWEEN", "CASE");
    /**
     * The kinds (a {@code "type"} outside an expression) a reader's SELECT may contain: query nodes,
     * table references, modifiers, sort directions and type details. Anything else is denied.
     */
    private static final Set<String> STRUCTURE = Set.of(
            "SELECT_NODE", "SET_OPERATION_NODE", "RECURSIVE_CTE_NODE", "CTE_NODE",
            "BASE_TABLE", "JOIN", "SUBQUERY", "TABLE_FUNCTION", "EMPTY", "EXPRESSION_LIST", "PIVOT", "SHOW_REF",
            // a LIMIT n% is LEGACY_LIMIT_PERCENT_MODIFIER: DuckDB 2.0.1's name for 1.5's LIMIT_PERCENT_MODIFIER, which it
            // writes because the database keeps DuckDB 1's storage format (DuckDatabase.FIXED_SETTINGS; measured
            // 2026-12-20: without that setting it writes a LIMIT_MODIFIER whose limit_type is PERCENTAGE)
            "ORDER_MODIFIER", "LIMIT_MODIFIER", "LEGACY_LIMIT_PERCENT_MODIFIER", "DISTINCT_MODIFIER",
            // an ORDER BY's direction (in a window, an aggregate, a query)
            "ORDER_DEFAULT", "ASCENDING", "DESCENDING",
            // a type's details (a CAST's DECIMAL(p, s), LIST, STRUCT, ENUM, ...): DuckDB's ExtraTypeInfoType
            "GENERIC_TYPE_INFO", "DECIMAL_TYPE_INFO", "STRING_TYPE_INFO", "LIST_TYPE_INFO", "STRUCT_TYPE_INFO",
            "ENUM_TYPE_INFO", "UNBOUND_TYPE_INFO", "USER_TYPE_INFO", "AGGREGATE_STATE_TYPE_INFO", "ARRAY_TYPE_INFO",
            "ANY_TYPE_INFO", "INTEGER_LITERAL_TYPE_INFO", "TEMPLATE_TYPE_INFO", "GEO_TYPE_INFO");

    /** The statement that lists DuckDB's own functions, one name a row: what {@link #ReaderCheck} is made with. */
    public static final String BUILTINS = "SELECT DISTINCT function_name FROM duckdb_functions() WHERE internal";
    /** The statement that gives DuckDB's own parse of the text it is given, as JSON. */
    public static final String PARSE = "SELECT json_serialize_sql(?::VARCHAR)";
    /** The statement that lists the texts DuckDB keeps of the deployed macros of a schema and a name, both in lower case. */
    public static final String MACROS = "SELECT macro_definition FROM duckdb_functions() WHERE NOT internal"
            + " AND function_type = 'macro' AND lower(schema_name) = ? AND lower(function_name) = ?";

    /** The two statements that tell a connection who is asking, from then on: DuckDB has no accounts, so its own
     *  {@code current_user} is the same for everybody. The first keeps the person's name, its one parameter, in a
     *  variable of the connection's own; the second, sent as it is, has {@code current_user} answer it, in a view or a
     *  function read on that connection too. No statement that the check lets a person run changes either. */
    public static final String ASKS_AS = "SET VARIABLE " + ReaderCheck.WHO_ASKS + " = ?::VARCHAR";
    /** See {@link #ASKS_AS}. */
    public static final String ASKING = "CREATE OR REPLACE TEMPORARY MACRO current_user() AS getvariable('"
            + ReaderCheck.WHO_ASKS + "')";
    /** The variable of a connection's own that holds who is asking on it. */
    static final String WHO_ASKS = "lite_who_asks";

    /** The database that a statement will run on, asked on the connection that will run it; {@code E} is how asking
     *  it fails. */
    public interface Database<E extends Exception> {
        /** What {@link #PARSE} answers for {@code sql}. */
        String parsed(String sql) throws E;

        /** What {@link #MACROS} answers for {@code schema} and {@code name}, a text or null for each row. */
        List<@com.legend.base.Nullable String> macros(String schema, String name) throws E;

        /** The text that the connection keeps in its variable {@code name} for {@code query()} to run, where the
         *  variable is one whose text is run so; null for any other, and where no text is run from a variable. */
        default @com.legend.base.Nullable String kept(String name) throws E {
            return null;
        }
    }

    /** What whoever asks was given. */
    @FunctionalInterface
    public interface Given {
        /** Whether they may read the table or view {@code name} of {@code schema} in {@code catalog}, each as the
         *  statement writes it. */
        boolean reads(String catalog, String schema, String name);

        /** Whether they may call the function {@code name} of {@code schema} in {@code catalog}. The one right, where
         *  a database keeps one for both. */
        default boolean calls(String catalog, String schema, String name) {
            return reads(catalog, schema, name);
        }

        /** The right that {@link #calls} asks for, as a refusal names it. */
        default String calling() {
            return "SELECT";
        }

        /** Whether {@code name}, written with no schema or as a temporary table, is a table of the connection's own
         *  that nobody else sees. */
        default boolean own(String name) {
            return false;
        }

        /** Whether they may ask the columns of what they may read ({@code DESCRIBE}). */
        default boolean describes() {
            return false;
        }

        /** Whether they may read a file that the statement is given as a parameter, never one that it names. */
        default boolean readsAFileGiven() {
            return false;
        }
    }

    /** DuckDB's own functions (duckdb_functions() where internal): what needs no grant. */
    private final Set<String> builtins;

    /** {@code builtins}: what {@link #BUILTINS} answers (the same set for every catalog), each through {@link #norm}. */
    public ReaderCheck(Set<String> builtins) {
        this.builtins = Set.copyOf(builtins);
    }

    /** A name as the check compares it: DuckDB tells no case apart. */
    public static String norm(String identifier) {
        return identifier.toLowerCase(Locale.ROOT);
    }

    /** Throws {@link Denied} unless whoever was {@code given} so may run {@code sql} against {@code catalog}. */
    public <E extends Exception> void check(Database<E> conn, Given given, String sql, String catalog)
            throws Denied, E {
        Json.Obj parsed = parse(conn, sql);
        if (parsed.getBoolOr("error", false)) {
            String m = parsed.getStringOr("error_message", "");
            // DuckDB's kinds: "parser" for SQL it cannot read; "not implemented" for anything but SELECT
            if ("parser".equals(parsed.getStringOr("error_type", ""))) throw new Denied("Parser Error: " + m, true);
            throw new Denied("readers may run a SELECT, and only a SELECT (" + m + ")", false);
        }
        List<Json.Node> statements = parsed.getArr("statements").items();
        if (statements.size() != 1) throw new Denied("readers may run one statement at a time", false);
        new Walk<>(conn, catalog, given, false).node(statements.get(0), Set.of());
    }

    private static <E extends Exception> Json.Obj parse(Database<E> conn, String sql) throws E {
        return Json.parseObject(conn.parsed(sql));
    }

    private final class Walk<E extends Exception> {
        private final Database<E> conn;
        private final String catalog;
        private final Given given;
        /** It walks a text kept for {@code query()}, which runs no kept text of its own. */
        private final boolean kept;

        Walk(Database<E> conn, String catalog, Given given, boolean kept) {
            this.conn = conn;
            this.catalog = catalog;
            this.given = given;
            this.kept = kept;
        }

        void node(Json.Node n, Set<String> ctes) throws Denied, E {
            if (n instanceof Json.Arr a) {
                for (Json.Node x : a.items()) node(x, ctes);
                return;
            }
            if (!(n instanceof Json.Obj o)) return;
            Map<String, Json.Node> f = o.fields();
            Set<String> scope = ctes;
            Json.Node cteMap = f.get("cte_map");
            if (cteMap instanceof Json.Obj cm && cm.fields().get("map") instanceof Json.Arr entries) {
                // each CTE sees the ones before it, never itself (a recursive one's term sees itself:
                // below); the body sees all
                Set<String> growing = new HashSet<>(ctes);
                for (Json.Node e : entries.items()) {
                    Json.Obj entry = (Json.Obj) e;
                    String name = norm(((Json.Str) entry.get("key")).value());
                    Set<String> inner = new HashSet<>(growing);
                    inner.remove(name);
                    node(entry.get("value"), inner);
                    growing.add(name);
                }
                scope = growing;
            }
            if (f.get("type") instanceof Json.Str rt && rt.value().equals("RECURSIVE_CTE_NODE")) {
                // Only the recursive term (right) sees the CTE's own name: in the anchor (left, however
                // deep its own unions go) DuckDB binds that name to whatever it names outside.
                if (!(f.get("cte_name") instanceof Json.Str cte)) throw new Denied("an unreadable recursive CTE", false);
                String self = norm(cte.value());
                Set<String> outside = new HashSet<>(scope);
                outside.remove(self);
                Set<String> inside = new HashSet<>(scope);
                inside.add(self);
                for (Map.Entry<String, Json.Node> e : f.entrySet()) {
                    if (!e.getKey().equals("cte_map")) node(e.getValue(), e.getKey().equals("right") ? inside : outside);
                }
                return;
            }
            boolean expression = f.containsKey("class");
            Json.Node type = f.get("type");
            if (!expression && type instanceof Json.Str t) {
                String kind = t.value();
                if (!STRUCTURE.contains(kind)) throw new Denied("readers' statements may not use " + kind, false);
                if (kind.equals("BASE_TABLE")) table(o, scope);
                if (kind.equals("TABLE_FUNCTION")) tableFunction(o);
                if (kind.equals("SHOW_REF")) described(o);
            }
            if (expression && f.get("function_name") instanceof Json.Str fn && !o.getBoolOr("is_operator", false)) {
                function(o, fn.value());
            }
            for (Map.Entry<String, Json.Node> e : f.entrySet()) {
                if (!e.getKey().equals("cte_map")) node(e.getValue(), scope);
            }
        }

        private void table(Json.Obj ref, Set<String> ctes) throws Denied {
            String c = text(ref, "catalog_name"), s = text(ref, "schema_name"), name = text(ref, "table_name");
            if (c.isEmpty() && s.isEmpty() && ctes.contains(norm(name))) return;   // a CTE in scope
            if (c.isEmpty() && (s.isEmpty() || norm(s).equals(TEMPORARY)) && given.own(norm(name))) return;
            object(c, s, name, "table or view", false);
        }

        /** A {@code DESCRIBE} of a query answers the columns of what the query reads, which is checked as any
         *  query's is; anything else that shows (tables, databases, a summary of rows) is denied. */
        private void described(Json.Obj ref) throws Denied {
            if (!given.describes() || !text(ref, "show_type").equals("DESCRIBE") || !text(ref, "table_name").isEmpty()
                    || !(ref.get("query") instanceof Json.Obj)) {
                throw new Denied("readers' statements may not use SHOW_REF", false);
            }
        }

        private void tableFunction(Json.Obj ref) throws Denied, E {
            if (!(ref.get("function") instanceof Json.Obj fn)) throw new Denied("an unreadable table function", false);
            String c = text(fn, "catalog"), s = text(fn, "schema"), name = norm(text(fn, "function_name"));
            if (NEVER.contains(name)) {
                // DuckDB's own, which a name with a schema is not
                String text = name.equals("query") && !kept && c.isEmpty() && s.isEmpty() ? keptFor(fn) : null;
                if (text == null) {
                    throw new Denied(name + "() reads a table named in a string: readers may not call it", false);
                }
                // the text is read on the connection that will run it, as this statement is prepared: what is checked
                // is what runs
                Json.Obj parsed = parse(conn, text);
                if (parsed.getBoolOr("error", false) || parsed.getArr("statements").items().size() != 1) {
                    throw new Denied("query() of a kept text that is not one SELECT", false);
                }
                new Walk<>(conn, catalog, given, true).node(parsed.getArr("statements").items().get(0), Set.of());
                return;
            }
            if (c.isEmpty() && s.isEmpty() && GENERATORS.contains(name)) return;
            if (c.isEmpty() && s.isEmpty() && FILE_READERS.contains(name) && given.readsAFileGiven()) {
                fileGiven(fn, name);
                return;
            }
            object(c, s, name, "table function", true);
            if (!values(fn)) throw givenMore(name);
        }

        /** The text kept for {@code query(getvariable('name'))}, where that is all the call is; else null. */
        private @com.legend.base.Nullable String keptFor(Json.Obj fn) throws E {
            if (!(fn.get("children") instanceof Json.Arr given) || given.items().size() != 1
                    || !(given.items().get(0) instanceof Json.Obj read) || !text(read, "class").equals("FUNCTION")
                    || !text(read, "function_name").equals("getvariable")
                    || !text(read, "schema").isEmpty() || !text(read, "catalog").isEmpty()
                    || !(read.get("children") instanceof Json.Arr named) || named.items().size() != 1
                    || !(named.items().get(0) instanceof Json.Obj name) || !text(name, "class").equals("CONSTANT")
                    || !(name.get("value") instanceof Json.Obj value) || !(value.get("value") instanceof Json.Str variable)) {
                return null;
            }
            return conn.kept(variable.value());
        }

        /** A file read: the file is a parameter of the statement, which whoever runs it binds, and each thing said of
         *  how it is laid out is a name and a value. */
        private static void fileGiven(Json.Obj fn, String name) throws Denied {
            List<Json.Node> given = fn.get("children") instanceof Json.Arr all ? all.items() : List.of();
            boolean laidOut = given.stream().skip(1).allMatch(said -> said instanceof Json.Obj o
                    && text(o, "class").equals("COMPARISON") && o.get("left") instanceof Json.Obj option
                    && text(option, "class").equals("COLUMN_REF") && values(o.get("right")));
            if (given.isEmpty() || !(given.get(0) instanceof Json.Obj file) || !text(file, "class").equals("PARAMETER")
                    || !laidOut) {
                throw new Denied(name + "() reads the file that the statement is given as its parameter, and no file that"
                        + " it names", false);
            }
        }

        private void function(Json.Obj call, String fn) throws Denied, E {
            String name = norm(fn);
            if (DENIED_FUNCTIONS.contains(name)) throw new Denied("readers may not call " + name + "()", false);
            if (duckDbs(call, name)) return;
            String c = text(call, "catalog"), s = text(call, "schema");
            object(c, s, name, "function", true);
            if (!values(call) && !computes(s.isEmpty() ? "main" : norm(s), name)) throw givenMore(name);
        }

        /** Whether {@code name} is one of DuckDB's own functions, or the one that says who is asking. */
        private boolean duckDbs(Json.Obj call, String name) {
            String c = text(call, "catalog");
            return (c.isEmpty() || c.equals("system")) && (builtins.contains(name) || name.equals("authenticated_user"));
        }

        /** Whether a call, and all it is given, is made of {@link #VALUES}. */
        private static boolean values(Json.Node n) {
            if (n instanceof Json.Arr a) return a.items().stream().allMatch(Walk::values);
            if (!(n instanceof Json.Obj o)) return true;
            if (o.fields().get("class") instanceof Json.Str kind && !VALUES.contains(kind.value())) return false;
            return o.fields().values().stream().allMatch(Walk::values);
        }

        private static Denied givenMore(String name) {
            return new Denied(name + "() takes values, not a column or a query: DuckDB would look for them in the"
                    + " function's own tables. A word such as current_date is a column's name too: write current_date()",
                    false);
        }

        /** Whether a deployed function only computes: its text, as DuckDB keeps it, holds no query and calls none but
         *  DuckDB's own functions, so a column it is given is the reader's own. */
        private boolean computes(String schema, String name) throws Denied, E {
            List<@com.legend.base.Nullable String> texts = conn.macros(schema, name);
            for (String text : texts) {
                if (text == null || !onlyComputes(parse(conn, "SELECT " + text))) return false;
            }
            return !texts.isEmpty();
        }

        private boolean onlyComputes(Json.Node n) {
            if (n instanceof Json.Arr a) return a.items().stream().allMatch(this::onlyComputes);
            if (!(n instanceof Json.Obj o)) return true;
            Map<String, Json.Node> f = o.fields();
            if (o.getBoolOr("error", false) || f.get("class") instanceof Json.Str kind && kind.value().equals("SUBQUERY")) {
                return false;
            }
            if (f.get("function_name") instanceof Json.Str fn && !o.getBoolOr("is_operator", false)
                    && !duckDbs(o, norm(fn.value()))) {
                return false;
            }
            return f.values().stream().allMatch(this::onlyComputes);
        }

        /** A named object: granted to one of the reader's principals, or denied. */
        private void object(String c, String s, String name, String what, boolean called) throws Denied {
            String cat = c.isEmpty() ? catalog : c;
            String schema = s.isEmpty() ? "main" : s;
            if (!(called ? given.calls(cat, schema, name) : given.reads(cat, schema, name))) {
                throw new Denied("no " + (called ? given.calling() : "SELECT") + " granted on " + what + " " + cat + "."
                        + schema + "." + name, false);
            }
        }

        private static String text(Json.Obj o, String key) {
            return o.get(key) instanceof Json.Str s ? s.value() : "";
        }
    }
}
