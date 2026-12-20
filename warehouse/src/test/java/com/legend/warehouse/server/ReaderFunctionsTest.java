package com.legend.warehouse.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.legend.duckdb.DuckLibrary;
import com.legend.json.Json;
import com.legend.testing.Runfile;
import com.legend.warehouse.server.duck.Collect;
import com.legend.warehouse.server.duck.Conn;
import com.legend.warehouse.server.duck.Database;
import com.legend.warehouse.server.duck.Result;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * DuckDB's own functions, which a reader calls with no grant (Authorizer): each reviewed whenever DuckDB changes.
 * {@code duckdb-functions.txt} beside this class is the list a review admitted, as the warehouse's database reads it
 * ({@link Authorizer#builtins}); a DuckDB that adds or drops a function fails here, naming each, until someone has
 * reviewed it and rewritten the list. DuckDB 2.0.1 added 230 to 1.5.5's: the comparison operators as functions, ICU's
 * collations, JSON, VARIANT and geometry functions, exact decimal arithmetic and table functions (which a reader calls
 * only when granted), and two a reader may not call, {@code setval} and {@code index_key} (2026-12-20, #405).
 *
 * <p>The review: a function a reader may call changes nothing outside the reader's own statement and reads nothing
 * but what that statement was granted. One that sets state (a sequence, the random seed, the log), waits, or reads a
 * setting, a table or an index by a name in its arguments is in {@link Authorizer#DENIED_FUNCTIONS}.
 */
class ReaderFunctionsTest {

    /** DuckDB marks these as having side effects; the review found each harmless to a reader, and why. */
    private static final Map<String, String> HARMLESS = Map.ofEntries(
            Map.entry("random", "a random number (the seed is setseed's, denied)"),
            Map.entry("gen_random_uuid", "a new UUID"),
            Map.entry("uuid", "a new UUID"),
            Map.entry("uuidv4", "a new UUID"),
            Map.entry("uuidv7", "a new UUID"),
            Map.entry("current_query", "the reader's own statement"),
            Map.entry("current_query_id", "the reader's own query's number"),
            Map.entry("current_transaction_id", "the reader's own transaction's number"),
            Map.entry("current_connection_id", "the reader's own connection's number"),
            Map.entry("error", "raises the reader's own message"),
            Map.entry("stats", "what DuckDB knows of an expression of the reader's own statement"),
            Map.entry("vector_type", "how DuckDB holds a value of the reader's own statement"),
            // the warehouse's own, registered on its database (AuthenticatedUser): never folded, so DuckDB calls it
            // a side effect
            Map.entry("authenticated_user", "the reader's own name"));

    /** A call in a macro's definition: a name, perhaps quoted, then its parenthesis. */
    private static final Pattern CALL = Pattern.compile("([A-Za-z_][A-Za-z0-9_]*)\"?\\s*\\(");

    private static Database db;
    private static Conn conn;

    @BeforeAll
    static void open() throws Exception {
        DuckLibrary.load(Runfile.property("warehouse.duckdb.library"));
        // as the server reads them: its system database, locked down (WarehouseServer)
        db = Database.open(null);
        db.lockDown(null);
        conn = db.connect(Statements.SERVER);
    }

    @AfterAll
    static void close() throws Exception {
        conn.close();
        db.close();
    }

    @Test
    void duckDbsOwnFunctionsAreTheOnesReviewed() throws Exception {
        Set<String> live = new TreeSet<>(Authorizer.builtins(conn));
        Set<String> reviewed = reviewed();
        if (live.equals(reviewed)) return;
        Map<String, String> what = described();
        StringBuilder m = new StringBuilder("DuckDB's own functions are not the ones reviewed for readers"
                + " (duckdb-functions.txt). Review each new one: a function that sets state, waits, or reads a setting,"
                + " a table or an index named in its arguments goes in Authorizer.DENIED_FUNCTIONS; then write the list"
                + " anew (the whole list is in this test's undeclared outputs, duckdb-functions.txt).");
        for (String n : live) if (!reviewed.contains(n)) m.append("\n  new: ").append(n).append(' ').append(what.get(n));
        for (String n : reviewed) if (!live.contains(n)) m.append("\n  gone: ").append(n);
        String outputs = System.getenv("TEST_UNDECLARED_OUTPUTS_DIR");
        if (outputs != null) Files.write(Path.of(outputs, "duckdb-functions.txt"), live, StandardCharsets.UTF_8);
        fail(m.toString());
    }

    @Test
    void everyFunctionWithASideEffectIsDeniedOrReviewedHarmless() throws Exception {
        Set<String> unreviewed = new TreeSet<>();
        Set<String> withEffects = new TreeSet<>();
        for (List<Json.Node> row : rows("SELECT function_name FROM duckdb_functions() WHERE internal"
                + " GROUP BY function_name HAVING bool_or(has_side_effects)")) {
            String name = Grants.norm(((Json.Str) row.get(0)).value());
            withEffects.add(name);
            if (!Authorizer.DENIED_FUNCTIONS.contains(name) && !HARMLESS.containsKey(name)) unreviewed.add(name);
        }
        assertEquals(Set.of(), unreviewed, "DuckDB says these have side effects: deny each, or say why it is harmless");
        // a name in neither list that DuckDB does not have is a typo, which would deny or admit nothing
        Set<String> live = Authorizer.builtins(conn);
        for (String n : Authorizer.DENIED_FUNCTIONS) assertTrue(live.contains(n), n + " is not one of DuckDB's functions");
        for (String n : HARMLESS.keySet()) assertTrue(withEffects.contains(n), n + " has no side effect DuckDB knows of");
    }

    @Test
    void everyMacroOverADeniedFunctionIsDenied() throws Exception {
        Map<String, Set<String>> calls = new TreeMap<>();
        for (List<Json.Node> row : rows("SELECT function_name, macro_definition FROM duckdb_functions() WHERE internal"
                + " AND function_type IN ('macro', 'table_macro') AND macro_definition IS NOT NULL")) {
            String name = Grants.norm(((Json.Str) row.get(0)).value());
            Matcher c = CALL.matcher(((Json.Str) row.get(1)).value());
            while (c.find()) {
                String called = Grants.norm(c.group(1));
                if (Authorizer.DENIED_FUNCTIONS.contains(called) && !Authorizer.DENIED_FUNCTIONS.contains(name)) {
                    calls.computeIfAbsent(name, k -> new TreeSet<>()).add(called);
                }
            }
        }
        // pg_sleep is sleep_ms's macro: the reader's check sees the macro's name, never what it expands to
        assertTrue(Authorizer.DENIED_FUNCTIONS.contains("pg_sleep"));
        assertEquals(Map.of(), calls, "macros calling a denied function, which a reader could call in its place");
    }

    /** The list the last review admitted: one name a line, as {@link Authorizer#builtins} writes them. */
    private static Set<String> reviewed() throws IOException {
        try (InputStream in = ReaderFunctionsTest.class.getResourceAsStream("duckdb-functions.txt")) {
            if (in == null) throw new IOException("duckdb-functions.txt is not beside ReaderFunctionsTest");
            Set<String> out = new TreeSet<>();
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n", -1)) {
                String name = line.strip();   // a checkout that writes CRLF
                if (!name.isEmpty()) out.add(name);
            }
            return out;
        }
    }

    /** Each function's kinds and whether DuckDB says it has side effects, for the failure's message. */
    private static Map<String, String> described() throws Exception {
        Map<String, String> out = new TreeMap<>();
        for (List<Json.Node> row : rows("SELECT function_name, string_agg(DISTINCT function_type, ',' ORDER BY"
                + " function_type), CAST(bool_or(has_side_effects) AS VARCHAR) FROM duckdb_functions() WHERE internal"
                + " GROUP BY function_name")) {
            String effects = row.get(2) instanceof Json.Str s ? s.value() : "unknown";
            out.put(Grants.norm(((Json.Str) row.get(0)).value()),
                    "(" + ((Json.Str) row.get(1)).value() + "; side effects: " + effects + ")");
        }
        return out;
    }

    private static List<List<Json.Node>> rows(String sql) throws Exception {
        try (Result r = conn.execute(sql)) {
            return new ArrayList<>(Collect.json(r, Long.MAX_VALUE));
        }
    }
}
