// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.duckdb.check;

import com.legend.base.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * THE FORMS OF STATEMENT THAT ARE SENT FOR A PERSON ON A DUCKDB THAT SEVERAL PEOPLE SHARE: a closed list, in this one
 * place (docs/designs/2027-01-01-one-duckdb-for-several-people.md, point 5). A
 * statement is a query, or it is one of the fixed forms here, each of which says what it does by its own few words:
 * a short head that names at most one lasting thing, and at most one read. The head is held to its form, letter by
 * letter, and says which right on which thing whoever sends it must hold. The read is checked as a query is, by
 * DuckDB's own parse of its text, and that text, letter for letter, is what runs inside the form; so what is checked
 * is what runs, whatever wrote the statement. A statement in no form of the list is not sent. A form joins the list
 * only when this can say what it reads and the one thing it changes.
 */
public final class StatementForms {

    /** The one lasting thing that a statement's head names, and the right on it that whoever sends the statement must
     *  hold: a table by its catalog, schema and name, or a schema, its {@code name} empty. An empty {@code catalog} is
     *  the server's own file. Each name is as DuckDB compares it, in lower case. */
    public record Need(String privilege, String catalog, String schema, String name) {
    }

    /** What a statement's form leaves to be checked: the read in it, which is checked as a query is, or null for a
     *  form that reads nothing; whether it gives or takes a right, which one account alone does; what its head
     *  needs, or null for a head that names nothing lasting; and whether the database keeps the read, to run it for
     *  whoever reads the view or calls the function that it is. A read that is kept runs later, on another
     *  connection, so it reads nothing of this connection's own: none of its tables, no text of its variables, no file. */
    public record Checked(@Nullable String read, boolean changesRights, @Nullable Need need, boolean kept) {
        /** A read that runs as its statement does, and is not kept. */
        public Checked(@Nullable String read, boolean changesRights, @Nullable Need need) {
            this(read, changesRights, need, false);
        }
    }

    private static final String PART = "(?:\"(?:[^\"]|\"\")+\"|[A-Za-z_][A-Za-z0-9_]*)";
    private static final String NAME = PART + "(?:\\." + PART + "){0,2}";
    private static final String LISTED = PART + "(?:, " + PART + ")*";
    /** A column's type, by the names lite writes one with: a name alone, its sizes, and whether it is a list. A
     *  column says no more than its type and whether it may be null: nothing that computes or names another table. */
    private static final String TYPE = "(?:BIGINT|INTEGER|SMALLINT|TINYINT|HUGEINT|DOUBLE|FLOAT|REAL|BOOLEAN|DATE|TIME"
            + "|TIMESTAMP WITH TIME ZONE|TIMESTAMPTZ|TIMESTAMP|BLOB|JSON|UUID|VARCHAR|DECIMAL|NUMERIC)"
            + "(?:\\([0-9]+(?:, ?[0-9]+)?\\))?(?:\\[\\])*";
    private static final String COLUMN = PART + " " + TYPE + "(?: NOT NULL| NULL)?";
    private static final String COLUMNS = COLUMN + "(?:, " + COLUMN + ")*";
    private static final String TEXT = "'(?:[^']|'')*'";
    /** The temporary tables of a deploy's, a load's and a refresh's own session: nobody else sees them, and they last
     *  as long as the connection. Beside a load's own is the one that says which columns of its files were not read,
     *  and the one that says which of them mark no row deleted. */
    static final String SCRATCH = "__made|__landed_[0-9]+(?:_unread|_unmarked)?|__batch|__read|__rows";
    /** The temporary tables that DuckDB's reader of text writes the rows it cannot read to, where a load asks it to:
     *  the session's own too, made by that reader and by no statement. */
    private static final Set<String> NOT_READ = Set.of("lite_not_read", "lite_not_read_of");
    /** The variables of a connection's own that a statement of lite's sets; never the one that says who is asking. */
    private static final String VARIABLE = "legend_lite_asking|legend_lite_before|legend_lite_after|legend_lite_asks";
    /** Those of them whose text {@code query()} runs: a deploy asks a table that may not be there yet, and each
     *  thing it deployed before, so. The text is read back and checked as the statement that runs it is prepared. */
    public static final Set<String> RUN = Set.of("legend_lite_asking", "legend_lite_asks");

    /** The settings of a session that a plan names: each changes how this connection writes a value, and nothing that
     *  anybody else reads. */
    private static final Set<String> SESSION = Set.of("SET TimeZone='UTC'");

    /** The words that open and close a text of several statements. */
    private static final Set<String> TRANSACTION = Set.of("begin transaction", "commit", "rollback");

    /** An answer asked before a statement and kept for it, in a variable of this connection's own: a question over
     *  several Iceberg tables asks each one's last batch so, and a load that tells which row of a file is wrong asks
     *  how many lines the file has. */
    private static final Pattern ASKED = Pattern.compile("SET VARIABLE (?:lite_asked_[0-9]+|lite_lines) = \\((.*)\\)",
            Pattern.DOTALL);

    /** A value kept for a later statement of the same deploy, in a variable of this connection's own. */
    private static final Pattern KEPT = form("SET VARIABLE (?:" + VARIABLE + ") = (.*)");

    /** A right given or taken: one row added to the record of who was given what ({@link Entitlements}), its six
     *  columns named in their order, from one read. The database writes the row's other columns, so who gave the
     *  right is who the connection says is asking. No form changes or removes a row of the record. */
    private static final Pattern CHANGE = Pattern.compile("INSERT INTO " + Pattern.quote('"' + Entitlements.DATABASE
            + "\".\"" + Entitlements.SCHEMA + "\".\"" + Entitlements.TABLE + "\" (" + String.join(", ", Entitlements.GIVEN)
            + ") ") + "(VALUES .*?);?", Pattern.DOTALL);

    private static final Pattern SCRATCH_MADE = form("CREATE (?:OR REPLACE )?TEMPORARY TABLE (?:" + SCRATCH + ") ?\\("
            + COLUMNS + "(?:, PRIMARY KEY ?\\(" + LISTED + "\\))?\\)");
    private static final Pattern SCRATCH_FROM = form("CREATE TEMPORARY TABLE (?:" + SCRATCH + ") AS (.*)");
    private static final Pattern SCRATCH_ADDED = form("INSERT INTO (?:" + SCRATCH + ") (?:\\(" + LISTED + "\\) )?(.*)");
    private static final Pattern SCRATCH_DROPPED = form("DROP TABLE IF EXISTS (?:" + SCRATCH + ")");

    private static final Pattern SCHEMA = form("CREATE SCHEMA IF NOT EXISTS (" + PART + "(?:\\." + PART + ")?)");
    private static final Pattern TABLE = form("CREATE TABLE IF NOT EXISTS (" + NAME + ") ?\\(" + COLUMNS
            + "\\)(?: WITH \\('format-version' = '2'\\))?");
    private static final Pattern COLUMN_ADDED = form("ALTER TABLE (" + NAME + ") ADD COLUMN IF NOT EXISTS " + COLUMN);
    private static final Pattern VIEW = form("CREATE OR REPLACE VIEW (" + NAME + ") \\(" + LISTED + "\\) AS (.*)");
    private static final Pattern FUNCTION = form("CREATE OR REPLACE MACRO (" + NAME + ") ?\\((?:" + LISTED
            + ")?\\) AS TABLE (.*)");
    private static final Pattern COMMENT = form("COMMENT ON (?:VIEW|MACRO TABLE) (" + NAME + ") IS " + TEXT);
    private static final Pattern DROPPED = form("DROP (?:VIEW|MACRO TABLE|TABLE)(?: IF EXISTS)? (" + NAME + ")");
    private static final Pattern ADDED = form("INSERT INTO (" + NAME + ") \\(" + LISTED + "\\) (.*)");
    private static final Pattern CHANGED = form("UPDATE (" + NAME + ") AS (" + PART + ") SET (.*)");
    private static final Pattern JOINED = form("SELECT \\* FROM iceberg_rewrite_data_files\\('(" + NAME
            + ")', min_input_files => [0-9]+\\)");

    private StatementForms() {
    }

    /** Whether {@code name}, as DuckDB compares it, is one of the session's own temporary tables. */
    public static boolean scratch(String name) {
        return name.matches(SCRATCH) || NOT_READ.contains(name);
    }

    private static Pattern form(String head) {
        return Pattern.compile(head + ";?", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
    }

    /** The statements of {@code sql}: itself, or each of several between the words of a transaction, and those
     *  words. Each is held to the list and sent by itself, so a text that is cut where DuckDB would not cut it is
     *  refused, never let through; and each is checked as it is about to run, so a text that one of them keeps for
     *  the next to run is the text that is checked. */
    public static List<String> statements(String sql) {
        List<String> pieces = pieces(sql);
        return pieces.size() < 2 || !TRANSACTION.contains(pieces.get(0).toLowerCase(Locale.ROOT)) ? List.of(sql) : pieces;
    }

    /** What is left to check of {@code sql}, one statement: all of it, a query, where it is in no other form of the
     *  list. */
    public static Checked of(String sql) {
        if (SESSION.contains(sql) || TRANSACTION.contains(sql.toLowerCase(Locale.ROOT))) {
            return new Checked(null, false, null);
        }
        Matcher m = ASKED.matcher(sql);
        if (m.matches()) {
            return new Checked(m.group(1), false, null);
        }
        if ((m = KEPT.matcher(sql)).matches()) {
            return new Checked("SELECT " + m.group(1), false, null);
        }
        if ((m = CHANGE.matcher(sql)).matches()) {
            return new Checked(m.group(1), true, null);
        }
        if (SCRATCH_MADE.matcher(sql).matches() || SCRATCH_DROPPED.matcher(sql).matches()) {
            return new Checked(null, false, null);
        }
        if ((m = SCRATCH_FROM.matcher(sql)).matches() || (m = SCRATCH_ADDED.matcher(sql)).matches()) {
            return new Checked(m.group(1), false, null);
        }
        if ((m = SCHEMA.matcher(sql)).matches()) {
            List<String> parts = parts(m.group(1));
            return new Checked(null, false, new Need(Entitlements.CREATE, parts.size() == 2 ? parts.get(0) : "",
                    parts.get(parts.size() - 1), ""));
        }
        if ((m = TABLE.matcher(sql)).matches() || (m = COLUMN_ADDED.matcher(sql)).matches()
                || (m = COMMENT.matcher(sql)).matches() || (m = DROPPED.matcher(sql)).matches()) {
            return lasting(sql, null, m.group(1));
        }
        if ((m = VIEW.matcher(sql)).matches() || (m = FUNCTION.matcher(sql)).matches() && !takesDuckDbsName(m.group(1))) {
            Checked made = lasting(sql, m.group(2), m.group(1));
            return made.need() == null ? made : new Checked(made.read(), false, made.need(), true);
        }
        if ((m = ADDED.matcher(sql)).matches()) {
            return new Checked(m.group(2), false, on(Entitlements.INSERT, m.group(1)));
        }
        if ((m = JOINED.matcher(sql)).matches()) {
            return new Checked(null, false, on(Entitlements.INSERT, m.group(1)));
        }
        if ((m = CHANGED.matcher(sql)).matches()) {
            return changed(sql, m.group(1), m.group(2), m.group(3));
        }
        return new Checked(sql, false, null);
    }

    /** An {@code UPDATE} of {@code table}, named {@code alias} in it: its values, then {@code WHERE}, then its
     *  condition. Neither holds a word that takes rows from anywhere but inside brackets, so everything the statement
     *  reads is in the two texts, and the read is those two texts, in their order, asked of the table. */
    private static Checked changed(String sql, String table, String alias, String rest) {
        List<Integer> where = words(rest, "where");
        String values = where.size() == 1 ? rest.substring(0, where.get(0)).strip() : "";
        String condition = where.size() == 1 ? rest.substring(where.get(0) + "where".length()).strip() : "";
        if (condition.endsWith(";")) {
            condition = condition.substring(0, condition.length() - 1);
        }
        for (String word : List.of("from", "using", "returning", "set", ";")) {
            if (values.isEmpty() || condition.isEmpty() || !words(values, word).isEmpty()
                    || !words(condition, word).isEmpty()) {
                // in no form of the list: checked as a query, which it is not
                return new Checked(sql, false, null);
            }
        }
        return new Checked("SELECT " + values + " FROM " + table + " AS " + alias + " WHERE " + condition, false,
                on(Entitlements.UPDATE, table));
    }

    private static Need on(String privilege, String table) {
        List<String> parts = parts(table);
        if (parts.size() < 2) {
            // a lasting table is named with its schema: one that is not is refused where the record is asked
            return new Need(privilege, "", "", parts.get(0));
        }
        return new Need(privilege, parts.size() == 3 ? parts.get(0) : "", parts.get(parts.size() - 2),
                parts.get(parts.size() - 1));
    }

    /** A statement about {@code thing}, which lasts, and what it reads. A statement reads the session's own tables
     *  by their bare names, so nothing that lasts has one of those names: such a statement is in no form. */
    private static Checked lasting(String sql, @Nullable String read, String thing) {
        List<String> parts = parts(thing);
        if (scratch(parts.get(parts.size() - 1))) {
            return new Checked(sql, false, null);
        }
        return new Checked(read, false, inItsSchema(thing));
    }

    /** Whether a function named so would be called where a statement names one of DuckDB's own with no schema: the
     *  schema that a bare name is looked up in is the file's {@code main}. Such a function is in no form. */
    private static boolean takesDuckDbsName(String function) {
        List<String> parts = parts(function);
        return (parts.size() == 1 || parts.get(parts.size() - 2).equals("main"))
                && ReaderCheck.ownTableFunction(parts.get(parts.size() - 1));
    }

    private static Need inItsSchema(String thing) {
        Need named = on(Entitlements.CREATE, thing);
        return new Need(Entitlements.CREATE, named.catalog(), named.schema(), "");
    }

    /** The parts of a name, each as DuckDB compares it. */
    private static List<String> parts(String name) {
        List<String> parts = new ArrayList<>();
        Matcher part = Pattern.compile(PART).matcher(name);
        while (part.find()) {
            String text = part.group();
            parts.add((text.startsWith("\"") ? text.substring(1, text.length() - 1).replace("\"\"", "\"") : text)
                    .toLowerCase(Locale.ROOT));
        }
        return parts;
    }

    /** {@code sql} cut at each {@code ;} that is outside quotes and brackets, its empty pieces left out. */
    private static List<String> pieces(String sql) {
        List<String> pieces = new ArrayList<>();
        int from = 0;
        for (int at : words(sql, ";")) {
            pieces.add(sql.substring(from, at).strip());
            from = at + 1;
        }
        pieces.add(sql.substring(from).strip());
        pieces.removeIf(String::isEmpty);
        return pieces;
    }

    /** Where {@code word} stands in {@code sql} outside quotes and brackets: a word of SQL as a whole word, in any
     *  case; {@code ;} as itself. */
    private static List<Integer> words(String sql, String word) {
        List<Integer> found = new ArrayList<>();
        int depth = 0;
        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"') {
                int end = i + 1;
                while (end < sql.length()) {
                    if (sql.charAt(end) != c) {
                        end++;
                    } else if (end + 1 < sql.length() && sql.charAt(end + 1) == c) {
                        // a quote written twice is one inside the text
                        end += 2;
                    } else {
                        break;
                    }
                }
                i = end;
            } else if (c == '(' || c == '[' || c == '{') {
                depth++;
            } else if (c == ')' || c == ']' || c == '}') {
                depth--;
            } else if (depth == 0 && sql.regionMatches(true, i, word, 0, word.length())
                    && (word.equals(";") || !inAWord(sql, i - 1) && !inAWord(sql, i + word.length()))) {
                found.add(i);
            }
        }
        return found;
    }

    private static boolean inAWord(String sql, int at) {
        return at >= 0 && at < sql.length() && (Character.isLetterOrDigit(sql.charAt(at)) || sql.charAt(at) == '_');
    }
}
