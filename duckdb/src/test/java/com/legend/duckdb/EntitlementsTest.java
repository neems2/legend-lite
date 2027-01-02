// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.duckdb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.duckdb.check.Entitlements;
import com.legend.duckdb.check.PersonGuard;
import com.legend.testing.Runfile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The record of who was given what on a DuckDB that several people share, and the guard of a person's connection
 * that asks it: a table, a view and a function in a file, Carol the account that gives rights, Bob a person.
 */
class EntitlementsTest {

    private static final PersonGuard.Server CAROL_GIVES = new PersonGuard.Server() {
        private final AtomicReference<Set<String>> listed = new AtomicReference<>();

        @Override
        public boolean entitles(String account) {
            return "carol".equals(account);
        }

        @Override
        public Set<String> needNoGrant() {
            return listed.get();
        }

        @Override
        public void needNoGrant(Set<String> own) {
            listed.set(own);
        }
    };

    @BeforeAll
    static void load() {
        Duck.load(Runfile.property("legend.duckdb.library.rlocation"));
    }

    private static Path file() throws Exception {
        return file("desk.duckdb");
    }

    private static Path file(String name) throws Exception {
        return Files.createTempDirectory(Path.of(System.getenv("TEST_TMPDIR")), "rights").resolve(name);
    }

    /** The shared database at {@code file}, its record open, with what the tests read made in it once. */
    private static DuckDatabase shared(Path file) throws DuckException {
        DuckDatabase database = DuckDatabase.file(file.toString(), Map.of());
        String record = file + ".entitlements";
        database.attach(new DuckDatabase.Catalog(Entitlements.DATABASE, record, List.of()),
                connection -> Entitlements.open(connection, record));
        try (DuckConnection makes = database.connect()) {
            makes.run("CREATE TABLE IF NOT EXISTS main.t AS SELECT 7 AS x");
            makes.run("CREATE VIEW IF NOT EXISTS main.v AS SELECT x FROM main.t");
            makes.run("CREATE MACRO IF NOT EXISTS main.f() AS TABLE SELECT x FROM main.t");
        }
        return database;
    }

    private static DuckConnection as(DuckDatabase database, String person, boolean changes) throws DuckException {
        DuckConnection theirs = database.connect(!changes);
        PersonGuard.on(theirs, person, CAROL_GIVES);
        return theirs;
    }

    /** The statement that a {@code GRANT} or a {@code REVOKE} is planned to, as lite's DuckDB dialect writes it. */
    private static String change(boolean gives, String privilege, String account, String name) {
        return "INSERT INTO \"lite_entitlements\".\"main\".\"change\" (gives, privilege, account, catalog, schema, name)"
                + " VALUES (" + (gives ? "TRUE" : "FALSE") + ", '" + privilege + "', '" + account + "', '', 'main', '" + name
                + "');";
    }

    /** {@link #change}, its thing named with {@code catalog} before its schema, as the dialect writes that. */
    private static String change(boolean gives, String privilege, String account, String catalog, String name) {
        return change(gives, privilege, account, name).replace(", '', 'main', ", ", CASE WHEN '" + catalog
                + "' = lower(current_database()) THEN '' ELSE '" + catalog + "' END, 'main', ");
    }

    private static List<String> answers(DuckConnection on, String sql) throws DuckException {
        List<String> out = new ArrayList<>();
        try (DuckStatement asked = on.prepare(sql); DuckResult rows = asked.execute()) {
            int type = rows.columns().get(0).type().id();
            for (DuckChunk next; (next = rows.next()) != null; ) {
                try (DuckChunk chunk = next) {
                    for (int r = 0; r < chunk.size(); r++) {
                        DuckVector v = chunk.vector(0);
                        out.add(!v.valid(r) ? "NULL" : type == Duck.VARCHAR ? v.getString(r)
                                : type == Duck.BIGINT ? String.valueOf(v.getLong(r)) : String.valueOf(v.getInt(r)));
                    }
                }
            }
        }
        return out;
    }

    private static void refused(DuckConnection on, String sql, String words) {
        DuckException refusal = assertThrows(DuckException.class, () -> answers(on, sql), sql);
        assertTrue(String.valueOf(refusal.getMessage()).contains(words), refusal.getMessage());
    }

    @Test
    void aRightHoldsFromItsGivingToItsTaking() throws Exception {
        try (DuckDatabase database = shared(file()); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", false)) {
            refused(bob, "SELECT x FROM main.v", "permission denied: bob");
            carol.run(change(true, "SELECT", "bob", "v"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.v"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM MAIN.V"));
            refused(bob, "SELECT x FROM main.t", "no SELECT granted");
            carol.run(change(false, "SELECT", "bob", "v"));
            refused(bob, "SELECT x FROM main.v", "no SELECT granted");
            carol.run(change(true, "SELECT", "bob", "v"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.v"));
        }
    }

    @Test
    void toReadAndToCallAreTwoRights() throws Exception {
        try (DuckDatabase database = shared(file()); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", false)) {
            carol.run(change(true, "SELECT", "bob", "f"));
            refused(bob, "SELECT x FROM main.f()", "no EXECUTE granted");
            carol.run(change(true, "EXECUTE", "bob", "v"));
            refused(bob, "SELECT x FROM main.v", "no SELECT granted");
            carol.run(change(true, "EXECUTE", "bob", "f"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.f()"));
            refused(bob, "SELECT x FROM main.v", "no SELECT granted");
        }
    }

    @Test
    void onlyTheAccountThatGivesRightsAddsToTheRecordAndNobodyChangesIt() throws Exception {
        String record = "lite_entitlements.main.change";
        try (DuckDatabase database = shared(file()); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", true)) {
            refused(bob, change(true, "SELECT", "bob", "v"), "permission denied: bob gives and takes no rights");
            refused(bob, "SELECT account FROM " + record, "no SELECT granted");
            carol.run(change(true, "SELECT", "bob", "v"));
            for (String other : List.of("DELETE FROM " + record, "UPDATE " + record + " SET gives = FALSE",
                    "DROP TABLE " + record, "INSERT INTO " + record + " (changed_by, gives, privilege, account, catalog,"
                            + " schema, name) VALUES ('bob', TRUE, 'SELECT', 'bob', '', 'main', 't')",
                    "INSERT INTO " + record + " (gives, privilege, account, catalog, schema, name) SELECT TRUE, 'SELECT',"
                            + " 'bob', '', 'main', 't'",
                    change(true, "SELECT", "bob", "t") + " DELETE FROM " + record + ";", "DETACH lite_entitlements")) {
                refused(carol, other, "permission denied: carol");
                refused(bob, other, "permission denied: bob");
            }
            try (DuckConnection reads = database.connect()) {
                assertEquals(List.of("1 carol true SELECT bob  main v"), answers(reads, "SELECT concat_ws(' ', n, changed_by,"
                        + " gives, privilege, account, catalog, schema, name) FROM " + record + " ORDER BY n"));
            }
        }
    }

    @Test
    void aRightOnAThingOfTheFileIsKeptWithoutTheFilesName() throws Exception {
        Path file = file();
        try (DuckDatabase database = shared(file); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", false)) {
            carol.run(change(true, "SELECT", "bob", "v"));
            carol.run(change(false, "SELECT", "bob", "desk", "v"));
            refused(bob, "SELECT x FROM main.v", "no SELECT granted");
            refused(bob, "SELECT x FROM desk.main.v", "no SELECT granted");
            carol.run(change(true, "EXECUTE", "bob", "desk", "f"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.f()"));
            carol.run(change(true, "SELECT", "bob", "elsewhere", "t"));
            refused(bob, "SELECT x FROM main.t", "no SELECT granted");
        }
        // the file under another name: what was taken stays taken, and what was given stays given
        Path renamed = file.resolveSibling("lake.duckdb");
        Files.move(file, renamed);
        Files.move(Path.of(file + ".entitlements"), Path.of(renamed + ".entitlements"));
        try (DuckDatabase database = shared(renamed); DuckConnection bob = as(database, "bob", false);
                DuckConnection reads = database.connect()) {
            refused(bob, "SELECT x FROM main.v", "no SELECT granted");
            refused(bob, "SELECT x FROM lake.main.v", "no SELECT granted");
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.f()"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM lake.main.f()"));
            refused(bob, "SELECT x FROM main.t", "no SELECT granted");
            assertEquals(List.of("[] v", "[] v", "[] f", "[elsewhere] t"), answers(reads, "SELECT '[' || catalog || '] ' || name"
                    + " FROM lite_entitlements.main.change ORDER BY n"));
        }
    }

    @Test
    void aFileOfTheRecordsOwnNameKeepsNoRecord() throws Exception {
        Path file = file("lite_entitlements.duckdb");
        String record = file + ".entitlements";
        try (DuckDatabase database = DuckDatabase.file(file.toString(), Map.of())) {
            DuckException refusal = assertThrows(DuckException.class, () -> database.attach(new DuckDatabase.Catalog(
                    Entitlements.DATABASE, record, List.of()), connection -> Entitlements.open(connection, record)));
            assertTrue(String.valueOf(refusal.getMessage()).contains("that is the name the record goes by"),
                    refusal.getMessage());
            try (DuckConnection reads = database.connect()) {
                assertEquals(List.of("0"), answers(reads, "SELECT count(*) FROM duckdb_tables() WHERE table_name = 'change'"));
            }
        }
    }

    @Test
    void theRecordSaysWhoGaveAndTookEachRightAndInWhichOrder() throws Exception {
        Path file = file();
        try (DuckDatabase database = shared(file)) {
            try (DuckConnection carol = as(database, "carol", true)) {
                carol.run(change(true, "SELECT", "bob", "v"));
                carol.run(change(true, "EXECUTE", "bob", "f"));
                carol.run(change(false, "SELECT", "bob", "v"));
            }
            try (DuckConnection reads = database.connect()) {
                assertEquals(List.of("1 carol true SELECT bob v", "2 carol true EXECUTE bob f", "3 carol false SELECT bob v"),
                        answers(reads, "SELECT concat_ws(' ', n, changed_by, gives, privilege, account, name) FROM"
                                + " lite_entitlements.main.change ORDER BY changed_at, n"));
                assertEquals(List.of("0"), answers(reads, "SELECT count(*) FROM lite_entitlements.main.change WHERE"
                        + " changed_at > now()"));
            }
        }
        // a server that starts again: the file opened again holds what was given, and counts on from it
        try (DuckDatabase database = shared(file); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", false)) {
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.f()"));
            refused(bob, "SELECT x FROM main.v", "no SELECT granted");
            carol.run(change(true, "SELECT", "bob", "v"));
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM main.v"));
            try (DuckConnection reads = database.connect()) {
                assertEquals(List.of("4"), answers(reads, "SELECT max(n) FROM lite_entitlements.main.change"));
            }
        }
    }

    /** What a deploy and a load send beyond a reader's statements, each held to what its account was given: a thing
     *  made, rows added and rows changed. */
    @Test
    void whoeverMakesAndLoadsIsHeldToWhatTheyWereGiven() throws Exception {
        try (DuckDatabase database = shared(file()); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", true)) {
            refused(bob, "CREATE TABLE IF NOT EXISTS main.made(x INTEGER)", "no CREATE granted on schema");
            refused(bob, "INSERT INTO main.t (x) SELECT 8 AS x", "no INSERT granted on table");
            refused(bob, "UPDATE main.t AS l SET x = 9 WHERE l.x = 7", "no UPDATE granted on table");
            carol.run(change(true, "CREATE", "bob", ""));
            carol.run(change(true, "INSERT", "bob", "t"));
            carol.run(change(true, "UPDATE", "bob", "t"));
            bob.run("CREATE TABLE IF NOT EXISTS main.made(x INTEGER)");
            bob.run("INSERT INTO main.t (x) SELECT 8 AS x");
            // to change a table's rows by what they hold is to read them
            refused(bob, "UPDATE main.t AS l SET x = 9 WHERE l.x = 7", "no SELECT granted");
            carol.run(change(true, "SELECT", "bob", "t"));
            bob.run("UPDATE main.t AS l SET x = 9 WHERE l.x = 7");
            assertEquals(List.of("8", "9"), answers(bob, "SELECT x FROM main.t ORDER BY x"));
        }
    }

    /** What those statements read beyond a reader's: the session's own tables by their bare names, what a thing's
     *  columns are, a text kept in a variable and run, and a file given as a parameter. Each is held to what the
     *  account may read. */
    @Test
    void whatSuchAStatementReadsIsCheckedToo() throws Exception {
        try (DuckDatabase database = shared(file()); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", true)) {
            carol.run(change(true, "SELECT", "bob", "v"));
            bob.run("CREATE TEMPORARY TABLE __made(x INTEGER)");
            refused(bob, "INSERT INTO __made SELECT x FROM main.t", "no SELECT granted");
            bob.run("INSERT INTO __made SELECT x FROM main.v");
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM __made"));
            assertEquals(List.of("x"), answers(bob, "SELECT column_name FROM (DESCRIBE __made)"));
            assertEquals(List.of("x"), answers(bob, "SELECT column_name FROM (DESCRIBE main.v)"));
            refused(bob, "SELECT column_name FROM (DESCRIBE main.t)", "no SELECT granted");
            refused(bob, "SELECT column_name FROM (DESCRIBE SELECT * FROM main.t)", "no SELECT granted");
            // a kept text is checked as the statement that runs it is about to run
            bob.run("SET VARIABLE legend_lite_asks = 'SELECT x FROM main.v'");
            assertEquals(List.of("7"), answers(bob, "SELECT x FROM query(getvariable('legend_lite_asks'))"));
            bob.run("SET VARIABLE legend_lite_asks = 'SELECT x FROM main.t'");
            refused(bob, "SELECT x FROM query(getvariable('legend_lite_asks'))", "no SELECT granted");
            // and so is one that an earlier statement of the same text keeps
            bob.run("SET VARIABLE legend_lite_asking = 'SELECT x FROM main.v'");
            refused(bob, "BEGIN TRANSACTION; SET VARIABLE legend_lite_asking = 'SELECT x FROM main.t'; SELECT x FROM"
                    + " query(getvariable('legend_lite_asking')); ROLLBACK", "no SELECT granted");
            bob.run("ROLLBACK");
            // no other variable's text is run, nor a text that the statement names
            refused(bob, "SELECT x FROM query(getvariable('legend_lite_before'))", "reads a table named in a string");
            refused(bob, "SELECT x FROM query('SELECT x FROM main.v')", "reads a table named in a string");
            // a file is the statement's parameter, never one that it names
            Path csv = file("more.csv");
            Files.writeString(csv, "x\n5\n6\n");
            refused(bob, "SELECT count(*) FROM read_csv('" + csv + "', header = true)", "no file that it names");
            try (DuckStatement given = bob.prepare("SELECT count(*) FROM read_csv(?, header = true)")) {
                given.bindText(1, csv.toString());
                try (DuckResult rows = given.execute(); DuckChunk chunk = rows.next()) {
                    assertEquals(2L, chunk.vector(0).getLong(0));
                }
            }
        }
    }

    /** A view's read and a function's are kept, and run later for whoever reads the view or calls the function: so
     *  neither runs a text kept in a variable, which anybody sets after, nor reads a table of the connection's own. */
    @Test
    void aReadThatIsKeptReadsNothingOfTheConnectionsOwn() throws Exception {
        try (DuckDatabase database = shared(file()); DuckConnection carol = as(database, "carol", true);
                DuckConnection bob = as(database, "bob", true); DuckConnection dan = as(database, "dan", true)) {
            carol.run(change(true, "CREATE", "bob", ""));
            carol.run(change(true, "SELECT", "bob", "v"));
            bob.run("SET VARIABLE legend_lite_asks = 'SELECT 1 AS x'");
            refused(bob, "CREATE OR REPLACE VIEW main.w (x) AS SELECT x FROM query(getvariable('legend_lite_asks'))",
                    "reads a table named in a string");
            refused(bob, "CREATE OR REPLACE MACRO main.g() AS TABLE SELECT x FROM query(getvariable('legend_lite_asks'))",
                    "reads a table named in a string");
            bob.run("CREATE TEMPORARY TABLE __made(x INTEGER)");
            refused(bob, "CREATE OR REPLACE VIEW main.w (x) AS SELECT x FROM __made", "no SELECT granted");
            refused(bob, "CREATE OR REPLACE VIEW main.w (x) AS SELECT x FROM temp.__made", "no SELECT granted");
            refused(bob, "CREATE OR REPLACE VIEW main.w (x) AS SELECT column_name AS x FROM (DESCRIBE main.v)", "SHOW_REF");
            refused(bob, "CREATE OR REPLACE MACRO main.g() AS TABLE SELECT count(*) AS x FROM read_csv(?, header = true)",
                    "no EXECUTE granted");
            // what lasts and was given to its maker, it reads
            bob.run("CREATE OR REPLACE VIEW main.w (x) AS SELECT x FROM main.v");
            carol.run(change(true, "SELECT", "dan", "w"));
            dan.run("SET VARIABLE legend_lite_asks = 'SELECT x FROM main.t'");
            assertEquals(List.of("7"), answers(dan, "SELECT x FROM main.w"));
            refused(dan, "SELECT x FROM query(getvariable('legend_lite_asks'))", "no SELECT granted");
            // a statement that runs now reads its connection's own table by either name
            assertEquals(List.of(), answers(bob, "SELECT x FROM temp.__made"));
            // and a function of someone's that has DuckDB's name for running a text is none of DuckDB's
            try (DuckConnection makes = database.connect()) {
                makes.run("CREATE SCHEMA s2");
                makes.run("CREATE MACRO s2.query(a) AS TABLE SELECT x FROM main.t");
            }
            refused(dan, "SELECT x FROM s2.query(1)", "reads a table named in a string");
            refused(dan, "SELECT x FROM s2.query(getvariable('legend_lite_asks'))", "reads a table named in a string");
            // nor is one made where DuckDB would call it in place of its own
            refused(bob, "CREATE OR REPLACE MACRO main.query(a) AS TABLE SELECT x FROM main.v", "only a SELECT");
            refused(bob, "CREATE OR REPLACE MACRO main.range(a) AS TABLE SELECT x FROM main.v", "only a SELECT");
        }
    }
}
